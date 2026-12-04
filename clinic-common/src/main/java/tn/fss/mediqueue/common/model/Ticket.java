package tn.fss.mediqueue.common.model;

import java.io.Serializable;
import java.time.Instant;

/** Instantané du passage, avec estimation en minutes lorsqu’elle est disponible. */
public final class Ticket implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long id;
    private final long patientId;
    private final long serviceId;
    private final Priority priority;
    private final String reason;
    private final Instant arrivalTime;
    private final TicketStatus status;
    private final Long doctorId;
    private final Long estimatedWaitMinutes;

    public Ticket(long id, long patientId, long serviceId, Priority priority, String reason, Instant arrivalTime, TicketStatus status, Long doctorId, Long estimatedWaitMinutes) {
        this.id = id;
        this.patientId = patientId;
        this.serviceId = serviceId;
        this.priority = priority;
        this.reason = reason;
        this.arrivalTime = arrivalTime;
        this.status = status;
        this.doctorId = doctorId;
        this.estimatedWaitMinutes = estimatedWaitMinutes;
    }

    public long getId() {
        return id;
    }

    public long getPatientId() {
        return patientId;
    }

    public long getServiceId() {
        return serviceId;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getReason() {
        return reason;
    }

    public Instant getArrivalTime() {
        return arrivalTime;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Long getDoctorId() {
        return doctorId;
    }

    public Long getEstimatedWaitMinutes() {
        return estimatedWaitMinutes;
    }
}
