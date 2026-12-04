package tn.fss.mediqueue.common.model;

import java.io.Serializable;

/** Service clinique figurant dans l’annuaire. */
public final class ClinicDepartment implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long id;
    private final String name;

    public ClinicDepartment(long id, String name) {
        this.id = id;
        this.name = name;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
