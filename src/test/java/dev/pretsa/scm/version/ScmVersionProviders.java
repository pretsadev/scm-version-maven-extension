package dev.pretsa.scm.version;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * Test doubles for {@link ScmVersionProvider}
 */
public final class ScmVersionProviders {

    private ScmVersionProviders() {}

    /**
     * A scm answering the same whatever the tag mode and the tag convention, it does not care which method is called
     * @param answer the answer for every tag mode and convention
     * @return scm provider
     */
    public static ScmVersionProvider answering(BiFunction<Path, TagConvention, Optional<Version>> answer) {
        return new ScmVersionProvider() {

            @Override
            public Optional<Version> getNearestVersion(Path directory, TagConvention tagConvention) {
                return answer.apply(directory, tagConvention);
            }

            @Override
            public Optional<Version> getHighestVersion(Path directory, TagConvention tagConvention) {
                return answer.apply(directory, tagConvention);
            }
        };
    }
}
