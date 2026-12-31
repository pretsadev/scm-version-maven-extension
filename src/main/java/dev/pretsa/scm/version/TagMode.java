package dev.pretsa.scm.version;

/**
 * Which release tag is the current version
 */
public enum TagMode {

    /**
     * The nearest release tag on the first parent chain of {@code HEAD}, the first one met walking the history back like {@code git describe --first-parent} would.
     * A release tag on a merged branch e.g., tagged on the branch tip before merging it back, is not on the chain and is ignored
     */
    NEAREST,

    /**
     * The highest release tag reachable from {@code HEAD} through any parent, the version wins regardless of the order the tags were created in
     */
    HIGHEST
}
