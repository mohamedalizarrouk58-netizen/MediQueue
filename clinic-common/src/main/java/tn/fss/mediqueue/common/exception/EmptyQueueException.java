package tn.fss.mediqueue.common.exception;

/** Aucun ticket en attente dans le service du médecin. */
public final class EmptyQueueException extends Exception {
    private static final long serialVersionUID = 1L;

    public EmptyQueueException(String message) {
        super(message);
    }
}
