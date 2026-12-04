package tn.fss.mediqueue.server;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import tn.fss.mediqueue.common.exception.ConflictException;
import tn.fss.mediqueue.common.exception.EmptyQueueException;
import tn.fss.mediqueue.common.model.ClinicStatistics;
import tn.fss.mediqueue.common.model.Priority;
import tn.fss.mediqueue.common.model.Ticket;
import tn.fss.mediqueue.common.model.TicketStatus;
import tn.fss.mediqueue.server.dao.ClinicDao;
import tn.fss.mediqueue.server.jms.AlertPublisher;
import tn.fss.mediqueue.server.jndi.ClinicDirectory;
import tn.fss.mediqueue.server.queue.PriorityTicketQueue;

/** Chaque scénario dispose de sa propre base H2 et de deux médecins du même service. */
class ClinicWorkflowTest {
    private ClinicDao dao;
    private ClinicDirectory directory;
    private AlertPublisher publisher;
    private ClinicServiceImpl service;
    private String reception;
    private String nurse;
    private long patient;

    @BeforeEach
    void openClinic() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID();
        dao = new ClinicDao(url);
        dao.initialize();
        dao.seedDemo();
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO users SELECT 100, 'Dr Test', 'test@mediqueue.test', "
                    + "role_name, service_id, password_hash FROM users WHERE id = 3");
        }
        directory = new ClinicDirectory(dao);
        publisher = new AlertPublisher(null);
        service = new ClinicServiceImpl(dao, directory, publisher);
        reception = login("accueil");
        nurse = login("triage");
        patient = service.registerPatient(reception, "Test", "Patient", LocalDate.of(2001, 1, 1)).getId();
    }

    @AfterEach
    void closeClinic() throws Exception {
        if (service != null) {
            service.stopScheduler();
            service.closeLab();
        }
        if (publisher != null) publisher.close();
        if (directory != null) directory.close();
        if (dao != null) dao.close();
    }

    private String login(String account) throws Exception {
        return service.login(account + "@mediqueue.test", "MediQueue-demo8").getToken();
    }

    @Test
    void ordreParPrioritePuisArriveePuisIdentifiant() {
        PriorityTicketQueue queue = new PriorityTicketQueue();
        Instant arrival = Instant.parse("2026-01-01T12:00:00Z");
        Ticket last = waiting(1, Priority.LEVEL_4, arrival);
        Ticket second = waiting(3, Priority.LEVEL_2, arrival);
        Ticket first = waiting(2, Priority.LEVEL_2, arrival);
        Ticket third = waiting(4, Priority.LEVEL_2, arrival.plusSeconds(2));
        for (Ticket ticket : Arrays.asList(last, second, first, third)) queue.add(ticket);
        assertEquals(Arrays.asList(first, second, third, last), queue.snapshot());
    }

    private Ticket waiting(long id, Priority priority, Instant arrival) {
        return new Ticket(id, patient, 1, priority, "Test", arrival, TicketStatus.WAITING, null, null);
    }

    @Test
    void escaladeAuSeuilPuisRedemarreLeChronometre() throws Exception {
        Ticket ticket = service.triage(nurse, patient, 1, Priority.LEVEL_3, "Simulation");
        Instant threshold = ticket.getArrivalTime().plusSeconds(1800);
        service.runMaintenance(threshold.minusMillis(1));
        assertEquals(Priority.LEVEL_3, service.getQueue(nurse, 1).get(0).getPriority());
        service.runMaintenance(threshold);
        service.runMaintenance(threshold.plusSeconds(599));
        assertEquals(Priority.LEVEL_2, service.getQueue(nurse, 1).get(0).getPriority());
        service.runMaintenance(threshold.plusSeconds(600));
        assertEquals(Priority.LEVEL_1, service.getQueue(nurse, 1).get(0).getPriority());
    }

    @Test
    void deuxMedecinsUnSeulAppel() throws Exception {
        long ticketId = service.triage(nurse, patient, 1, Priority.LEVEL_2, "Simulation").getId();
        String first = login("medecin");
        String second = login("test");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Long> one = pool.submit(callAfter(start, first));
            Future<Long> two = pool.submit(callAfter(start, second));
            start.countDown();
            List<Long> results = Arrays.asList(one.get(5, TimeUnit.SECONDS), two.get(5, TimeUnit.SECONDS));
            assertTrue(results.contains(ticketId));
            assertTrue(results.contains(0L));
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<Long> callAfter(CountDownLatch start, String token) {
        return () -> {
            start.await();
            try {
                return service.callNext(token).getId();
            } catch (EmptyQueueException expected) {
                return 0L;
            }
        };
    }

    @Test
    void refuseUnChevauchementMaisAccepteDeuxCreneauxContigus() throws Exception {
        Instant start = Instant.now().plusSeconds(3600);
        Instant end = start.plusSeconds(900);
        service.scheduleAppointment(reception, patient, 3, start, end);
        assertThrows(ConflictException.class,
                () -> service.scheduleAppointment(reception, patient, 3, start.minusSeconds(1), end));
        service.scheduleAppointment(reception, patient, 3, end, end.plusSeconds(900));
        service.scheduleAppointment(reception, patient, 100, start, end);
    }

    @Test
    void statistiquesDesConsultationsTerminees() throws Exception {
        String admin = login("admin");
        Instant from = Instant.now().minusSeconds(60);
        Instant to = from.plusSeconds(120);
        assertNull(service.getStatistics(admin, from, to).getAverageWaitMinutes());
        String doctor = login("medecin");
        service.triage(nurse, patient, 1, Priority.LEVEL_4, "Simulation");
        Ticket called = service.callNext(doctor);
        service.finishConsultation(doctor, called.getId(), "Terminé", "");
        ClinicStatistics stats = service.getStatistics(admin, from, to);
        assertNotNull(stats.getAverageWaitMinutes());
        assertEquals(1, stats.getDoctorLoads().stream().filter(load -> load.getDoctorId() == 3)
                .findFirst().get().getCompletedConsultations());
    }
}
