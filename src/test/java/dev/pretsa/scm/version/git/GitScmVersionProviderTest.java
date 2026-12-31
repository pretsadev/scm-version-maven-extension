package dev.pretsa.scm.version.git;

import static org.junit.jupiter.api.Assertions.*;

import dev.pretsa.scm.version.Configuration;
import dev.pretsa.scm.version.ConfigurationBuilder;
import dev.pretsa.scm.version.ScmVersionException;
import dev.pretsa.scm.version.TagConvention;
import dev.pretsa.scm.version.TagMode;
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

    GitScmVersionProvider gitScmVersionProvider = new GitScmVersionProvider();

    private Git init() throws GitAPIException {
        return Git.init().setDirectory(tempDir.toFile()).call();
    }

    private Optional<Version> nearestVersion() {
        return version(TagMode.NEAREST);
    }

    private Optional<Version> version(TagMode mode) {
        return version(tempDir, mode);
    }

    private Optional<Version> version(Path directory, TagMode mode) {
        return version(directory, mode, TagConvention.ANY_PREFIX);
    }

    private Optional<Version> version(Path directory, TagMode mode, TagConvention tagConvention) {
        return switch (mode) {
            case NEAREST -> gitScmVersionProvider.getNearestVersion(directory, tagConvention);
            case HIGHEST -> gitScmVersionProvider.getHighestVersion(directory, tagConvention);
        };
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

    record TagModeVersion(TagMode mode, Version expected) {}

    /**
     * Tag the current branch and merge it back into the branch it was created from, both having moved so the merge is a real merge commit.
     * The tag is then reachable only through the second parent of the merge commit, it is not on the first parent chain
     */
    private static void mergeBranchTaggedOnTip(Git git, String tag) throws GitAPIException, IOException {
        String main = git.getRepository().getFullBranch();
        git.branchCreate().setName("release").call();
        git.checkout().setName("release").call();
        commit(git, "release-fix");
        tag(git, tag, true);

        git.checkout().setName(main).call();
        commit(git, "main-moves-on");
        git.merge()
                .include(git.getRepository().findRef("release"))
                .setMessage("merge release")
                .call();
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void prefixKeepsOtherComponentsTagsOut(TagMode mode) throws Exception {
        try (Git git = init()) {
            // a monorepo tagging its components on the main line, lib is ahead of app
            commit(git, "app");
            tag(git, "app-1.2.3", true);
            commit(git, "lib");
            tag(git, "lib-9.0.0", true);

            // without a prefix every component competes for the version
            assertEquals(Optional.of(new Version(9, 0, 0)), version(mode));
            // with the app prefix only the app releases count
            assertEquals(Optional.of(V1_2_3), version(tempDir, mode, new TagConvention("app", "-")));
        }
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void prefixMatchesSlashedReleaseTags(TagMode mode) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "release/1.2.3", true);

            assertTrue(version(mode).isEmpty());
            assertEquals(Optional.of(V1_2_3), version(tempDir, mode, new TagConvention("release", "/")));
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
    void repoWithSemanticVersionTag(String tag) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, tag, true);

            assertEquals(Optional.of(V1_2_3), nearestVersion());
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

            assertEquals(Optional.of(V1_2_3), nearestVersion());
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

            assertEquals(Optional.of(V1_2_3), nearestVersion());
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

            assertTrue(nearestVersion().isEmpty());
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

            assertTrue(nearestVersion().isEmpty());
        }
    }

    @Test
    void repoWithAnnotatedAndLightweightReleaseTags() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.2", true);
            commit(git, "second");
            tag(git, "v1.2.3", false);

            assertEquals(Optional.of(V1_2_3), nearestVersion());
        }
    }

    @Test
    void repoWithCommitsAfterTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "v1.2.3", true);
            commit(git, "second");
            commit(git, "third");

            assertEquals(Optional.of(V1_2_3), nearestVersion());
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
            assertEquals(Optional.of(V1_2_3), nearestVersion());
        }
    }

    @Test
    void repoWithMultipleTagsOnSameCommit() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.3", true);
            tag(git, "1.2.4", true);

            assertEquals(Optional.of(new Version(1, 2, 4)), nearestVersion());
        }
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void repoWithTagsOnUnmergedBranch(TagMode mode) throws Exception {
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
            assertEquals(Optional.of(new Version(1, 3, 0)), version(mode));
        }
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void repoWithMergedHotfixBranch(TagMode mode) throws Exception {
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

            // 1.2.5 is on the merged hotfix branch, reachable through the second parent but lower than 1.3.0
            assertEquals(Optional.of(new Version(1, 3, 0)), version(mode));
        }
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void mergedHotfixTaggedAfterReleaseIsOutranked(TagMode mode) throws Exception {
        try (Git git = init()) {
            Instant release = Instant.parse("2026-01-01T00:00:00Z");
            String main = git.getRepository().getFullBranch();
            RevCommit first = commitAt(git, "first", release);
            tag(git, "1.3.0", true);
            commitAt(git, "second", release.plusSeconds(3600));

            // a hotfix tagged 1.2.5 lands later than the 1.3.0 release, walking all parents by commit date it is met
            // first
            git.branchCreate().setName("hotfix").setStartPoint(first.getName()).call();
            git.checkout().setName("hotfix").call();
            commitAt(git, "hotfix", release.plusSeconds(3 * 3600));
            tag(git, "1.2.5", true);

            git.checkout().setName(main).call();
            git.merge()
                    .include(git.getRepository().findRef("hotfix"))
                    .setMessage("merge hotfix")
                    .call();

            // NEAREST never meets 1.2.5 as it is not on the first parent chain, HIGHEST meets it first and has to carry
            // on to
            // 1.3.0 instead of stopping at the first tag met like git describe would
            assertEquals(Optional.of(new Version(1, 3, 0)), version(mode));
        }
    }

    static List<TagModeVersion> lowerTagOnHeadAndHigherTagOnOlderCommit = List.of(
            new TagModeVersion(TagMode.NEAREST, new Version(1, 2, 5)),
            new TagModeVersion(TagMode.HIGHEST, new Version(1, 3, 0)));

    @ParameterizedTest
    @FieldSource("lowerTagOnHeadAndHigherTagOnOlderCommit")
    void lowerTagOnHeadAndHigherTagOnOlderCommit(TagModeVersion expected) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.3.0", true);
            commit(git, "second");
            tag(git, "1.2.5", true);

            // 1.2.5 is the tag on HEAD, it is the nearest one while 1.3.0 is the highest one
            assertEquals(Optional.of(expected.expected()), version(expected.mode()));
        }
    }

    static List<TagModeVersion> twoTagsOnTheChain = List.of(
            new TagModeVersion(TagMode.NEAREST, new Version(1, 2, 2)), new TagModeVersion(TagMode.HIGHEST, V1_2_3));

    @ParameterizedTest
    @FieldSource("twoTagsOnTheChain")
    void lowerTagNearerHeadThanHigherTag(TagModeVersion expected) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, "1.2.3", true);
            commit(git, "second");
            tag(git, "v1.2.3", false);
            commit(git, "third");
            tag(git, "1.2.2", true);

            // 1.2.2 on HEAD is met first, it is the nearest one while 1.2.3 tagged on two commits is the highest one
            assertEquals(Optional.of(expected.expected()), version(expected.mode()));
        }
    }

    static List<TagModeVersion> tagOnMergedBranchTip = List.of(
            new TagModeVersion(TagMode.NEAREST, new Version(1, 1, 0)),
            new TagModeVersion(TagMode.HIGHEST, new Version(1, 2, 0)));

    @ParameterizedTest
    @FieldSource("tagOnMergedBranchTip")
    void releaseTagOnMergedBranchTip(TagModeVersion expected) throws Exception {
        try (Git git = init()) {
            commit(git, "base");
            tag(git, "1.1.0", true);
            mergeBranchTaggedOnTip(git, "1.2.0");

            // 1.2.0 lives on the merged branch tip, NEAREST only sees the 1.1.0 on the first parent chain
            assertEquals(Optional.of(expected.expected()), version(expected.mode()));
        }
    }

    @Test
    void nearestWithReleaseTagOnlyOnMergedBranch() throws Exception {
        try (Git git = init()) {
            commit(git, "base");
            mergeBranchTaggedOnTip(git, "1.2.0");

            // nothing on the first parent chain is tagged, the version is missing rather than 1.2.0
            assertTrue(nearestVersion().isEmpty());
            assertEquals(Optional.of(new Version(1, 2, 0)), version(TagMode.HIGHEST));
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

            assertEquals(Optional.of(new Version(1, 2, 4)), nearestVersion());
        }
    }

    @Test
    void repoWithNestedAnnotatedTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, TagKind.NESTED, "1.2.3");

            // a tag pointing to another tag has to be peeled recursively down to the commit
            assertEquals(Optional.of(V1_2_3), nearestVersion());
        }
    }

    @ParameterizedTest
    @EnumSource(TagKind.class)
    void repoWithLooseAndPackedTag(TagKind kind) throws Exception {
        try (Git git = init()) {
            commit(git, "first");
            tag(git, kind, "1.2.3");

            assertEquals(Optional.of(V1_2_3), nearestVersion());

            // gc packs both the refs and the objects, annotated and nested tags then carry their peeled commit in the
            // packed refs file while lightweight tags do not
            git.gc().call();
            String packedRefs = Files.readString(tempDir.resolve(".git").resolve("packed-refs"));
            assertTrue(packedRefs.contains("refs/tags/1.2.3"));
            assertEquals(kind != TagKind.LIGHTWEIGHT, packedRefs.contains("^"));

            assertEquals(Optional.of(V1_2_3), nearestVersion());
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

            assertEquals(Optional.of(V1_2_3), nearestVersion());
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

            assertEquals(Optional.of(V1_2_3), nearestVersion());
        }
    }

    @Test
    void repoWithoutTag() throws Exception {
        try (Git git = init()) {
            commit(git, "first");

            assertTrue(nearestVersion().isEmpty());
        }
    }

    @Test
    void repoWithoutHead() throws Exception {
        try (Git git = init()) {
            assertTrue(nearestVersion().isEmpty());
        }
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void repoWithUnreadableObject(TagMode mode) throws Exception {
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

            ScmVersionException exception = assertThrows(ScmVersionException.class, () -> version(mode));
            assertTrue(exception.getMessage().contains("Error reading"));
        }
    }

    @ParameterizedTest
    @EnumSource(TagMode.class)
    void shallowRepo(TagMode mode) throws Exception {
        try (Git git = init()) {
            RevCommit first = commit(git, "first");
            tag(git, "v1.2.3", true);

            // a shallow clone is marked by the shallow file listing the commits at the boundary of its history
            Files.writeString(
                    tempDir.resolve(".git").resolve("shallow"), first.getId().getName() + "\n");

            // the version cannot be reliably determined in any mode, it is not merely missing
            ScmVersionException exception = assertThrows(ScmVersionException.class, () -> version(mode));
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
            // git metadata files always use LF whatever the platform
            Files.writeString(worktree.resolve(".git"), "gitdir: " + gitDir + "\n");
            Files.writeString(gitDir.resolve("commondir"), "../..\n");
            Files.writeString(gitDir.resolve("gitdir"), worktree.resolve(".git") + "\n");
            Files.writeString(gitDir.resolve("HEAD"), "ref: " + branch + "\n");

            assertEquals(Optional.of(V1_2_3), version(worktree, TagMode.NEAREST));

            Files.writeString(
                    tempDir.resolve(".git").resolve("shallow"),
                    git.getRepository().resolve("HEAD").getName() + "\n");
            ScmVersionException exception =
                    assertThrows(ScmVersionException.class, () -> version(worktree, TagMode.NEAREST));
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

            VersionProvider versionProvider = new VersionProvider(gitScmVersionProvider);
            Configuration snapshot = ConfigurationBuilder.build(tempDir, Map.of(Configuration.KEY_NEXT, "true"));
            Configuration release =
                    ConfigurationBuilder.build(tempDir, Map.of(Configuration.KEY_NEXT_PATCH_RELEASE, "true"));
            assertThrows(ScmVersionException.class, () -> versionProvider.getVersion(snapshot));
            assertThrows(ScmVersionException.class, () -> versionProvider.getVersion(release));
        }
    }

    @Test
    void notRepo() {
        assertTrue(nearestVersion().isEmpty());
    }
}
