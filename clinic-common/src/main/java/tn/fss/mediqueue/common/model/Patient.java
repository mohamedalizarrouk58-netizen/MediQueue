package tn.fss.mediqueue.common.model;

import java.io.Serializable;
import java.time.LocalDate;

/** Identité fictive enregistrée à l’accueil. */
public final class Patient implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long id;
    private final String firstName;
    private final String lastName;
    private final LocalDate birthDate;

    public Patient(long id, String firstName, String lastName, LocalDate birthDate) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.birthDate = birthDate;
    }

    public long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }
}
