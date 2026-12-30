package dev.pretsa.scm.version;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Provides version tags from a scm system
 */
public interface ScmVersionProvider {

    /**
     * Given a path to a scm repository, find the latest release version tag reachable from the current HEAD
     * @param directory scm repository directory path
     * @return latest version tag, or empty when there is no version history at all, the directory is not a repository, has no commit yet or has no release tag reachable from HEAD
     * @throws ScmTagException when the latest version tag cannot be reliably determined e.g., on a shallow clone
     */
    Optional<Version> getLatestVersion(Path directory);
}
