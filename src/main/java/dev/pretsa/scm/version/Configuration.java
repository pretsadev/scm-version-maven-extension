package dev.pretsa.scm.version;

import java.nio.file.Path;

/**
 * Configuration needed to load the current tag from scm and resolve the version
 * @param directory scm repository directory path
 * @param versionType version type
 * @param nextVersionComponent next version component, only valid when version type is {@link VersionType#NEXT}
 * @param versionQualifier version qualifier
 * @param tagMode tag mode, which release tag is the current version
 * @param tagConvention what a release tag looks like
 */
public record Configuration(
        Path directory,
        VersionType versionType,
        Version.Component nextVersionComponent,
        VersionQualifier versionQualifier,
        TagMode tagMode,
        TagConvention tagConvention) {

    /**
     * Property key for the final version to be used as the project version
     */
    public static final String KEY_VERSION = "scm.version";

    /**
     * Property key denoting version type {@link VersionType#CURRENT}
     */
    public static final String KEY_CURRENT = "scm.current";

    /**
     * Property key denoting version type {@link VersionType#NEXT}
     */
    public static final String KEY_NEXT = "scm.next";

    /**
     * Property key denoting next version component {@link Version.Component#MAJOR}
     */
    public static final String KEY_MAJOR = "scm.major";

    /**
     * Property key denoting next version component {@link Version.Component#MINOR}
     */
    public static final String KEY_MINOR = "scm.minor";

    /**
     * Property key denoting next version component {@link Version.Component#PATCH}
     */
    public static final String KEY_PATCH = "scm.patch";

    /**
     * Property key denoting version qualifier {@link VersionQualifier#RELEASE}
     */
    public static final String KEY_RELEASE = "scm.release";

    /**
     * Property key denoting version qualifier {@link VersionQualifier#SNAPSHOT}
     */
    public static final String KEY_SNAPSHOT = "scm.snapshot";

    /**
     * Property key denoting version type {@link VersionType#NEXT}, next version component {@link Version.Component#MAJOR} and version qualifier {@link VersionQualifier#RELEASE}
     */
    public static final String KEY_NEXT_MAJOR_RELEASE = "scm.next.major.release";

    /**
     * Property key denoting version type {@link VersionType#NEXT}, next version component {@link Version.Component#MINOR} and version qualifier {@link VersionQualifier#RELEASE}
     */
    public static final String KEY_NEXT_MINOR_RELEASE = "scm.next.minor.release";

    /**
     * Property key denoting version type {@link VersionType#NEXT}, next version component {@link Version.Component#PATCH} and version qualifier {@link VersionQualifier#RELEASE}
     */
    public static final String KEY_NEXT_PATCH_RELEASE = "scm.next.patch.release";

    /**
     * Property key denoting version type {@link VersionType#NEXT}, next version component {@link Version.Component#MAJOR} and version qualifier {@link VersionQualifier#SNAPSHOT}
     */
    public static final String KEY_NEXT_MAJOR_SNAPSHOT = "scm.next.major.snapshot";

    /**
     * Property key denoting version type {@link VersionType#NEXT}, next version component {@link Version.Component#MINOR} and version qualifier {@link VersionQualifier#SNAPSHOT}
     */
    public static final String KEY_NEXT_MINOR_SNAPSHOT = "scm.next.minor.snapshot";

    /**
     * Property key denoting version type {@link VersionType#NEXT}, next version component {@link Version.Component#PATCH} and version qualifier {@link VersionQualifier#SNAPSHOT}
     */
    public static final String KEY_NEXT_PATCH_SNAPSHOT = "scm.next.patch.snapshot";

    /**
     * Property key denoting tag mode {@link TagMode#NEAREST}
     */
    public static final String KEY_NEAREST = "scm.nearest";

    /**
     * Property key denoting tag mode {@link TagMode#HIGHEST}
     */
    public static final String KEY_HIGHEST = "scm.highest";

    /**
     * Property key denoting the release tag prefix, its value is the prefix e.g., {@code -Dscm.prefix=app} matches {@code app-1.2.3} and {@code app-v1.2.3}.
     * Unlike the other keys the value matters, without it any prefix is accepted
     */
    public static final String KEY_PREFIX = "scm.prefix";

    /**
     * Property key denoting the separator between the release tag prefix and the version, its value is the separator e.g., {@code -Dscm.prefix.separator=_}.
     * Only meaningful together with {@link #KEY_PREFIX}, defaults to a dash
     */
    public static final String KEY_PREFIX_SEPARATOR = "scm.prefix.separator";

    /**
     * Short configuration description text
     * @return configuration description
     */
    public String describe() {
        return switch (versionType) {
            case CURRENT -> "%s %s".formatted(versionType.name(), versionQualifier.name());
            case NEXT -> "%s %s %s".formatted(versionType.name(), nextVersionComponent.name(), versionQualifier.name());
        };
    }
}
