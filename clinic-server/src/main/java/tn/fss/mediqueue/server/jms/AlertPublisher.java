package tn.fss.mediqueue.server.jms;

import java.util.List;
import java.util.stream.Collectors;

import javax.jms.Connection;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.naming.NamingException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.common.jms.ClinicMessages;
import tn.fss.mediqueue.common.jms.ClinicTopic;
import tn.fss.mediqueue.common.jndi.ResourceLocator;
import tn.fss.mediqueue.common.model.Ticket;

/** Publie les événements après l’écriture métier. Le verrou du service sérialise les envois. */
public final class AlertPublisher implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(AlertPublisher.class);

    private final java.util.Map<ClinicTopic, MessageProducer> channels = new java.util.EnumMap<>(ClinicTopic.class);
    private final Connection connection;
    private final Session session;
    private final MessageProducer display;

    /** En mode RMI seul, une configuration nulle désactive les publications. */
    public AlertPublisher(ResourceLocator resources) throws JMSException, NamingException {
        if (resources == null) {
            connection = null;
            session = null;
            display = null;
            return;
        }
        connection = resources.connectionFactory().createConnection();
        try {
            connection.setExceptionListener(exception -> LOG.error("Connexion JMS interrompue.", exception));
            session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            display = session.createProducer(resources.topic(ClinicTopic.QUEUE_DISPLAY));
            display.setDeliveryMode(DeliveryMode.NON_PERSISTENT);
            for (ClinicTopic topic : new ClinicTopic[]{ClinicTopic.URGENT, ClinicTopic.ESCALATION, ClinicTopic.DOCTOR_NOTIFICATIONS}) {
                channels.put(topic, session.createProducer(resources.topic(topic)));
            }
        } catch (JMSException | NamingException exception) {
            try {
                connection.close();
            } catch (JMSException closeFailure) {
                exception.addSuppressed(closeFailure);
            }
            throw exception;
        }
    }

    // Une session JMS est utilisée par plusieurs threads RMI, le labo et le planificateur.
    public synchronized void queueChanged(long serviceId, List<Ticket> waiting, Ticket called) {
        if (display == null) {
            return;
        }
        try {
            MapMessage message = session.createMapMessage();
            message.setLongProperty(ClinicMessages.SERVICE_ID, serviceId);
            message.setStringProperty(ClinicMessages.TYPE, called == null ? "QUEUE_UPDATED" : "PATIENT_CALLED");
            message.setString(ClinicMessages.WAITING_TICKETS, waiting.stream()
                    .map(ticket -> Long.toString(ticket.getId())).collect(Collectors.joining(",")));
            if (called != null) {
                message.setLong(ClinicMessages.CALLED_TICKET_ID, called.getId());
            }
            display.send(message);
        } catch (JMSException exception) {
            // L'appel est déjà enregistré dans H2. Un nouvel appel RMI attribuerait un autre ticket.
            LOG.error("Échec de publication de la file du service {}.", serviceId, exception);
        }
    }

    public void urgent(Ticket ticket) {
        send(ClinicTopic.URGENT, ClinicMessages.SERVICE_ID, ticket.getServiceId(), "Code rouge : ticket " + ticket.getId());
    }

    public void escalation(Ticket ticket) {
        send(ClinicTopic.ESCALATION, ClinicMessages.SERVICE_ID, ticket.getServiceId(),
                "Ticket " + ticket.getId() + " remonté en priorité " + ticket.getPriority().getLevel());
    }

    public boolean notifyDoctor(long doctorId, String content) {
        return send(ClinicTopic.DOCTOR_NOTIFICATIONS, ClinicMessages.DOCTOR_ID, doctorId, content);
    }

    private synchronized boolean send(ClinicTopic topic, String property, long target, String content) {
        if (session == null) {
            return false;
        }
        try {
            javax.jms.TextMessage message = session.createTextMessage(content);
            message.setLongProperty(property, target);
            channels.get(topic).send(message);
            return true;
        } catch (JMSException exception) {
            LOG.error("Échec de publication sur " + topic, exception);
            return false;
        }
    }

    @Override
    public synchronized void close() throws JMSException {
        if (connection != null) {
            connection.close();
        }
    }
}
