package dev.pretsa.scm.version;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class VersionTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "0.0.0",
                "1.2.3",
                "1.20.300",
                "007.0.0",
            })
    void goodVersion(String version) {
        assertDoesNotThrow(() -> Version.parse(version));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "123",
                "12.3",
                "1.2.A",
                "1.2.3A",
                "A.2.3",
                "1A.2.3",
                "1.2.3.4",
                "1..3",
                "1.2.",
                "-1.2.3",
                "+1.2.3",
                "1.2.-3",
                "1.2.3-rc.1",
                "1.2.3-SNAPSHOT",
                "1.2.3+build.5",
                " 1.2.3",
                "1.2.3 ",
                "2147483648.0.0",
            })
    void badVersion(String version) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> Version.parse(version));
        assertTrue(exception.getMessage().contains("Not a valid version"));
    }

    @Test
    void parsesComponents() {
        assertEquals(new Version(1, 20, 300), Version.parse("1.20.300"));
    }

    record NextData(Version current, Version.Component component, Version expected) {}

    static List<NextData> next = List.of(
            new NextData(new Version(0, 0, 0), Version.Component.MAJOR, new Version(1, 0, 0)),
            new NextData(new Version(0, 0, 0), Version.Component.MINOR, new Version(0, 1, 0)),
            new NextData(new Version(0, 0, 0), Version.Component.PATCH, new Version(0, 0, 1)),
            new NextData(new Version(1, 2, 3), Version.Component.MAJOR, new Version(2, 0, 0)),
            new NextData(new Version(1, 2, 3), Version.Component.MINOR, new Version(1, 3, 0)),
            new NextData(new Version(1, 2, 3), Version.Component.PATCH, new Version(1, 2, 4)));

    @ParameterizedTest
    @FieldSource("next")
    void nextResetsLowerComponents(NextData data) {
        assertEquals(data.expected(), data.current().next(data.component()));
    }

    @Test
    void nextOverflowFails() {
        Version maxPatch = new Version(1, 2, Integer.MAX_VALUE);
        assertThrows(ArithmeticException.class, () -> maxPatch.next(Version.Component.PATCH));
    }

    @Test
    void formatsVersion() {
        Version version = new Version(1, 2, 3);
        assertEquals("1.2.3", version.formatted());
        assertEquals("1.2.3-SNAPSHOT", version.formatted(VersionQualifier.SNAPSHOT.suffix()));
    }

    @Test
    void comparesVersionsNumerically() {
        Version version = new Version(1, 2, 3);
        assertEquals(0, version.compareTo(new Version(1, 2, 3)));
        assertTrue(version.compareTo(new Version(1, 2, 4)) < 0);
        assertTrue(version.compareTo(new Version(1, 3, 0)) < 0);
        assertTrue(version.compareTo(new Version(2, 0, 0)) < 0);
        assertTrue(new Version(1, 2, 4).compareTo(version) > 0);
        // 10 is higher than 9, a string comparison would order them the other way around
        assertTrue(new Version(1, 10, 0).compareTo(new Version(1, 9, 9)) > 0);
    }
}
