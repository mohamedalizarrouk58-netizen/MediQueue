package tn.fss.mediqueue.common.jms;

/** Les alias JNDI restent stables lorsque les destinations physiques changent. */
public enum ClinicTopic {
    QUEUE_DISPLAY("QueueDisplay"),
    URGENT("UrgentAlerts"),
    ESCALATION("Escalation"),
    DOCTOR_NOTIFICATIONS("DoctorNotifications");

    private final String jndiName;

    ClinicTopic(String jndiName) {
        this.jndiName = jndiName;
    }

    public String getJndiName() {
        return jndiName;
    }
}
