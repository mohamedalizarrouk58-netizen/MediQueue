package tn.fss.mediqueue.client.console;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.Message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.common.jms.ClinicSubscriber;
import tn.fss.mediqueue.common.jms.ClinicMessages;
import tn.fss.mediqueue.common.jms.ClinicTopic;
import tn.fss.mediqueue.common.jndi.ResourceLocator;

/** Observe en console les mises à jour qui alimenteront l'écran de salle d'attente. */
public final class QueueWatchMain {
    private static final Logger LOG = LoggerFactory.getLogger(QueueWatchMain.class);

    private QueueWatchMain() {
    }

    public static void main(String[] args) throws Exception {
        int expected = args.length == 0 ? 0 : Integer.parseInt(args[0]);
        CountDownLatch updates = new CountDownLatch(expected > 0 ? expected : 1);
        CountDownLatch stopped = new CountDownLatch(1);
        if (expected == 0) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                updates.countDown();
                try {
                    if (!stopped.await(5, TimeUnit.SECONDS)) {
                        LOG.warn("Le délai de fermeture de l’abonnement JMS est atteint.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    LOG.warn("Attente de fermeture de l’abonnement interrompue.", exception);
                }
            }, "queue-watch-shutdown"));
        }
        try (ResourceLocator resources = new ResourceLocator();
                ClinicSubscriber subscriber = new ClinicSubscriber(resources, ClinicTopic.QUEUE_DISPLAY, null,
                        message -> {
                            if (printUpdate(message) && expected > 0) {
                                updates.countDown();
                            }
                        })) {
            System.out.println("Abonnement JMS à la file prêt.");
            if (expected == 0) {
                updates.await();
            } else if (!updates.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Messages JMS attendus : " + updates.getCount());
            }
        } catch (Exception exception) {
            LOG.error("Échec de la surveillance JMS.", exception);
            throw exception;
        } finally {
            stopped.countDown();
        }
    }

    private static boolean printUpdate(Message raw) {
        if (!(raw instanceof MapMessage)) {
            LOG.warn("Format de message JMS inattendu.");
            return false;
        }
        try {
            MapMessage update = (MapMessage) raw;
            String waiting = update.getString(ClinicMessages.WAITING_TICKETS);
            String called = update.itemExists(ClinicMessages.CALLED_TICKET_ID)
                    ? Long.toString(update.getLong(ClinicMessages.CALLED_TICKET_ID)) : "-";
            System.out.printf("%s | service %d | appelé : %s | file : [%s]%n",
                    update.getStringProperty(ClinicMessages.TYPE),
                    update.getLongProperty(ClinicMessages.SERVICE_ID), called, waiting);
            return true;
        } catch (JMSException exception) {
            LOG.error("Impossible de lire une mise à jour JMS.", exception);
            return false;
        }
    }
}
