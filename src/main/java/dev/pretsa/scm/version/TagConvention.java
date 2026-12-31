package dev.pretsa.scm.version;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a release tag looks like, {@code [prefix[separator]]v MAJOR.MINOR.PATCH} e.g., {@code 1.2.3}, {@code v1.2.3}, {@code app-1.2.3}, {@code app-v1.2.3}.
 * Without a prefix any prefix ending with a dash is accepted e.g., {@code app-1.2.3} but also {@code rc-1.2.3}, with a prefix only the tags starting with it are.
 * Pre-release, build metadata and any other suffix are never release tags e.g., {@code 1.2.3-rc.1}, {@code 1.2.3+build.5}, {@code 1.2.3.4}
 */
public final class TagConvention {

    /**
     * Any prefix ending with a dash is accepted, the default
     */
    public static final TagConvention ANY_PREFIX = new TagConvention("", "");

    private static final String VERSION = "([0-9]+\\.[0-9]+\\.[0-9]+)";
    private static final String ANY_PREFIX_PATTERN = "(?:.+-)?";

    private final String prefix;
    private final String separator;
    private final Pattern releaseTag;

    /**
     * Construct a {@link TagConvention}
     * @param prefix tag prefix, empty to accept any prefix
     * @param separator separator between the prefix and the version, ignored when the prefix is empty
     */
    public TagConvention(String prefix, String separator) {
        this.prefix = Objects.requireNonNull(prefix);
        this.separator = Objects.requireNonNull(separator);
        String head = prefix.isEmpty() ? ANY_PREFIX_PATTERN : Pattern.quote(prefix + separator);
        this.releaseTag = Pattern.compile(head + "v?" + VERSION);
    }

    /**
     * Tag prefix, empty when any prefix is accepted
     * @return tag prefix
     */
    public String prefix() {
        return prefix;
    }

    /**
     * Separator between the prefix and the version
     * @return separator
     */
    public String separator() {
        return separator;
    }

    /**
     * Extract the version from a tag name
     * @param tag tag name
     * @return version, or empty when the tag is not a release tag
     */
    public Optional<Version> parse(String tag) {
        Matcher matcher = releaseTag.matcher(tag);
        if (!matcher.matches()) {
            return Optional.empty();
        }

        try {
            return Optional.of(Version.parse(matcher.group(1)));
        } catch (IllegalArgumentException e) {
            // a version component is out of the integer range, the tag cannot be used
            return Optional.empty();
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TagConvention other && prefix.equals(other.prefix) && separator.equals(other.separator);
    }

    @Override
    public int hashCode() {
        return Objects.hash(prefix, separator);
    }

    @Override
    public String toString() {
        return prefix.isEmpty() ? "any prefix" : prefix + separator;
    }
}
