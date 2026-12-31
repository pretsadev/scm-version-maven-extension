package dev.pretsa.scm.version.maven;

import static dev.pretsa.scm.version.Configuration.*;
import static dev.pretsa.scm.version.ScmVersionProviders.answering;
import static org.junit.jupiter.api.Assertions.*;

import dev.pretsa.scm.version.ScmVersionException;
import dev.pretsa.scm.version.ScmVersionProvider;
import dev.pretsa.scm.version.Version;
import dev.pretsa.scm.version.VersionProvider;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.apache.maven.api.ProtoSession;
import org.junit.jupiter.api.Test;

class VersionPropertyContributorTest {

    static final Path dummyPath = Paths.get("dummy");

    static final VersionProvider dummyVersionProvider =
            new VersionProvider(answering((repositoryDir, tagConvention) -> Optional.of(new Version(1, 2, 3))));

    static final ScmVersionProvider unreliable = answering((repositoryDir, tagConvention) -> {
        throw new ScmVersionException("Shallow git repository [" + repositoryDir + "]");
    });

    // maven user properties can be immutable, the builder keeps whatever it is given
    static ProtoSession protoSession(Map<String, String> userProperties) {
        return ProtoSession.newBuilder()
                .withUserProperties(userProperties)
                .withSystemProperties(Map.of())
                .withStartTime(Instant.now())
                .withTopDirectory(dummyPath)
                .withRootDirectory(dummyPath)
                .build();
    }

    @Test
    void scmVersionPropertyDefined() {
        // given a VersionPropertyContributor
        VersionPropertyContributor versionPropertyContributor = new VersionPropertyContributor(dummyVersionProvider);

        // when the input user properties have scm.version property present
        Map<String, String> inputUserProperties = Map.of(KEY_VERSION, "4.5.6");

        // then output user properties should be the same as input user properties, no calculations are done
        Map<String, String> outputUserProperties =
                versionPropertyContributor.contribute(protoSession(inputUserProperties));
        assertEquals(inputUserProperties, outputUserProperties);
    }

    @Test
    void delegateToVersionProvider() {
        // given a VersionPropertyContributor
        VersionPropertyContributor versionPropertyContributor = new VersionPropertyContributor(dummyVersionProvider);

        // when the input user properties have valid configuration present
        Map<String, String> inputUserProperties = Map.of();

        // then output user properties should contain the version computed by version provider
        Map<String, String> outputUserProperties =
                versionPropertyContributor.contribute(protoSession(inputUserProperties));
        assertNotNull(outputUserProperties);
        assertEquals("1.2.4-SNAPSHOT", outputUserProperties.get(KEY_VERSION));
    }

    @Test
    void preservesUserProperties() {
        // given a VersionPropertyContributor
        VersionPropertyContributor versionPropertyContributor = new VersionPropertyContributor(dummyVersionProvider);

        // when the input user properties carry configuration and unrelated properties
        Map<String, String> inputUserProperties =
                Map.of(KEY_NEXT_MINOR_SNAPSHOT, "true", "unrelated.property", "keep-me", "skipTests", "true");

        // then maven replaces user properties with the output, all of them have to be carried over next to the computed
        // version
        Map<String, String> outputUserProperties =
                versionPropertyContributor.contribute(protoSession(inputUserProperties));
        assertEquals("1.3.0-SNAPSHOT", outputUserProperties.get(KEY_VERSION));
        inputUserProperties.forEach((key, value) -> assertEquals(value, outputUserProperties.get(key)));
        assertEquals(inputUserProperties.size() + 1, outputUserProperties.size());
    }

    @Test
    void conflictingConfigurationFails() {
        // given a VersionPropertyContributor
        VersionPropertyContributor versionPropertyContributor = new VersionPropertyContributor(dummyVersionProvider);

        // when the input user properties have conflicting configuration
        Map<String, String> inputUserProperties = Map.of(KEY_CURRENT, "true", KEY_NEXT, "true");

        // then the failure propagates to fail the build with the cause instead of returning properties without
        // scm.version
        ProtoSession protoSession = protoSession(inputUserProperties);
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> versionPropertyContributor.contribute(protoSession));
        assertTrue(exception.getMessage().contains("Multiple version types"));
    }

    @Test
    void conflictingTagModeFails() {
        // given a VersionPropertyContributor
        VersionPropertyContributor versionPropertyContributor = new VersionPropertyContributor(dummyVersionProvider);

        // when the input user properties have conflicting tag modes
        Map<String, String> inputUserProperties = Map.of(KEY_NEAREST, "true", KEY_HIGHEST, "true");

        // then the failure propagates to fail the build with the cause
        ProtoSession protoSession = protoSession(inputUserProperties);
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> versionPropertyContributor.contribute(protoSession));
        assertTrue(exception.getMessage().contains("Multiple tag modes"));
    }

    @Test
    void unreliableVersionFails() {
        // given a VersionPropertyContributor backed by a scm whose version cannot be reliably determined
        VersionPropertyContributor versionPropertyContributor =
                new VersionPropertyContributor(new VersionProvider(unreliable));

        // when a snapshot version is requested
        Map<String, String> inputUserProperties = Map.of(KEY_NEXT, "true");

        // then the failure propagates to fail the build, the default version would be silently wrong
        ProtoSession protoSession = protoSession(inputUserProperties);
        assertThrows(ScmVersionException.class, () -> versionPropertyContributor.contribute(protoSession));
    }
}
