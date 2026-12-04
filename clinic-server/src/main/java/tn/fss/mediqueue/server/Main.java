package tn.fss.mediqueue.server;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.rmi.NoSuchObjectException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.RMIServerSocketFactory;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.common.jndi.ResourceLocator;
import tn.fss.mediqueue.common.remote.ClinicService;
import tn.fss.mediqueue.server.dao.ClinicDao;
import tn.fss.mediqueue.server.jms.AlertPublisher;
import tn.fss.mediqueue.server.jms.BrokerLauncher;
import tn.fss.mediqueue.server.jndi.ClinicDirectory;

public final class Main {
    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        CountDownLatch stop = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            stop.countDown();
            try {
                if (!stopped.await(10, TimeUnit.SECONDS)) {
                    LOG.warn("Le délai maximal de fermeture du serveur est atteint.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                LOG.warn("Attente de fermeture interrompue.", exception);
            }
        }, "mediqueue-shutdown"));

        try {
            run(stop);
        } catch (Exception exception) {
            LOG.error("Arrêt du serveur MediQueue.", exception);
            throw exception;
        } finally {
            stopped.countDown();
        }
    }

    private static void run(CountDownLatch stop) throws Exception {
        // La simulation écoute uniquement sur la boucle locale.
        System.setProperty("java.rmi.server.hostname", "127.0.0.1");
        Path database = Paths.get(System.getProperty("mediqueue.db.path", "data/mediqueue")).toAbsolutePath();
        Files.createDirectories(database.getParent());
        try (ClinicDao dao = new ClinicDao("jdbc:h2:file:" + database)) {
            serve(stop, database, dao);
        }
    }

    private static void serve(CountDownLatch stop, Path database, ClinicDao dao) throws Exception {
        dao.initialize();
        dao.seedDemo();
        boolean jmsEnabled = Boolean.parseBoolean(System.getProperty("mediqueue.jms.enabled", "true"));

        try (ClinicDirectory directory = new ClinicDirectory(dao);
                ResourceLocator resources = jmsEnabled ? new ResourceLocator() : null;
                BrokerLauncher broker = resources != null
                        && Boolean.parseBoolean(resources.property("mediqueue.broker.embedded"))
                        ? new BrokerLauncher(resources) : null;
                AlertPublisher publisher = new AlertPublisher(resources)) {
            ClinicServiceImpl service = new ClinicServiceImpl(dao, directory, publisher);
            RMIServerSocketFactory sockets = Main::bindLoopback;
            Registry registry = LocateRegistry.createRegistry(ClinicService.REGISTRY_PORT, null, sockets);
            try {
                ClinicService stub = (ClinicService) UnicastRemoteObject.exportObject(service, 0, null, sockets);
                registry.rebind(ClinicService.BINDING_NAME, stub);
                service.startScheduler();
                LOG.info("MediQueue prêt. Registre RMI : {}. JMS : {}. Base H2 : {}.",
                        ClinicService.REGISTRY_PORT, jmsEnabled ? "actif" : "désactivé", database);
                stop.await();
            } finally {
                service.stopScheduler();
                service.closeLab();
                unexport(service);
                unexport(registry);
            }
        }
    }

    private static ServerSocket bindLoopback(int port) throws IOException {
        ServerSocket socket = new ServerSocket();
        try {
            socket.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port));
            return socket;
        } catch (IOException exception) {
            try {
                socket.close();
            } catch (IOException closeFailure) {
                exception.addSuppressed(closeFailure);
            }
            throw exception;
        }
    }

    private static void unexport(java.rmi.Remote object) {
        try {
            UnicastRemoteObject.unexportObject(object, true);
        } catch (NoSuchObjectException exception) {
            LOG.debug("Objet RMI déjà indisponible.", exception);
        }
    }
}
