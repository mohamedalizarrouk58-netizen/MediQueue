package tn.fss.mediqueue.common.model;

import java.io.Serializable;
import java.time.Instant;

/** Résultat d’analyse destiné au médecin demandeur. */
public final class LabResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String requestId;
    private final long ticketId;
    private final long doctorId;
    private final String result;
    private final Instant completedAt;

    public LabResult(String requestId, long ticketId, long doctorId, String result, Instant completedAt) {
        this.requestId = requestId;
        this.ticketId = ticketId;
        this.doctorId = doctorId;
        this.result = result;
        this.completedAt = completedAt;
    }

    public String getRequestId() {
        return requestId;
    }

    public long getTicketId() {
        return ticketId;
    }

    public long getDoctorId() {
        return doctorId;
    }

    public String getResult() {
        return result;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
