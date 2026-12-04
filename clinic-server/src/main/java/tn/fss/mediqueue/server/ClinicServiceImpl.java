package tn.fss.mediqueue.server;

import java.nio.charset.StandardCharsets;
import java.rmi.RemoteException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.common.exception.AuthException;
import tn.fss.mediqueue.common.exception.ConflictException;
import tn.fss.mediqueue.common.exception.EmptyQueueException;
import tn.fss.mediqueue.common.exception.ValidationException;
import tn.fss.mediqueue.common.model.Appointment;
import tn.fss.mediqueue.common.model.ClinicDepartment;
import tn.fss.mediqueue.common.model.ClinicStatistics;
import tn.fss.mediqueue.common.model.Patient;
import tn.fss.mediqueue.common.model.Priority;
import tn.fss.mediqueue.common.model.Role;
import tn.fss.mediqueue.common.model.Session;
import tn.fss.mediqueue.common.model.Ticket;
import tn.fss.mediqueue.common.model.TicketStatus;
import tn.fss.mediqueue.common.model.User;
import tn.fss.mediqueue.common.remote.ClinicService;
import tn.fss.mediqueue.server.dao.ClinicDao;
import tn.fss.mediqueue.server.corba.LabClient;
import tn.fss.mediqueue.server.jms.AlertPublisher;
import tn.fss.mediqueue.server.jndi.ClinicDirectory;
import tn.fss.mediqueue.server.queue.PriorityTicketQueue;

public final class ClinicServiceImpl implements ClinicService {
    private static final Logger LOG = LoggerFactory.getLogger(ClinicServiceImpl.class);
    private static final Duration SESSION_DURATION = Duration.ofHours(8);
    private static final long DEFAULT_CONSULTATION_MS = Duration.ofMinutes(10).toMillis();

    private final ClinicDao dao;
    private final ClinicDirectory directory;
    private final AlertPublisher publisher;
    private final LabClient lab;
    private final Map<String, Login> sessions = new ConcurrentHashMap<>();
    private final Map<Long, PriorityTicketQueue> queues = new HashMap<>();
    private final Map<Long, Ticket> consultations = new HashMap<>();

    // Le verrou couvre ensemble les écritures H2, la file et l'attribution à un médecin.
    private final ReentrantLock ticketLock = new ReentrantLock();
    private final java.util.concurrent.ScheduledExecutorService scheduler =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(task -> new Thread(task, "clinique-planificateur"));

    public void startScheduler() {
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                runMaintenance(now());
            } catch (SQLException | RuntimeException exception) {
                LOG.error("Échec du contrôle périodique.", exception);
            }
        }, 0, 15, java.util.concurrent.TimeUnit.SECONDS);
    }

    public void stopScheduler() {
        scheduler.shutdownNow();
        try {
            if (!scheduler.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)) {
                LOG.warn("Le planificateur termine son opération courante.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOG.warn("Attente de fermeture interrompue.", exception);
        }
    }

    void runMaintenance(Instant at) throws SQLException {
        ticketLock.lock();
        try {
            for (Ticket ticket : dao.overdue(at)) {
                dao.promote(ticket, at);
                Priority next = Priority.valueOf("LEVEL_" + (ticket.getPriority().getLevel() - 1));
                Ticket promoted = new Ticket(ticket.getId(), ticket.getPatientId(), ticket.getServiceId(),
                        next, ticket.getReason(), ticket.getArrivalTime(), ticket.getStatus(), null, null);
                PriorityTicketQueue queue = queues.get(ticket.getServiceId());
                queue.replacePriority(promoted);
                publisher.escalation(promoted);
                if (next == Priority.LEVEL_1) {
                    publisher.urgent(promoted);
                }
                publisher.queueChanged(ticket.getServiceId(), queue.snapshot(), null);
            }
            // Un écran qui vient de s'abonner reçoit aussi l'état des files déjà constituées.
            for (Map.Entry<Long, PriorityTicketQueue> service : queues.entrySet()) {
                publisher.queueChanged(service.getKey(), service.getValue().snapshot(), null);
            }
            for (Appointment appointment : dao.pendingReminders(at)) {
                if (publisher.notifyDoctor(appointment.getDoctorId(), "Rappel du rendez-vous n° "
                        + appointment.getId() + " prévu à " + appointment.getStartAt())) {
                    dao.markReminded(appointment.getId());
                }
            }
        } finally {
            ticketLock.unlock();
        }
    }

    public ClinicServiceImpl(ClinicDao dao, ClinicDirectory directory, AlertPublisher publisher)
            throws SQLException, RemoteException {
        this.dao = dao;
        this.directory = directory;
        this.publisher = publisher;
        this.lab = new LabClient(publisher::notifyDoctor);
        for (ClinicDepartment department : directory.services()) {
            queues.put(department.getId(), new PriorityTicketQueue());
        }
        for (Ticket ticket : dao.activeTickets()) {
            if (ticket.getStatus() == TicketStatus.WAITING) {
                queues.get(ticket.getServiceId()).add(ticket);
            } else {
                consultations.put(ticket.getDoctorId(), ticket);
            }
        }
    }

    @Override
    public Session login(String email, String password) throws RemoteException, AuthException {
        if (email == null || email.length() > 254 || password == null || password.length() > 72
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new AuthException("Identifiants invalides.");
        }
        User user = sql(() -> dao.authenticate(email.trim().toLowerCase(Locale.ROOT), password));
        if (user == null) {
            throw new AuthException("Identifiants invalides.");
        }
        Instant now = Instant.now();
        sessions.values().removeIf(login -> !login.expiresAt.isAfter(now));
        String token = UUID.randomUUID().toString();
        sessions.put(token, new Login(user, now.plus(SESSION_DURATION)));
        return new Session(token, user);
    }

    @Override
    public List<ClinicDepartment> listServices(String token) throws RemoteException, AuthException {
        requireUser(token);
        return directory.services();
    }

    @Override
    public List<User> listDoctors(String token, long serviceId)
            throws RemoteException, AuthException, ValidationException {
        requireUser(token);
        queueFor(serviceId);
        return directory.doctors(serviceId);
    }

    @Override
    public Patient registerPatient(String token, String firstName, String lastName, LocalDate birthDate)
            throws RemoteException, AuthException, ValidationException {
        requireUser(token, Role.RECEPTION);
        String first = requiredText(firstName, 100, "Prénom");
        String last = requiredText(lastName, 100, "Nom");
        if (birthDate == null || birthDate.getYear() < 1900 || birthDate.isAfter(LocalDate.now())) {
            throw new ValidationException("Date de naissance invalide.");
        }
        return sql(() -> dao.insertPatient(first, last, birthDate));
    }

    @Override
    public List<Patient> listPatients(String token) throws RemoteException, AuthException {
        requireUser(token, Role.RECEPTION, Role.INFIRMIER, Role.MEDECIN);
        return sql(dao::patients);
    }

    @Override
    public Ticket triage(String token, long patientId, long serviceId, Priority priority, String reason)
            throws RemoteException, AuthException, ValidationException, ConflictException {
        requireUser(token, Role.INFIRMIER);
        PriorityTicketQueue queue = queueFor(serviceId);
        String validatedReason = requiredText(reason, 500, "Motif");
        if (priority == null || !sql(() -> dao.patientExists(patientId))) {
            throw new ValidationException("Patient ou priorité invalide.");
        }

        ticketLock.lock();
        try {
            if (queues.values().stream().anyMatch(item -> item.containsPatient(patientId))
                    || consultations.values().stream().anyMatch(ticket -> ticket.getPatientId() == patientId)) {
                throw new ConflictException("Ce patient a déjà un passage en cours.");
            }
            Instant arrival = now();
            Ticket ticket = sql(() -> dao.insertTicket(patientId, serviceId, priority, validatedReason, arrival));
            queue.add(ticket);
            if (priority == Priority.LEVEL_1) {
                publisher.urgent(ticket);
            }
            publisher.queueChanged(serviceId, queue.snapshot(), null);
            return ticket;
        } finally {
            ticketLock.unlock();
        }
    }

    @Override
    public List<Ticket> getQueue(String token, long serviceId)
            throws RemoteException, AuthException, ValidationException {
        User user = requireUser(token);
        PriorityTicketQueue queue = queueFor(serviceId);
        if (user.getRole() == Role.MEDECIN && !Long.valueOf(serviceId).equals(user.getServiceId())) {
            throw new AuthException("Cette file appartient à un autre service.");
        }

        ticketLock.lock();
        try {
            List<Ticket> ordered = queue.snapshot();
            if (ordered.isEmpty()) {
                return ordered;
            }
            double average = sql(() -> dao.recentDurations(serviceId)).stream()
                    .mapToLong(duration -> Math.max(0L, duration)).average().orElse(DEFAULT_CONSULTATION_MS);
            int doctorCount = Math.max(1, directory.doctors(serviceId).size());
            long busyCount = consultations.values().stream()
                    .filter(ticket -> ticket.getServiceId() == serviceId).count();
            List<Ticket> estimated = new ArrayList<>();
            for (int i = 0; i < ordered.size(); i++) {
                long waves = (i + busyCount) / doctorCount;
                long waitMinutes = (long) Math.ceil(waves * average / 60_000.0);
                estimated.add(copyTicket(ordered.get(i), TicketStatus.WAITING, null, waitMinutes));
            }
            return estimated;
        } finally {
            ticketLock.unlock();
        }
    }

    @Override
    public Ticket getActiveConsultation(String token) throws AuthException {
        User doctor = requireUser(token, Role.MEDECIN);
        ticketLock.lock();
        try {
            return consultations.get(doctor.getId());
        } finally {
            ticketLock.unlock();
        }
    }

    @Override
    public Ticket callNext(String token) throws RemoteException, AuthException, EmptyQueueException, ConflictException {
        User doctor = requireUser(token, Role.MEDECIN);
        PriorityTicketQueue queue = queues.get(doctor.getServiceId());
        ticketLock.lock();
        try {
            if (consultations.containsKey(doctor.getId())) {
                throw new ConflictException("Terminez la consultation en cours avant un nouvel appel.");
            }
            Ticket next = queue.peek();
            if (next == null) {
                throw new EmptyQueueException("La file de votre service est vide.");
            }
            sql(() -> {
                dao.markCalled(next.getId(), doctor.getId(), now());
                return null;
            });
            queue.removeHead();
            Ticket called = copyTicket(next, TicketStatus.IN_CONSULTATION, doctor.getId(), null);
            consultations.put(doctor.getId(), called);
            publisher.queueChanged(called.getServiceId(), queue.snapshot(), called);
            return called;
        } finally {
            ticketLock.unlock();
        }
    }

    @Override
    public Ticket finishConsultation(String token, long ticketId, String notes, String prescription)
            throws RemoteException, AuthException, ValidationException, ConflictException {
        User doctor = requireUser(token, Role.MEDECIN);
        String validatedNotes = requiredText(notes, 2000, "Notes");
        if (prescription != null && prescription.length() > 2000) {
            throw new ValidationException("Prescription trop longue.");
        }
        ticketLock.lock();
        try {
            Ticket active = consultations.get(doctor.getId());
            if (active == null || active.getId() != ticketId) {
                throw new ConflictException("Ce ticket ne correspond pas à votre consultation en cours.");
            }
            sql(() -> {
                dao.finish(ticketId, doctor.getId(), validatedNotes, prescription, now());
                return null;
            });
            consultations.remove(doctor.getId());
            return copyTicket(active, TicketStatus.COMPLETED, doctor.getId(), null);
        } finally {
            ticketLock.unlock();
        }
    }

    @Override
    public String requestLabTest(String token, long ticketId, String testName)
            throws RemoteException, AuthException, ValidationException, ConflictException {
        User doctor = requireUser(token, Role.MEDECIN);
        String name = requiredText(testName, 120, "Analyse");
        ticketLock.lock();
        try {
            Ticket active = consultations.get(doctor.getId());
            if (active == null || active.getId() != ticketId) {
                throw new ConflictException("Cette analyse nécessite une consultation en cours du médecin.");
            }
        } finally {
            ticketLock.unlock();
        }
        // L'appel réseau ne bloque pas les autres opérations sur la file.
        return lab.submit(doctor.getId(), ticketId, name);
    }

    public void closeLab() {
        lab.close();
    }

    @Override
    public Appointment scheduleAppointment(String token, long patientId, long doctorId, Instant startAt,
            Instant endAt) throws AuthException, ValidationException, RemoteException, ConflictException {
        requireUser(token, Role.RECEPTION);
        validateInterval(startAt, endAt);
        if (startAt.isBefore(now()) || !sql(() -> dao.patientExists(patientId)) || !sql(() -> dao.isDoctor(doctorId))) {
            throw new ValidationException("Vérifiez le patient, le médecin et la date future du rendez-vous.");
        }
        // Un serveur est seul propriétaire de la base fichier. Aucune réservation ne peut
        // s'intercaler entre la vérification des bornes et l'insertion.
        ticketLock.lock();
        try {
            if (sql(() -> dao.overlaps(doctorId, startAt.toEpochMilli(), endAt.toEpochMilli()))) {
                throw new ConflictException("Ce médecin a déjà un rendez-vous pendant ce créneau.");
            }
            return sql(() -> dao.book(patientId, doctorId, startAt, endAt));
        } finally {
            ticketLock.unlock();
        }
    }

    @Override
    public ClinicStatistics getStatistics(String token, Instant fromInclusive, Instant toExclusive)
            throws AuthException, ValidationException, RemoteException {
        requireUser(token, Role.ADMIN);
        validateInterval(fromInclusive, toExclusive);
        ticketLock.lock();
        try {
            return sql(() -> dao.statistics(fromInclusive.toEpochMilli(), toExclusive.toEpochMilli()));
        } finally {
            ticketLock.unlock();
        }
    }

    private static void validateInterval(Instant start, Instant end) throws ValidationException {
        try {
            if (start != null && end != null && start.toEpochMilli() < end.toEpochMilli()) {
                return;
            }
        } catch (ArithmeticException invalidInstant) {
            LOG.debug("Date hors plage JDBC.", invalidInstant);
        }
        throw new ValidationException("La fin de la période doit suivre son début.");
    }

    private PriorityTicketQueue queueFor(long serviceId) throws ValidationException {
        PriorityTicketQueue queue = queues.get(serviceId);
        if (queue == null) {
            throw new ValidationException("Service inconnu.");
        }
        return queue;
    }

    private User requireUser(String token, Role... roles) throws AuthException {
        Login login = token == null ? null : sessions.get(token);
        if (login == null || !login.expiresAt.isAfter(Instant.now())) {
            throw new AuthException("Session invalide ou expirée.");
        }
        for (Role role : roles) {
            if (role == login.user.getRole()) {
                return login.user;
            }
        }
        if (roles.length != 0) {
            throw new AuthException("Votre rôle ne permet pas cette opération.");
        }
        return login.user;
    }

    private static String requiredText(String value, int maxLength, String field) throws ValidationException {
        if (value == null || value.length() > maxLength || value.trim().isEmpty()) {
            throw new ValidationException(field + " obligatoire (maximum " + maxLength + " caractères).");
        }
        return value.trim();
    }

    private static Ticket copyTicket(Ticket source, TicketStatus status, Long doctorId, Long waitMinutes) {
        return new Ticket(source.getId(), source.getPatientId(), source.getServiceId(), source.getPriority(),
                source.getReason(), source.getArrivalTime(), status, doctorId, waitMinutes);
    }

    private static Instant now() {
        return Instant.ofEpochMilli(System.currentTimeMillis());
    }

    private static <T> T sql(SqlOperation<T> operation) throws RemoteException {
        try {
            return operation.run();
        } catch (SQLException exception) {
            LOG.error("Échec d’une opération H2.", exception);
            throw new RemoteException("La base de données est indisponible.");
        }
    }

    private interface SqlOperation<T> {
        T run() throws SQLException;
    }

    private static final class Login {
        private final User user;
        private final Instant expiresAt;

        private Login(User user, Instant expiresAt) {
            this.user = user;
            this.expiresAt = expiresAt;
        }
    }
}
