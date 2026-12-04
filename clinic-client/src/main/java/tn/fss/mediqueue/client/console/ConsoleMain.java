package tn.fss.mediqueue.client.console;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.client.service.RmiClient;
import tn.fss.mediqueue.common.exception.AuthException;
import tn.fss.mediqueue.common.exception.EmptyQueueException;
import tn.fss.mediqueue.common.model.Patient;
import tn.fss.mediqueue.common.model.Priority;
import tn.fss.mediqueue.common.model.Ticket;
import tn.fss.mediqueue.common.remote.ClinicService;

/** Déroule un passage fictif de l'accueil à la fin de consultation. */
public final class ConsoleMain {
    private static final Logger LOG = LoggerFactory.getLogger(ConsoleMain.class);
    private static final String PASSWORD = "MediQueue-demo8";

    private ConsoleMain() {
    }

    public static void main(String[] args) throws Exception {
        try {
            demonstrate(RmiClient.connect());
        } catch (Exception exception) {
            LOG.error("La démonstration RMI a échoué.", exception);
            throw exception;
        }
    }

    private static void demonstrate(ClinicService clinic) throws Exception {
        String reception = login(clinic, "accueil");
        String nurse = login(clinic, "triage");
        String doctor = login(clinic, "medecin");
        System.out.println("Services : " + clinic.listServices(nurse).size());
        System.out.println("Médecins du service 1 : " + clinic.listDoctors(nurse, 1L).size());

        try {
            clinic.callNext(nurse);
            throw new IllegalStateException("L'appel aurait dû être refusé à l'infirmier.");
        } catch (AuthException expected) {
            System.out.println("Contrôle des rôles : " + expected.getMessage());
        }

        if (clinic.getActiveConsultation(doctor) != null || !clinic.getQueue(doctor, 1L).isEmpty()) {
            throw new IllegalStateException("Choisissez une base de démonstration avec une file du service 1 vide.");
        }

        Patient first = clinic.registerPatient(reception, "Nour", "Démo", LocalDate.of(2000, 3, 12));
        Patient second = clinic.registerPatient(reception, "Yassine", "Démo", LocalDate.of(1998, 6, 17));
        Ticket routine = clinic.triage(nurse, first.getId(), 1L, Priority.LEVEL_4, "Contrôle fictif");
        Ticket urgent = clinic.triage(nurse, second.getId(), 1L, Priority.LEVEL_2, "Triage fictif");

        List<Ticket> queue = clinic.getQueue(doctor, 1L);
        if (queue.size() != 2 || queue.get(0).getId() != urgent.getId() || queue.get(1).getId() != routine.getId()) {
            throw new IllegalStateException("Ordre de priorité inattendu.");
        }
        for (Ticket ticket : queue) {
            System.out.printf("File : ticket %d, priorité %d, attente estimée %d min%n",
                    ticket.getId(), ticket.getPriority().getLevel(), ticket.getEstimatedWaitMinutes());
        }
        consult(clinic, doctor, urgent.getId());
        consult(clinic, doctor, routine.getId());
        try {
            clinic.callNext(doctor);
            throw new IllegalStateException("La file aurait dû être vide.");
        } catch (EmptyQueueException expected) {
            System.out.println("Fin de la démonstration : " + expected.getMessage());
        }
    }

    private static void consult(ClinicService clinic, String doctor, long expectedId) throws Exception {
        Ticket called = clinic.callNext(doctor);
        if (called.getId() != expectedId) {
            throw new IllegalStateException("Ticket inattendu : " + called.getId());
        }
        System.out.println("Appel du ticket " + called.getId());
        clinic.finishConsultation(doctor, called.getId(), "Consultation fictive terminée", "");
    }

    private static String login(ClinicService clinic, String account) throws Exception {
        return clinic.login(account + "@mediqueue.test", PASSWORD).getToken();
    }
}
