package dev.pretsa.scm.version;

/**
 * Thrown when the latest version tag cannot be reliably determined from the scm system e.g., a shallow clone or a read error.
 * The default version must not be assumed, the computed version would be silently wrong
 */
public class ScmTagException extends RuntimeException {

    /**
     * Construct {@link ScmTagException} with a message
     * @param message exception message
     */
    public ScmTagException(String message) {
        super(message);
    }

    /**
     * Construct {@link ScmTagException} with a message and a cause
     * @param message exception message
     * @param cause exception cause
     */
    public ScmTagException(String message, Throwable cause) {
        super(message, cause);
    }
}
