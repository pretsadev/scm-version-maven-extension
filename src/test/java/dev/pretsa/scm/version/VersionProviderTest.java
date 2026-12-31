package dev.pretsa.scm.version;

import static dev.pretsa.scm.version.Configuration.*;
import static dev.pretsa.scm.version.ScmVersionProviders.answering;
import static dev.pretsa.scm.version.VersionProviderTest.TestData.from;
import static dev.pretsa.scm.version.VersionProviderTest.TestData.of;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

class VersionProviderTest {

    static final Path dummyPath = Paths.get("dummy");
    static final String CURRENT_SCM_VERSION = "0.0.0";

    static final ScmVersionProvider noReleaseTags = answering((directory, tagConvention) -> Optional.empty());
    static final ScmVersionProvider unreliable = answering((directory, tagConvention) -> {
        throw new ScmVersionException("Shallow git repository [" + directory + "]");
    });

    record TestData(String scmVersion, String expectedVersion, Configuration configuration) {
        static TestData of(String expectedResolvedVersion, String... keys) {
            return from(CURRENT_SCM_VERSION, expectedResolvedVersion, keys);
        }

        static TestData from(String scmVersion, String expectedResolvedVersion, String... keys) {
            Map<String, String> properties = Arrays.stream(keys).collect(Collectors.toMap(key -> key, key -> "true"));
            Configuration config = ConfigurationBuilder.build(dummyPath, properties);
            return new TestData(scmVersion, expectedResolvedVersion, config);
        }
    }

    static Configuration configuration(String... keys) {
        return configuration(Arrays.stream(keys).collect(Collectors.toMap(key -> key, key -> "true")));
    }

    static Configuration configuration(Map<String, String> properties) {
        return ConfigurationBuilder.build(dummyPath, properties);
    }

    static List<TestData> nextSnapshot = List.of(
            of("0.0.1-SNAPSHOT", KEY_NEXT),
            of("0.0.1-SNAPSHOT", KEY_NEXT, KEY_SNAPSHOT),
            of("0.0.1-SNAPSHOT", KEY_NEXT, KEY_SNAPSHOT, KEY_PATCH),
            of("0.1.0-SNAPSHOT", KEY_NEXT, KEY_SNAPSHOT, KEY_MINOR),
            of("1.0.0-SNAPSHOT", KEY_NEXT, KEY_SNAPSHOT, KEY_MAJOR));

    static List<TestData> nextSnapshotShorthand = List.of(
            of("0.0.1-SNAPSHOT", KEY_NEXT_PATCH_SNAPSHOT),
            of("0.1.0-SNAPSHOT", KEY_NEXT_MINOR_SNAPSHOT),
            of("1.0.0-SNAPSHOT", KEY_NEXT_MAJOR_SNAPSHOT));

    static List<TestData> nextRelease = List.of(
            of("0.0.1", KEY_NEXT, KEY_RELEASE),
            of("0.0.1", KEY_NEXT, KEY_RELEASE, KEY_PATCH),
            of("0.1.0", KEY_NEXT, KEY_RELEASE, KEY_MINOR),
            of("1.0.0", KEY_NEXT, KEY_RELEASE, KEY_MAJOR));

    static List<TestData> nextReleaseShorthand = List.of(
            of("0.0.1", KEY_NEXT_PATCH_RELEASE),
            of("0.1.0", KEY_NEXT_MINOR_RELEASE),
            of("1.0.0", KEY_NEXT_MAJOR_RELEASE));

    static List<TestData> current = List.of(
            of("0.0.0-SNAPSHOT", KEY_CURRENT),
            of("0.0.0-SNAPSHOT", KEY_CURRENT, KEY_SNAPSHOT),
            of("0.0.0", KEY_CURRENT, KEY_RELEASE));

    // lower components have to be reset when a higher component is incremented
    static List<TestData> fromNonZeroCurrent = List.of(
            from("1.2.3", "1.2.4-SNAPSHOT", KEY_NEXT),
            from("1.2.3", "1.3.0-SNAPSHOT", KEY_NEXT_MINOR_SNAPSHOT),
            from("1.2.3", "2.0.0-SNAPSHOT", KEY_NEXT_MAJOR_SNAPSHOT),
            from("1.2.3", "1.2.4", KEY_NEXT_PATCH_RELEASE),
            from("1.2.3", "1.3.0", KEY_NEXT, KEY_MINOR, KEY_RELEASE),
            from("1.2.3", "2.0.0", KEY_NEXT_MAJOR_RELEASE),
            from("1.2.3", "1.2.3-SNAPSHOT", KEY_CURRENT),
            from("1.2.3", "1.2.3", KEY_CURRENT, KEY_RELEASE));

    @ParameterizedTest
    @FieldSource("nextSnapshot")
    @FieldSource("nextSnapshotShorthand")
    @FieldSource("nextRelease")
    @FieldSource("nextReleaseShorthand")
    @FieldSource("current")
    @FieldSource("fromNonZeroCurrent")
    void validVersion(TestData testData) {
        // when scm returns the current version
        VersionProvider versionProvider = new VersionProvider(
                answering((repositoryDir, tagConvention) -> Optional.of(Version.parse(testData.scmVersion()))));

        // then the version matches the expected version
        String version = versionProvider.getVersion(testData.configuration());
        assertEquals(testData.expectedVersion(), version);
    }

    @Test
    void snapshotDefaultsToZeroWhenNoReleaseTag() {
        assertEquals("0.0.1-SNAPSHOT", new VersionProvider(noReleaseTags).getVersion(configuration(KEY_NEXT)));
    }

    @Test
    void releaseDefaultsToZeroWhenNoReleaseTag() {
        // a project without any release tag yet, its first release is computed from the default version
        assertEquals("0.0.1", new VersionProvider(noReleaseTags).getVersion(configuration(KEY_NEXT_PATCH_RELEASE)));
    }

    @Test
    void unreliableVersionFailsIdenticallyForSnapshotsAndReleases() {
        // the version would be silently wrong, e.g., on a shallow clone: snapshot and release versions are handled the
        // same way
        VersionProvider versionProvider = new VersionProvider(unreliable);
        Configuration snapshot = configuration(KEY_NEXT);
        Configuration release = configuration(KEY_NEXT_PATCH_RELEASE);
        assertThrows(ScmVersionException.class, () -> versionProvider.getVersion(snapshot));
        assertThrows(ScmVersionException.class, () -> versionProvider.getVersion(release));
    }

    @Test
    void tagModeSelectsTheScmMethod() {
        // given a scm answering a different version for each tag mode
        ScmVersionProvider scm = new ScmVersionProvider() {

            @Override
            public Optional<Version> getNearestVersion(Path directory, TagConvention tagConvention) {
                return Optional.of(new Version(1, 2, 3));
            }

            @Override
            public Optional<Version> getHighestVersion(Path directory, TagConvention tagConvention) {
                return Optional.of(new Version(2, 0, 0));
            }
        };
        VersionProvider versionProvider = new VersionProvider(scm);

        // then the configured tag mode decides which one is asked, nearest being the default
        assertEquals("1.2.3", versionProvider.getVersion(configuration(KEY_CURRENT, KEY_RELEASE)));
        assertEquals("1.2.3", versionProvider.getVersion(configuration(KEY_CURRENT, KEY_RELEASE, KEY_NEAREST)));
        assertEquals("2.0.0", versionProvider.getVersion(configuration(KEY_CURRENT, KEY_RELEASE, KEY_HIGHEST)));
    }

    @Test
    void tagConventionIsPassedToTheScm() {
        // given a scm recording the tag convention it is asked with
        List<TagConvention> asked = new ArrayList<>();
        VersionProvider versionProvider = new VersionProvider(answering((directory, tagConvention) -> {
            asked.add(tagConvention);
            return Optional.of(new Version(1, 2, 3));
        }));

        // then the configured tag convention reaches the scm, any prefix being the default
        versionProvider.getVersion(configuration());
        versionProvider.getVersion(configuration(Map.of(KEY_PREFIX, "app")));
        versionProvider.getVersion(configuration(Map.of(KEY_PREFIX, "app", KEY_PREFIX_SEPARATOR, "_")));
        assertEquals(
                List.of(TagConvention.ANY_PREFIX, new TagConvention("app", "-"), new TagConvention("app", "_")), asked);
    }
}
