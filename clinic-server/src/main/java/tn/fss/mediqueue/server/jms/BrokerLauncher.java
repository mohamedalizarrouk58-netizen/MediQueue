package tn.fss.mediqueue.server.jms;

import org.apache.activemq.broker.BrokerService;

import tn.fss.mediqueue.common.jndi.ResourceLocator;

/** Gère le cycle de vie du broker embarqué. H2 conserve l’état métier. */
public final class BrokerLauncher implements AutoCloseable {
    private final BrokerService broker = new BrokerService();

    public BrokerLauncher(ResourceLocator resources) throws Exception {
        broker.setBrokerName("mediqueue");
        broker.setPersistent(false);
        broker.setUseJmx(false);
        broker.setUseShutdownHook(false);
        try {
            broker.addConnector(resources.property("mediqueue.broker.bind"));
            broker.start();
            if (!broker.waitUntilStarted()) {
                throw new IllegalStateException("Le broker embarqué n'a pas démarré.");
            }
        } catch (Exception exception) {
            try {
                close();
            } catch (Exception closeFailure) {
                exception.addSuppressed(closeFailure);
            }
            throw exception;
        }
    }

    @Override
    public void close() throws Exception {
        broker.stop();
        broker.waitUntilStopped();
    }
}
