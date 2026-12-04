package tn.fss.mediqueue.common.exception;

/** Identifiants, session ou autorisation refusés. */
public final class AuthException extends Exception {
    private static final long serialVersionUID = 1L;

    public AuthException(String message) {
        super(message);
    }
}
