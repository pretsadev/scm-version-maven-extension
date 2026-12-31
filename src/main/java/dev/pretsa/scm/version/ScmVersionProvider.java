package dev.pretsa.scm.version;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Provides version tags from a scm system
 */
public interface ScmVersionProvider {

    /**
     * Given a path to a scm repository, find the nearest release version tag on the first parent chain of HEAD, see {@link TagMode#NEAREST}
     * @param directory scm repository directory path
     * @param tagConvention what a release tag looks like
     * @return nearest version tag, or empty when there is no version history at all, the directory is not a repository, has no commit yet or has no release tag on the first parent chain of HEAD
     * @throws ScmVersionException when the version tag cannot be reliably determined e.g., on a shallow clone
     */
    Optional<Version> getNearestVersion(Path directory, TagConvention tagConvention);

    /**
     * Given a path to a scm repository, find the highest release version tag reachable from HEAD through any parent, see {@link TagMode#HIGHEST}
     * @param directory scm repository directory path
     * @param tagConvention what a release tag looks like
     * @return highest version tag, or empty when there is no version history at all, the directory is not a repository, has no commit yet or has no release tag reachable from HEAD
     * @throws ScmVersionException when the version tag cannot be reliably determined e.g., on a shallow clone
     */
    Optional<Version> getHighestVersion(Path directory, TagConvention tagConvention);
}
