package dev.pretsa.scm.version;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Function;

/**
 * Test doubles for {@link ScmVersionProvider}
 */
public final class ScmVersionProviders {

    private ScmVersionProviders() {}

    /**
     * A scm answering the same whatever the tag mode, it does not care which method is called
     * @param answer the answer for every tag mode
     * @return scm provider
     */
    public static ScmVersionProvider answering(Function<Path, Optional<Version>> answer) {
        return new ScmVersionProvider() {

            @Override
            public Optional<Version> getNearestVersion(Path directory) {
                return answer.apply(directory);
            }

            @Override
            public Optional<Version> getHighestVersion(Path directory) {
                return answer.apply(directory);
            }
        };
    }
}
