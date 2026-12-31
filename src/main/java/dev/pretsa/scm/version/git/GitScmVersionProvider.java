package dev.pretsa.scm.version.git;

import dev.pretsa.scm.version.ScmVersionException;
import dev.pretsa.scm.version.ScmVersionProvider;
import dev.pretsa.scm.version.TagConvention;
import dev.pretsa.scm.version.Version;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BinaryOperator;
import org.apache.maven.api.di.Named;
import org.apache.maven.api.di.Singleton;
import org.eclipse.jgit.errors.RevWalkException;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Provides version from git scm system, the release tag that is the current version depends on which method is called, see {@link ScmVersionProvider}
 */
@Named
@Singleton
public class GitScmVersionProvider implements ScmVersionProvider {

    private static final Logger logger = LoggerFactory.getLogger(GitScmVersionProvider.class);

    /**
     * File present on a shallow clone, its history is incomplete so tags reachable from HEAD cannot be determined reliably
     */
    private static final String SHALLOW_FILE = "shallow";

    /**
     * Highest of two versions
     */
    private static final BinaryOperator<Version> HIGHEST = BinaryOperator.maxBy(Comparator.naturalOrder());

    /**
     * A strategy walking the history from HEAD looking for the release tag that is the current version
     */
    @FunctionalInterface
    private interface TagLookup {

        /**
         * @param walk rev walk, nothing is marked start yet
         * @param head HEAD commit id
         * @param releaseTags release tags keyed by the object they point to, not empty
         * @return the version, or null when no release tag matches
         * @throws IOException when the repository cannot be read
         */
        Version lookup(RevWalk walk, ObjectId head, Map<ObjectId, Version> releaseTags) throws IOException;
    }

    @Override
    public Optional<Version> getNearestVersion(Path directory, TagConvention tagConvention) {
        return version(directory, tagConvention, GitScmVersionProvider::nearestFirstParentVersion);
    }

    @Override
    public Optional<Version> getHighestVersion(Path directory, TagConvention tagConvention) {
        return version(directory, tagConvention, GitScmVersionProvider::highestReachableVersion);
    }

    private Optional<Version> version(Path directory, TagConvention tagConvention, TagLookup lookup) {

        FileRepositoryBuilder repositoryBuilder = new FileRepositoryBuilder().findGitDir(directory.toFile());

        if (repositoryBuilder.getGitDir() == null) {
            logger.atWarn().addArgument(directory).log("Not a git repository [{}]");
            return Optional.empty();
        }

        try (Repository repository = repositoryBuilder.build();
                RevWalk walk = new RevWalk(repository)) {

            // the shallow file lives in the common git directory, which is not the git directory of a linked worktree
            if (Files.isRegularFile(repository.getCommonDirectory().toPath().resolve(SHALLOW_FILE))) {
                throw new ScmVersionException(
                        "Shallow git repository [%s], fetch the full history to compute the version e.g., git fetch --unshallow"
                                .formatted(directory));
            }

            ObjectId head = repository.resolve(Constants.HEAD);
            if (head == null) {
                logger.atWarn().addArgument(directory).log("Git repository [{}] does not have any commit yet");
                return Optional.empty();
            }

            Map<ObjectId, Version> releaseTags = releaseTags(repository, tagConvention);
            logger.atDebug()
                    .addArgument(releaseTags.size())
                    .addArgument(tagConvention)
                    .addArgument(directory)
                    .log("Found {} release tags with {} prefix in {}");
            if (releaseTags.isEmpty()) {
                return Optional.empty();
            }

            return Optional.ofNullable(lookup.lookup(walk, head, releaseTags));
        } catch (IOException | RevWalkException e) {
            // iterating a rev walk wraps IOException in the unchecked RevWalkException
            throw new ScmVersionException("Error reading git repository [%s]".formatted(directory), e);
        }
    }

    /**
     * Collect release tags keyed by the object they point to, when multiple release tags point to the same object the highest version wins.
     * Peeling resolves annotated and nested tags to the object they ultimately point to, lightweight tags point to it directly
     * @param repository git repository
     * @param tagConvention what a release tag looks like
     * @return release tags keyed by the object they point to
     * @throws IOException when the repository cannot be read
     */
    private static Map<ObjectId, Version> releaseTags(Repository repository, TagConvention tagConvention)
            throws IOException {
        Map<ObjectId, Version> releaseTags = new HashMap<>();
        for (Ref ref : repository.getRefDatabase().getRefsByPrefix(Constants.R_TAGS)) {
            Optional<Version> version = tagConvention.parse(Repository.shortenRefName(ref.getName()));
            if (version.isPresent()) {
                Ref peeled = repository.getRefDatabase().peel(ref);
                // the peeled id is null for lightweight tags, they point directly to the object
                ObjectId target = Objects.requireNonNullElse(peeled.getPeeledObjectId(), peeled.getObjectId());
                releaseTags.merge(target, version.get(), HIGHEST);
            }
        }
        return releaseTags;
    }

    /**
     * Walk the first parent chain from HEAD, the version of the first tagged commit wins like git describe --tags --first-parent would.
     * Release tags on merged branches are not on the chain and are ignored, when multiple release tags point to the same commit the highest version wins
     * @param walk rev walk, its start is set to HEAD
     * @param head HEAD commit id
     * @param releaseTags release tags keyed by the object they point to, not empty
     * @return the nearest version, or null when no release tag is on the first parent chain
     * @throws IOException when the repository cannot be read
     */
    private static Version nearestFirstParentVersion(RevWalk walk, ObjectId head, Map<ObjectId, Version> releaseTags)
            throws IOException {
        walk.setRetainBody(false);
        walk.setFirstParent(true);
        walk.markStart(walk.parseCommit(head));

        for (RevCommit commit : walk) {
            Version version = releaseTags.get(commit);
            if (version != null) {
                return version;
            }
        }
        return null;
    }

    /**
     * Walk the history from HEAD collecting release tags on reachable commits, the highest version wins regardless of the tag order.
     * The walk is cut short once the highest version found is the highest release tag, nothing deeper can win
     * @param walk rev walk, its start is set to HEAD
     * @param head HEAD commit id
     * @param releaseTags release tags keyed by the object they point to, not empty
     * @return the highest reachable version, or null when no release tag is reachable from HEAD
     * @throws IOException when the repository cannot be read
     */
    private static Version highestReachableVersion(RevWalk walk, ObjectId head, Map<ObjectId, Version> releaseTags)
            throws IOException {
        walk.setRetainBody(false);
        walk.markStart(walk.parseCommit(head));

        Version highestTag = Collections.max(releaseTags.values());
        Version latest = null;
        for (RevCommit commit : walk) {
            Version version = releaseTags.get(commit);
            if (version != null) {
                latest = latest == null ? version : HIGHEST.apply(latest, version);
                if (latest.compareTo(highestTag) >= 0) {
                    break; // nothing deeper can win
                }
            }
        }
        return latest;
    }
}
