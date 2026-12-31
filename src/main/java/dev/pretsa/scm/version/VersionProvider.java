package dev.pretsa.scm.version;

import java.util.Optional;
import org.apache.maven.api.di.Inject;
import org.apache.maven.api.di.Named;
import org.apache.maven.api.di.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compute the project version by getting current version from scm via {@link ScmVersionProvider} then computing the final version based on given configurations
 */
@Named
@Singleton
public class VersionProvider {

    private static final Logger logger = LoggerFactory.getLogger(VersionProvider.class);

    /**
     * Version assumed when the current version cannot be loaded from scm
     */
    private static final Version DEFAULT_VERSION = new Version(0, 0, 0);

    private final ScmVersionProvider scm;

    /**
     * Construct {@link VersionProvider} passing in {@link ScmVersionProvider} that will be used to get the current scm version
     * @param scmVersionProvider provider to get current scm version
     */
    @Inject
    public VersionProvider(ScmVersionProvider scmVersionProvider) {
        this.scm = scmVersionProvider;
    }

    /**
     * Compute version based on given configurations
     * @param configuration configurations
     * @return the computed version
     * @throws ScmVersionException when the current version cannot be reliably loaded from scm, the computed version would be silently wrong
     */
    public String getVersion(Configuration configuration) {
        Version currentVersion = currentVersion(configuration);
        Version finalVersion = switch (configuration.versionType()) {
            case CURRENT -> currentVersion;
            case NEXT -> currentVersion.next(configuration.nextVersionComponent());
        };

        String finalVersionString =
                finalVersion.formatted(configuration.versionQualifier().suffix());
        logger.atInfo()
                .addArgument(Configuration.KEY_VERSION)
                .addArgument(finalVersionString)
                .addArgument(configuration.describe())
                .log("{} property computed to [{}] as the [{}]");

        return finalVersionString;
    }

    /**
     * Get the current version from scm, the release tag that counts as the current one depends on the configured {@link TagMode}.
     * The default version is assumed when there is no version history at all, snapshot and release versions are handled the same way.
     * A version that cannot be reliably determined is never replaced by the default version, it would be silently wrong
     * @param configuration configurations
     * @return current version from scm
     * @throws ScmVersionException when the current version cannot be reliably loaded from scm
     */
    private Version currentVersion(Configuration configuration) {
        // the release tag that counts as the current one depends on the configured tag mode
        Optional<Version> currentVersion = switch (configuration.tagMode()) {
            case NEAREST -> scm.getNearestVersion(configuration.directory(), configuration.tagConvention());
            case HIGHEST -> scm.getHighestVersion(configuration.directory(), configuration.tagConvention());
        };
        if (currentVersion.isPresent()) {
            return currentVersion.get();
        }

        logger.atWarn()
                .addArgument(configuration.directory())
                .addArgument(DEFAULT_VERSION.formatted())
                .log("No current version found in {}, assuming default version [{}]");
        return DEFAULT_VERSION;
    }
}
