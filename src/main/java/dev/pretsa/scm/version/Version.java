package dev.pretsa.scm.version;

import java.util.regex.Pattern;

/**
 * Version components
 * @param major version {@link Component#MAJOR} component
 * @param minor version {@link Component#MINOR} component
 * @param patch version {@link Component#PATCH} component
 */
public record Version(int major, int minor, int patch) implements Comparable<Version> {

    /**
     * Strict MAJOR.MINOR.PATCH of non-negative integers, leading zeros are tolerated
     */
    private static final Pattern VERSION_PATTERN = Pattern.compile("[0-9]+\\.[0-9]+\\.[0-9]+");

    /**
     * version component
     */
    public enum Component {

        /**
         * The major component of a version
         */
        MAJOR,

        /**
         * The minor component of a version
         */
        MINOR,

        /**
         * The patch component of a version
         */
        PATCH
    }

    /**
     * Parse a string representation of a version into {@link Version} instance
     * @param version version string
     * @return {@link Version} instance
     * @throws IllegalArgumentException when the version string is not a strict MAJOR.MINOR.PATCH of non-negative integers
     */
    public static Version parse(String version) {
        if (version == null || !VERSION_PATTERN.matcher(version).matches()) {
            throw new IllegalArgumentException("Not a valid version [%s]".formatted(version));
        }

        String[] splitRevision = version.split("\\.");
        try {
            return new Version(
                    Integer.parseInt(splitRevision[0]),
                    Integer.parseInt(splitRevision[1]),
                    Integer.parseInt(splitRevision[2]));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a valid version [%s]".formatted(version), e);
        }
    }

    /**
     * Compute next version incrementing a given component, lower components are reset
     * @param component version component to increment
     * @return computed {@link Version} instance
     */
    public Version next(Component component) {
        return switch (component) {
            case MAJOR -> new Version(Math.addExact(major, 1), 0, 0);
            case MINOR -> new Version(major, Math.addExact(minor, 1), 0);
            case PATCH -> new Version(major, minor, Math.addExact(patch, 1));
        };
    }

    /**
     * Format version
     * @return formatted version
     */
    public String formatted() {
        return "%s.%s.%s".formatted(major, minor, patch);
    }

    /**
     * Format version adding a suffix
     * @param suffix suffix to be appended
     * @return formated version with suffix appended
     */
    public String formatted(String suffix) {
        return "%s%s".formatted(formatted(), suffix);
    }

    /**
     * Compare versions by {@link Component#MAJOR}, then {@link Component#MINOR}, then {@link Component#PATCH}
     * @param other version to compare with
     * @return negative, zero or positive when this version is lower than, equal to or higher than the other version
     */
    @Override
    public int compareTo(Version other) {
        int majorComparison = Integer.compare(major, other.major);
        if (majorComparison != 0) {
            return majorComparison;
        }

        int minorComparison = Integer.compare(minor, other.minor);
        return minorComparison != 0 ? minorComparison : Integer.compare(patch, other.patch);
    }
}
