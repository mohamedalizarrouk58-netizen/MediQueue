package tn.fss.mediqueue.common.model;

import java.io.Serializable;

/** Nombre de consultations terminées pour un médecin sur la période demandée. */
public final class DoctorLoad implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long doctorId;
    private final int completedConsultations;

    public DoctorLoad(long doctorId, int completedConsultations) {
        this.doctorId = doctorId;
        this.completedConsultations = completedConsultations;
    }

    public long getDoctorId() {
        return doctorId;
    }

    public int getCompletedConsultations() {
        return completedConsultations;
    }
}
