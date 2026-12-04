package tn.fss.mediqueue.common.model;

import java.io.Serializable;

/** Jeton opaque et profil renvoyés après authentification. */
public final class Session implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String token;
    private final User user;

    public Session(String token, User user) {
        this.token = token;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public User getUser() {
        return user;
    }
}
