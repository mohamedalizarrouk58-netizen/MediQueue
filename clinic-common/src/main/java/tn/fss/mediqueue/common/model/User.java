package tn.fss.mediqueue.common.model;

import java.io.Serializable;

/** Profil utilisateur transmissible au client. */
public final class User implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long id;
    private final String name;
    private final String email;
    private final Role role;
    private final Long serviceId;

    public User(long id, String name, String email, Role role, Long serviceId) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.serviceId = serviceId;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    public Long getServiceId() {
        return serviceId;
    }
}
