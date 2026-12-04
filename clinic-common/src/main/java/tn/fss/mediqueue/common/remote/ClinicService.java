package tn.fss.mediqueue.common.remote;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import tn.fss.mediqueue.common.exception.AuthException;
import tn.fss.mediqueue.common.exception.ConflictException;
import tn.fss.mediqueue.common.exception.EmptyQueueException;
import tn.fss.mediqueue.common.exception.ValidationException;
import tn.fss.mediqueue.common.model.Appointment;
import tn.fss.mediqueue.common.model.ClinicDepartment;
import tn.fss.mediqueue.common.model.ClinicStatistics;
import tn.fss.mediqueue.common.model.Patient;
import tn.fss.mediqueue.common.model.Priority;
import tn.fss.mediqueue.common.model.Session;
import tn.fss.mediqueue.common.model.Ticket;
import tn.fss.mediqueue.common.model.User;

/**
 * Contrat partagé par le serveur et ses clients RMI.
 * Le serveur vérifie le jeton et les droits à chaque opération authentifiée.
 * Après une erreur réseau, une mutation peut avoir abouti côté serveur.
 */
public interface ClinicService extends Remote {
    String BINDING_NAME = "ClinicService";
    int REGISTRY_PORT = 1099;

    Session login(String email, String password) throws RemoteException, AuthException;

    List<ClinicDepartment> listServices(String token) throws RemoteException, AuthException;

    List<User> listDoctors(String token, long serviceId)
            throws RemoteException, AuthException, ValidationException;

    /** Accueil. Enregistre l’identité d’un patient. */
    Patient registerPatient(String token, String firstName, String lastName, LocalDate birthDate)
            throws RemoteException, AuthException, ValidationException;

    /** Permet de retrouver un patient pour le triage ou la prise de rendez-vous. */
    List<Patient> listPatients(String token) throws RemoteException, AuthException;

    /** Triage. Crée un ticket dans la file du service sélectionné. */
    Ticket triage(String token, long patientId, long serviceId, Priority priority, String reason)
            throws RemoteException, AuthException, ValidationException, ConflictException;

    /** Renvoie les tickets en attente, dans leur ordre de passage. */
    List<Ticket> getQueue(String token, long serviceId)
            throws RemoteException, AuthException, ValidationException;

    /** Renvoie le ticket attribué au médecin ou null s'il n'a pas de consultation en cours. */
    Ticket getActiveConsultation(String token) throws RemoteException, AuthException;

    /** Retire et attribue atomiquement le prochain ticket du service du médecin connecté. */
    Ticket callNext(String token) throws RemoteException, AuthException, EmptyQueueException, ConflictException;

    /** Clôture la consultation attribuée au médecin connecté. */
    Ticket finishConsultation(String token, long ticketId, String notes, String prescription)
            throws RemoteException, AuthException, ValidationException, ConflictException;

    /** Soumet une analyse en cours de consultation et renvoie son identifiant de suivi. */
    String requestLabTest(String token, long ticketId, String testName)
            throws RemoteException, AuthException, ValidationException, ConflictException;

    /** Réserve le créneau [startAt, endAt[ en vérifiant les rendez-vous du médecin. */
    Appointment scheduleAppointment(String token, long patientId, long doctorId, Instant startAt, Instant endAt)
            throws RemoteException, AuthException, ValidationException, ConflictException;

    /** Administration. Calcule les indicateurs sur la période [fromInclusive, toExclusive[. */
    ClinicStatistics getStatistics(String token, Instant fromInclusive, Instant toExclusive)
            throws RemoteException, AuthException, ValidationException;
}
