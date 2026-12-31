package dev.pretsa.scm.version;

/**
 * Thrown when the current version cannot be reliably determined from the scm system e.g., a shallow clone or a read error.
 * The default version must not be assumed, the computed version would be silently wrong
 */
public class ScmVersionException extends RuntimeException {

    /**
     * Construct {@link ScmVersionException} with a message
     * @param message exception message
     */
    public ScmVersionException(String message) {
        super(message);
    }

    /**
     * Construct {@link ScmVersionException} with a message and a cause
     * @param message exception message
     * @param cause exception cause
     */
    public ScmVersionException(String message, Throwable cause) {
        super(message, cause);
    }
}
