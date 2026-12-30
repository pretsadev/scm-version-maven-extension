package dev.pretsa.scm.version.git;

import static org.junit.jupiter.api.Assertions.*;

import dev.pretsa.scm.version.Configuration;
import dev.pretsa.scm.version.ConfigurationBuilder;
import dev.pretsa.scm.version.ScmTagException;
import dev.pretsa.scm.version.Version;
import dev.pretsa.scm.version.VersionProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TimeZone;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;

class GitScmVersionProviderTest {

    private static final Version V1_2_3 = new Version(1, 2, 3);

    @TempDir
    Path tempDir;

    GitScmVersionProvider gitScmTagProvider = new GitScmVersionProvider();

    private Git init() throws GitAPIException {
        return Git.init().setDirectory(tempDir.toFile()).call();
    }

    private Optional<Version> latestVersion() {
        return gitScmTagProvider.getLatestVersion(tempDir);
    }

    private static RevCommit commit(Git git, String message) throws GitAPIException, IOException {
        return commitAt(git, message, Instant.now());
    }

    private static RevCommit commitAt(Git git, String message, Instant instant) throws GitAPIException, IOException {
        Files.writeString(git.getRepository().getWorkTree().toPath().resolve(message), message);
        git.add().addFilepattern(message).call();
        PersonIdent identity =
                new PersonIdent("tester", "tester@pretsa.dev", Date.from(instant), TimeZone.getTimeZone("UTC"));
        return git.commit()
                .setMessage(message)
                .setAuthor(identity)
                .setCommitter(identity)
                .call();
    }

    private static void tag(Git git, String name, boolean annotated) throws GitAPIException {
        var tag = git.tag().setName(name).setAnnotated(annotated);
        if (annotated) {
            tag.setMessage("release " + name);
        }
        tag.call();
    }

    /**
     * How a tag points to the commit it releases
     */
    enum TagKind {
        /**
         * The ref points directly to the commit
         */
        LIGHTWEIGHT,
        /**
         * The ref points to a tag object pointing to the commit
         */
        ANNOTATED,
        /**
         * The ref points to a tag object pointing to another tag object pointing to the commit
         */
        NESTED
    }

    private static void tag(Git git, TagKind kind, String name) throws GitAPIException, IOException {
        switch (kind) {
            case LIGHTWEIGHT -> tag(git, name, false);
            case ANNOTATED -> tag(git, name, true);
            case NESTED -> {
                // only the outer tag is a release tag, the inner one does not look like a version
                tag(git, "inner", true);
                ObjectId inner = git.getRepository().exactRef("refs/tags/inner").getObjectId();
                try (RevWalk walk = new RevWalk(git.getRepository())) {
                    git.tag()
                            .setName(name)
                            .setAnnotated(true)
                            .setMessage("release " + name)
                            .setObjectId(walk.parseAny(inner))
                            .call();
                }
            }
        }
    }

    record TagVersion(String tag, String expectedVersion) {}

    static List<TagVersion> releaseTags = List.of(
            new TagVersion("1.2.3", "1.2.3"),
            new TagVersion("v1.2.3", "1.2.3"),
            new TagVersion("myapp-1.2.3", "1.2.3"),
            new TagVersion("myapp-v1.2.3", "1.2.3"),
            new TagVersion("my-app-v1.2.3", "1.2.3"),
            new TagVersion("v-1.2.3", "1.2.3"),
            new TagVersion("v1.20.300", "1.20.300"),
            new TagVersion("1.02.3", "1.2.3"));

    static List<String> nonReleaseTags = List.of(
            "1.2.3-rc.1",
            "v1.2.3-rc.1",
            "myapp-1.2.3-rc.1",
            "1.2.3.4",
            "1.2.3-SNAPSHOT",
            "1.2.3+build.5",
            "1.2.3-hotfix",
            "release/1.2.3",
            "v+1.02.003",
            "-1.2.3",
            "non-semantic",
            "1.23",
            "99999999999.0.0");

    @ParameterizedTest
    @FieldSource("releaseTags")
    void extractsVersionFromReleaseTag(TagVersion tagVersion) {
        assertEquals(
                Version.parse(tagVersion.expectedVersion()),
                GitScmVersionProvider.extractVersion(tagVersion.tag()).orElseThrow());
    }

    @ParameterizedTest
    @FieldSource("nonReleaseTags")
    void ignoresNonReleaseTag(String tag) {
        assertTrue(GitScmVersionProvider.extractVersion(tag).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "1.2.3",
                "v1.2.3",
                "myapp-1.2.3",
                "myapp-v1.2.3",
            })
    void repoWithSemanticVersionTag(String tag) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, tag, true);

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "1.2.3",
                "v1.2.3",
                "myapp-1.2.3",
                "myapp-v1.2.3",
            })
    void repoWithNonAnnotatedSemanticVersionTag(String tag) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, tag, false);

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "1.2.3",
                "v1.2.3",
                "myapp-1.2.3",
                "myapp-v1.2.3",
            })
    void repoWithMultipleTags(String tag) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.0.0", true);
            commit(git, "second");
            tag(git, "1.1.0", true);
            commit(git, "third");
            tag(git, "non-semantic", true);
            commit(git, "forth");
            tag(git, "non-annotated", false);
            commit(git, "fifth");
            tag(git, tag, true);

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "1.23",
                "v1.23",
                "myapp-1.23",
                "myapp-v1.23",
            })
    void repoWithNonSemanticVersionTag(String tag) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, tag, true);

            assertTrue(latestVersion().isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "1.2.3-rc.1",
                "v1.2.3-rc.1",
                "1.2.3.4",
                "1.2.3-SNAPSHOT",
                "1.2.3+build.5",
                "release/1.2.3",
                "v+1.02.003",
                "-1.2.3",
            })
    void repoWithNonReleaseTag(String tag) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, tag, true);

            assertTrue(latestVersion().isEmpty());
        }
    }

    @Test
    void repoWithAnnotatedAndLightweightReleaseTags() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.2", true);
            commit(git, "second");
            tag(git, "v1.2.3", false);

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void repoWithCommitsAfterTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "v1.2.3", true);
            commit(git, "second");
            commit(git, "third");

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void repoWithPreReleaseTagShadowingReleaseTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.3", true);
            commit(git, "second");
            tag(git, "v1.2.4-rc.1", true);

            // the release candidate is not a release, the last release is still 1.2.3
            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void repoWithMultipleTagsOnSameCommit() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.3", true);
            tag(git, "1.2.4", true);

            assertEquals(Optional.of(new Version(1, 2, 4)), latestVersion());
        }
    }

    @Test
    void repoWithTagsOnUnmergedBranch() throws Exception {
        try (Git git = init()) {
            String main = git.getRepository().getFullBranch();
            commit(git, "first");
            tag(git, "1.3.0", true);

            git.branchCreate().setName("next").call();
            git.checkout().setName("next").call();
            commit(git, "breaking-change");
            tag(git, "2.0.0", true);

            git.checkout().setName(main).call();
            commit(git, "second");

            // 2.0.0 is not reachable from HEAD
            assertEquals(Optional.of(new Version(1, 3, 0)), latestVersion());
        }
    }

    @Test
    void repoWithMergedHotfixBranch() throws Exception {
        try (Git git = init()) {
            String main = git.getRepository().getFullBranch();
            commit(git, "first");
            tag(git, "1.2.4", true);
            commit(git, "second");
            tag(git, "1.3.0", true);

            git.branchCreate().setName("hotfix").setStartPoint("1.2.4").call();
            git.checkout().setName("hotfix").call();
            commit(git, "hotfix");
            tag(git, "1.2.5", true);

            git.checkout().setName(main).call();
            git.merge()
                    .include(git.getRepository().findRef("hotfix"))
                    .setMessage("merge hotfix")
                    .call();

            // 1.2.5 is reachable but lower than 1.3.0
            assertEquals(Optional.of(new Version(1, 3, 0)), latestVersion());
        }
    }

    @Test
    void higherReleaseTagOnOlderCommitBeatsNewerLowerTag() throws Exception {
        try (Git git = init()) {
            Instant release = Instant.parse("2026-01-01T00:00:00Z");
            String main = git.getRepository().getFullBranch();
            RevCommit first = commitAt(git, "first", release);
            tag(git, "1.3.0", true);
            commitAt(git, "second", release.plusSeconds(3600));

            // a hotfix tagged 1.2.5 lands later than the 1.3.0 release, so it is met first when walking the history
            // back
            git.branchCreate().setName("hotfix").setStartPoint(first.getName()).call();
            git.checkout().setName("hotfix").call();
            commitAt(git, "hotfix", release.plusSeconds(3 * 3600));
            tag(git, "1.2.5", true);

            git.checkout().setName(main).call();
            git.merge()
                    .include(git.getRepository().findRef("hotfix"))
                    .setMessage("merge hotfix")
                    .call();

            // 1.2.5 is met first, the walk has to carry on to 1.3.0 instead of stopping at the first tag met like git
            // describe would
            assertEquals(Optional.of(new Version(1, 3, 0)), latestVersion());
        }
    }

    @Test
    void higherReleaseTagOnOlderCommitWinsOverLowerTagOnHead() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.3.0", true);
            commit(git, "second");
            tag(git, "1.2.5", true);

            // 1.2.5 is the tag on HEAD, the higher 1.3.0 on an older commit is still the latest release
            assertEquals(Optional.of(new Version(1, 3, 0)), latestVersion());
        }
    }

    @Test
    void sameVersionTaggedOnTwoCommits() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.3", true);
            commit(git, "second");
            tag(git, "v1.2.3", false);
            commit(git, "third");
            tag(git, "1.2.2", true);

            // 1.2.2 is met first, 1.2.3 is still higher even though it is tagged on two commits
            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void repoWithPackedRefs() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.3", true);
            commit(git, "second");
            tag(git, "v1.2.4", false);
            commit(git, "third");

            // gc packs the refs, annotated tags then carry their peeled commit in the packed refs file
            git.gc().call();
            assertTrue(Files.readString(tempDir.resolve(".git").resolve("packed-refs"))
                    .contains("^"));

            assertEquals(Optional.of(new Version(1, 2, 4)), latestVersion());
        }
    }

    @Test
    void repoWithNestedAnnotatedTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, TagKind.NESTED, "1.2.3");

            // a tag pointing to another tag has to be peeled recursively down to the commit
            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @ParameterizedTest
    @EnumSource(TagKind.class)
    void repoWithLooseAndPackedTag(TagKind kind) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, kind, "1.2.3");

            assertEquals(Optional.of(V1_2_3), latestVersion());

            // gc packs both the refs and the objects, annotated and nested tags then carry their peeled commit in the
            // packed refs file while lightweight tags do not
            git.gc().call();
            String packedRefs = Files.readString(tempDir.resolve(".git").resolve("packed-refs"));
            assertTrue(packedRefs.contains("refs/tags/1.2.3"));
            assertEquals(kind != TagKind.LIGHTWEIGHT, packedRefs.contains("^"));

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void repoWithReleaseTagOnNonCommit() throws Exception {
        try (Git git = init()) {
            RevCommit first = commit(git, "first");
            tag(git, "1.2.3", true);

            // tags pointing to a tree or a blob are never reachable from HEAD, even when higher
            try (RevWalk walk = new RevWalk(git.getRepository())) {
                git.tag()
                        .setName("9.9.9")
                        .setAnnotated(true)
                        .setMessage("tree")
                        .setObjectId(walk.lookupTree(first.getTree()))
                        .call();
                git.tag()
                        .setName("8.8.8")
                        .setObjectId(walk.lookupBlob(git.getRepository().resolve("HEAD:first")))
                        .call();
            }

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void detachedHeadOnOlderCommit() throws Exception {
        try (Git git = init()) {
            RevCommit first = commit(git, "first");
            tag(git, "1.2.3", true);
            commit(git, "second");
            tag(git, "1.2.4", true);

            git.checkout().setName(first.getName()).call();

            assertEquals(Optional.of(V1_2_3), latestVersion());
        }
    }

    @Test
    void repoWithoutTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");

            assertTrue(latestVersion().isEmpty());
        }
    }

    @Test
    void repoWithoutHead() throws Exception {
        try (Git git = init()) {
            assertTrue(latestVersion().isEmpty());
        }
    }

    @Test
    void repoWithUnreadableObject() throws Exception {
        try (Git git = init()) {
            RevCommit first = commit(git, "first");
            commit(git, "second");
            tag(git, "v1.2.3", true);

            // the walk fails on the missing parent, the error must not surface as a bare version
            ObjectId id = first.getId();
            Files.delete(tempDir.resolve(".git")
                    .resolve("objects")
                    .resolve(id.getName().substring(0, 2))
                    .resolve(id.getName().substring(2)));

            ScmTagException exception = assertThrows(ScmTagException.class, this::latestVersion);
            assertTrue(exception.getMessage().contains("Error reading"));
        }
    }

    @Test
    void shallowRepo() throws Exception {
        try (Git git = init()) {
            RevCommit first = commit(git, "first");
            tag(git, "v1.2.3", true);

            // a shallow clone is marked by the shallow file listing the commits at the boundary of its history
            Files.writeString(
                    tempDir.resolve(".git").resolve("shallow"), first.getId().getName() + "\n");

            // the version cannot be reliably determined, it is not merely missing
            ScmTagException exception = assertThrows(ScmTagException.class, this::latestVersion);
            assertTrue(exception.getMessage().contains("Shallow"));
        }
    }

    @Test
    void shallowLinkedWorktree() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "v1.2.3", true);
            String branch = git.getRepository().getFullBranch();

            // a linked worktree has its own git directory holding little more than HEAD and a pointer to the common git
            // directory, which is where the shallow file lives
            Path worktree = tempDir.resolve("worktree");
            Path gitDir = tempDir.resolve(".git").resolve("worktrees").resolve("worktree");
            Files.createDirectories(worktree);
            Files.createDirectories(gitDir);
            Files.writeString(worktree.resolve(".git"), "gitdir: %s\n".formatted(gitDir));
            Files.writeString(gitDir.resolve("commondir"), "../..\n");
            Files.writeString(gitDir.resolve("gitdir"), "%s\n".formatted(worktree.resolve(".git")));
            Files.writeString(gitDir.resolve("HEAD"), "ref: %s\n".formatted(branch));

            assertEquals(Optional.of(V1_2_3), gitScmTagProvider.getLatestVersion(worktree));

            Files.writeString(
                    tempDir.resolve(".git").resolve("shallow"),
                    git.getRepository().resolve("HEAD").getName() + "\n");
            ScmTagException exception =
                    assertThrows(ScmTagException.class, () -> gitScmTagProvider.getLatestVersion(worktree));
            assertTrue(exception.getMessage().contains("Shallow"));
        }
    }

    @Test
    void shallowRepoFailsForSnapshotsAndReleases() throws Exception {
        try (Git git = init()) {
            RevCommit first = commit(git, "first");
            tag(git, "v1.2.3", true);
            Files.writeString(
                    tempDir.resolve(".git").resolve("shallow"), first.getId().getName() + "\n");

            VersionProvider versionProvider = new VersionProvider(gitScmTagProvider);
            Configuration snapshot = ConfigurationBuilder.build(tempDir, Map.of(Configuration.KEY_NEXT, "true"));
            Configuration release =
                    ConfigurationBuilder.build(tempDir, Map.of(Configuration.KEY_NEXT_PATCH_RELEASE, "true"));
            assertThrows(ScmTagException.class, () -> versionProvider.getVersion(snapshot));
            assertThrows(ScmTagException.class, () -> versionProvider.getVersion(release));
        }
    }

    @Test
    void notRepo() {
        assertTrue(latestVersion().isEmpty());
    }
}
