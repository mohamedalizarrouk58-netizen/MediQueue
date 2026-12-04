package tn.fss.mediqueue.common.exception;

/** Données de saisie invalides. */
public final class ValidationException extends Exception {
    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(message);
    }
}
