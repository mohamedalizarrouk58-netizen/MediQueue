package tn.fss.mediqueue.server.corba;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.rmi.RemoteException;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import org.omg.CORBA.ORB;
import org.omg.CORBA.SystemException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tn.fss.mediqueue.server.corba.Lab.LabService;
import tn.fss.mediqueue.server.corba.Lab.LabServiceHelper;

/** Adaptateur IIOP. Une demande acceptée reste rattachée au médecin qui l'a passée. */
public final class LabClient implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(LabClient.class);
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final BiConsumer<Long, String> notifyDoctor;
    private ORB orb;

    public LabClient(BiConsumer<Long, String> notifyDoctor) {
        this.notifyDoctor = notifyDoctor;
    }

    private synchronized LabService resolve() throws IOException {
        Path path = Paths.get(System.getProperty("mediqueue.lab.ior", "lab-python/lab.ior"));
        String ior = new String(Files.readAllBytes(path), StandardCharsets.US_ASCII).trim();
        if (!ior.startsWith("IOR:")) {
            throw new IOException("Référence IOR du laboratoire invalide.");
        }
        if (orb == null) {
            Properties properties = new Properties();
            properties.setProperty("com.sun.CORBA.transport.ORBTCPReadTimeouts", "100:3000:3000:20");
            orb = ORB.init(new String[0], properties);
        }
        return LabServiceHelper.narrow(orb.string_to_object(ior));
    }

    public String submit(long doctorId, long ticketId, String testName) throws RemoteException {
        try {
            LabService service = resolve();
            String id = service.submit(testName);
            poll(service, id, doctorId, ticketId, System.nanoTime() + TimeUnit.MINUTES.toNanos(1));
            return id;
        } catch (IOException | SystemException exception) {
            LOG.warn("Échec de la demande CORBA pour le ticket " + ticketId, exception);
            throw new RemoteException("Laboratoire indisponible. Vérifiez le processus Python et son fichier IOR.");
        }
    }

    private void poll(LabService service, String id, long doctor, long ticket, long deadline) {
        worker.schedule(() -> {
            String prefix = "Laboratoire · ticket " + ticket + " · " + id + " : ";
            try {
                String result = service.getResult(id);
                if (!result.isEmpty()) {
                    notifyDoctor.accept(doctor, prefix + result);
                } else if (System.nanoTime() < deadline) {
                    poll(service, id, doctor, ticket, deadline);
                } else {
                    LOG.warn("Délai dépassé pour l'analyse {}.", id);
                    notifyDoctor.accept(doctor, prefix + "délai de réponse dépassé.");
                }
            } catch (SystemException exception) {
                LOG.warn("Le laboratoire ne répond plus pour la demande " + id, exception);
                notifyDoctor.accept(doctor, prefix + "résultat indisponible.");
            }
        }, 1, TimeUnit.SECONDS);
    }

    @Override
    public synchronized void close() {
        worker.shutdownNow();
        if (orb != null) {
            orb.destroy();
        }
    }
}
