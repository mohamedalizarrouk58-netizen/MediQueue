package tn.fss.mediqueue.common.model;

import java.io.Serializable;
import java.time.Instant;

/** Créneau d’un médecin. La borne de fin est exclue. */
public final class Appointment implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long id;
    private final long patientId;
    private final long doctorId;
    private final Instant startAt;
    private final Instant endAt;

    public Appointment(long id, long patientId, long doctorId, Instant startAt, Instant endAt) {
        this.id = id;
        this.patientId = patientId;
        this.doctorId = doctorId;
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public long getId() {
        return id;
    }

    public long getPatientId() {
        return patientId;
    }

    public long getDoctorId() {
        return doctorId;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }
}
