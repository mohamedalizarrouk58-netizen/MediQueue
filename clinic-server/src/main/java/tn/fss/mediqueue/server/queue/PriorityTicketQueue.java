package tn.fss.mediqueue.server.queue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import tn.fss.mediqueue.common.model.Ticket;

/** File d'un service. L'appelant protège ses opérations par le verrou du service RMI. */
public final class PriorityTicketQueue {
    private static final Comparator<Ticket> ORDER = Comparator
            .comparingInt((Ticket ticket) -> ticket.getPriority().getLevel())
            .thenComparing(Ticket::getArrivalTime)
            .thenComparingLong(Ticket::getId);

    private final PriorityQueue<Ticket> tickets = new PriorityQueue<>(ORDER);

    public void add(Ticket ticket) {
        tickets.add(ticket);
    }

    public Ticket peek() {
        return tickets.peek();
    }

    public void replacePriority(Ticket promoted) {
        tickets.removeIf(ticket -> ticket.getId() == promoted.getId());
        tickets.add(promoted);
    }

    public void removeHead() {
        tickets.remove();
    }

    public boolean containsPatient(long patientId) {
        return tickets.stream().anyMatch(ticket -> ticket.getPatientId() == patientId);
    }

    public List<Ticket> snapshot() {
        List<Ticket> ordered = new ArrayList<>(tickets);
        ordered.sort(ORDER);
        return ordered;
    }
}
