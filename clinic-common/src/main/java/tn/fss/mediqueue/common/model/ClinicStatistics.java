package tn.fss.mediqueue.common.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Statistiques calculées sur les consultations terminées durant la période demandée. */
public final class ClinicStatistics implements Serializable {
    private static final long serialVersionUID = 1L;

    private final Double averageWaitMinutes;
    private final List<DoctorLoad> doctorLoads;

    /** La moyenne vaut null quand la période ne contient aucune consultation terminée. */
    public ClinicStatistics(Double averageWaitMinutes, List<DoctorLoad> doctorLoads) {
        this.averageWaitMinutes = averageWaitMinutes;
        this.doctorLoads = Collections.unmodifiableList(new ArrayList<>(doctorLoads));
    }

    public Double getAverageWaitMinutes() {
        return averageWaitMinutes;
    }

    public List<DoctorLoad> getDoctorLoads() {
        return doctorLoads;
    }
}
