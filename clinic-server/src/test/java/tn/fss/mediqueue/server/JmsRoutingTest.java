package tn.fss.mediqueue.server;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import javax.jms.Connection;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;

import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tn.fss.mediqueue.common.jms.ClinicTopic;
import tn.fss.mediqueue.common.jndi.ResourceLocator;
import tn.fss.mediqueue.common.model.Priority;
import tn.fss.mediqueue.common.model.Ticket;
import tn.fss.mediqueue.common.model.TicketStatus;
import tn.fss.mediqueue.server.jms.AlertPublisher;

import static org.junit.jupiter.api.Assertions.*;

/** Vérifie le filtrage dans un vrai broker ActiveMQ, sans réserver de port TCP. */
class JmsRoutingTest {
    @Test
    void filtreParServiceEtParMedecin(@TempDir Path folder) throws Exception {
        String name = "test-" + UUID.randomUUID();
        BrokerService broker = new BrokerService();
        broker.setBrokerName(name);
        broker.setPersistent(false);
        broker.setUseJmx(false);
        broker.setUseShutdownHook(false);
        String key = "mediqueue.jndi.config";
        String previous = System.getProperty(key);
        Path config = folder.resolve("jndi.properties");
        Files.write(config, Arrays.asList("java.naming.provider.url=vm://" + name + "?create=false"),
                StandardCharsets.US_ASCII);
        broker.start();
        try {
            System.setProperty(key, config.toString());
            try (ResourceLocator locator = new ResourceLocator(); AlertPublisher publisher = new AlertPublisher(locator)) {
                Connection connection = locator.connectionFactory().createConnection();
                try {
                    Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
                    MessageConsumer service = session.createConsumer(locator.topic(ClinicTopic.URGENT), "serviceId = 1");
                    MessageConsumer elsewhere = session.createConsumer(locator.topic(ClinicTopic.URGENT), "serviceId = 2");
                    MessageConsumer doctor = session.createConsumer(locator.topic(ClinicTopic.DOCTOR_NOTIFICATIONS), "doctorId = 3");
                    MessageConsumer colleague = session.createConsumer(locator.topic(ClinicTopic.DOCTOR_NOTIFICATIONS), "doctorId = 6");
                    connection.start();
                    publisher.urgent(new Ticket(10, 5, 1, Priority.LEVEL_1, "Simulation", Instant.now(),
                            TicketStatus.WAITING, null, null));
                    assertTrue(publisher.notifyDoctor(3, "Résultat fictif"));
                    assertEquals(1L, service.receive(3000).getLongProperty("serviceId"));
                    assertEquals("Résultat fictif", ((TextMessage) doctor.receive(3000)).getText());
                    assertNull(elsewhere.receive(150));
                    assertNull(colleague.receive(150));
                } finally {
                    connection.close();
                }
            }
        } finally {
            if (previous == null) {
                System.clearProperty(key);
            } else {
                System.setProperty(key, previous);
            }
            broker.stop();
            broker.waitUntilStopped();
        }
    }
}
