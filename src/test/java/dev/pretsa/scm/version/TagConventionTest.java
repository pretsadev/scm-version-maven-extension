package dev.pretsa.scm.version;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

class TagConventionTest {

    record ReleaseTag(String tag, String expectedVersion) {}

    record ConventionTags(String prefix, String separator, List<ReleaseTag> releaseTags) {}

    static List<ReleaseTag> anyPrefixReleaseTags = List.of(
            new ReleaseTag("1.2.3", "1.2.3"),
            new ReleaseTag("v1.2.3", "1.2.3"),
            new ReleaseTag("myapp-1.2.3", "1.2.3"),
            new ReleaseTag("myapp-v1.2.3", "1.2.3"),
            new ReleaseTag("my-app-v1.2.3", "1.2.3"),
            new ReleaseTag("v-1.2.3", "1.2.3"),
            new ReleaseTag("v1.20.300", "1.20.300"),
            new ReleaseTag("1.02.3", "1.2.3"));

    // the default accepts any prefix, that is loose e.g., a release candidate or a backup counts as a release. A prefix
    // fixes it, see prefixAcceptsOnlyItsOwnTags
    static List<ReleaseTag> anyPrefixLooseTags = List.of(
            new ReleaseTag("rc-1.2.3", "1.2.3"),
            new ReleaseTag("backup-1.2.3", "1.2.3"),
            new ReleaseTag("1.2.3-hotfix-2.0.0", "2.0.0"));

    static List<String> neverReleaseTags = List.of(
            "1.2.3-rc.1",
            "v1.2.3-rc.1",
            "myapp-1.2.3-rc.1",
            "1.2.3.4",
            "1.2.3-SNAPSHOT",
            "1.2.3+build.5",
            "1.2.3-hotfix",
            "v+1.02.003",
            "-1.2.3",
            "non-semantic",
            "1.23",
            "99999999999.0.0");

    static List<ConventionTags> conventions = List.of(
            new ConventionTags(
                    "app",
                    "-",
                    List.of(
                            new ReleaseTag("app-1.2.3", "1.2.3"),
                            new ReleaseTag("app-v1.2.3", "1.2.3"),
                            new ReleaseTag("app-1.02.3", "1.2.3"))),
            new ConventionTags(
                    "app", "_", List.of(new ReleaseTag("app_1.2.3", "1.2.3"), new ReleaseTag("app_v1.2.3", "1.2.3"))),
            new ConventionTags(
                    "release",
                    "/",
                    List.of(new ReleaseTag("release/1.2.3", "1.2.3"), new ReleaseTag("release/v1.2.3", "1.2.3"))),
            new ConventionTags(
                    "JDK", "", List.of(new ReleaseTag("JDK17.0.1", "17.0.1"), new ReleaseTag("JDKv17.0.1", "17.0.1"))),
            // regex metacharacters in the prefix are literal
            new ConventionTags("app.", "-", List.of(new ReleaseTag("app.-1.2.3", "1.2.3"))),
            new ConventionTags("a+b", "-", List.of(new ReleaseTag("a+b-1.2.3", "1.2.3"))));

    // plain versions and the releases of other prefixes, none of them is a release of any convention here
    static List<String> notReleasesOfAnyPrefix = List.of(
            "1.2.3",
            "v1.2.3",
            "myapp-1.2.3",
            "my-app-v1.2.3",
            "lib-9.0.0",
            "App-1.2.3",
            "appX-1.2.3",
            "ab-1.2.3",
            "app-1.2.3-rc.1",
            "app-1.2.3.4",
            "app-1.2.3-SNAPSHOT",
            "app-1.2.3+build.5",
            "app-rc-1.2.3",
            "app-1.2.3-hotfix-2.0.0");

    static List<ReleaseTag> allPrefixedReleaseTags = conventions.stream()
            .flatMap(convention -> convention.releaseTags().stream())
            .toList();

    @ParameterizedTest
    @FieldSource("anyPrefixReleaseTags")
    void anyPrefixAcceptsReleaseTags(ReleaseTag releaseTag) {
        assertEquals(
                Version.parse(releaseTag.expectedVersion()),
                TagConvention.ANY_PREFIX.parse(releaseTag.tag()).orElseThrow());
    }

    @ParameterizedTest
    @FieldSource("anyPrefixLooseTags")
    void anyPrefixIsLoose(ReleaseTag releaseTag) {
        assertEquals(
                Version.parse(releaseTag.expectedVersion()),
                TagConvention.ANY_PREFIX.parse(releaseTag.tag()).orElseThrow());
    }

    @ParameterizedTest
    @FieldSource("neverReleaseTags")
    void neverReleaseTags(String tag) {
        assertTrue(TagConvention.ANY_PREFIX.parse(tag).isEmpty());
        for (ConventionTags convention : conventions) {
            assertTrue(new TagConvention(convention.prefix(), convention.separator())
                    .parse(tag)
                    .isEmpty());
        }
    }

    @ParameterizedTest
    @FieldSource("conventions")
    void prefixAcceptsOnlyItsOwnTags(ConventionTags convention) {
        TagConvention tagConvention = new TagConvention(convention.prefix(), convention.separator());

        for (ReleaseTag releaseTag : convention.releaseTags()) {
            assertEquals(
                    Version.parse(releaseTag.expectedVersion()),
                    tagConvention.parse(releaseTag.tag()).orElseThrow());
        }
        // the tags of the other conventions, plain versions included, are not this convention's releases
        for (ReleaseTag releaseTag : allPrefixedReleaseTags) {
            if (!convention.releaseTags().contains(releaseTag)) {
                assertTrue(tagConvention.parse(releaseTag.tag()).isEmpty());
            }
        }
        for (String tag : notReleasesOfAnyPrefix) {
            assertTrue(tagConvention.parse(tag).isEmpty());
        }
    }

    @Test
    void equalityAndDescription() {
        assertEquals(TagConvention.ANY_PREFIX, new TagConvention("", ""));
        assertEquals(new TagConvention("app", "-"), new TagConvention("app", "-"));
        assertNotEquals(new TagConvention("app", "-"), new TagConvention("app", "_"));
        assertNotEquals(new TagConvention("app", "-"), new TagConvention("lib", "-"));
        assertNotEquals(new TagConvention("app", "-"), "app-");
        assertEquals("any prefix", TagConvention.ANY_PREFIX.toString());
        assertEquals("app-", new TagConvention("app", "-").toString());
    }
}
