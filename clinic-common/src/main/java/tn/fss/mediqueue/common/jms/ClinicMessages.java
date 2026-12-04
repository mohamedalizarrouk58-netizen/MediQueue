package tn.fss.mediqueue.common.jms;

/** Noms des propriétés et des champs de messages partagés entre les applications. */
public final class ClinicMessages {
    public static final String SERVICE_ID = "serviceId";
    public static final String DOCTOR_ID = "doctorId";
    public static final String TYPE = "type";
    public static final String WAITING_TICKETS = "waitingTickets";
    public static final String CALLED_TICKET_ID = "calledTicketId";

    private ClinicMessages() {
    }
}
