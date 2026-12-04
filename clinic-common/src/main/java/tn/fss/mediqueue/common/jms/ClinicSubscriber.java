package tn.fss.mediqueue.common.jms;

import javax.jms.Connection;
import javax.jms.JMSException;
import javax.jms.MessageConsumer;
import javax.jms.MessageListener;
import javax.jms.Session;
import javax.naming.NamingException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.common.jms.ClinicMessages;
import tn.fss.mediqueue.common.jms.ClinicTopic;
import tn.fss.mediqueue.common.jndi.ResourceLocator;

/** Abonnement JMS non durable. Le listener est exécuté sur le thread JMS. */
public final class ClinicSubscriber implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(ClinicSubscriber.class);
    private final Connection connection;

    public ClinicSubscriber(ResourceLocator resources, ClinicTopic topic, String selector, MessageListener listener)
            throws NamingException, JMSException {
        connection = resources.connectionFactory().createConnection();
        try {
            connection.setExceptionListener(exception -> LOG.error("Abonnement JMS interrompu.", exception));
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            MessageConsumer consumer = session.createConsumer(resources.topic(topic), selector);
            consumer.setMessageListener(listener);
            connection.start();
        } catch (NamingException | JMSException exception) {
            try {
                connection.close();
            } catch (JMSException closeFailure) {
                exception.addSuppressed(closeFailure);
            }
            throw exception;
        }
    }

    public static String forDoctor(long doctorId) {
        return ClinicMessages.DOCTOR_ID + " = " + doctorId;
    }

    @Override
    public void close() throws JMSException {
        connection.close();
    }
}
