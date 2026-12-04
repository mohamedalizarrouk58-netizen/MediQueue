package tn.fss.mediqueue.common.exception;

/** Opération incompatible avec l’état courant ou avec un créneau réservé. */
public final class ConflictException extends Exception {
    private static final long serialVersionUID = 1L;

    public ConflictException(String message) {
        super(message);
    }
}
