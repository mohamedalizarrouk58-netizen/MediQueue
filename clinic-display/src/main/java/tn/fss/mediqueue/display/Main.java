package tn.fss.mediqueue.display;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.TreeMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.Message;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import com.formdev.flatlaf.FlatLightLaf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tn.fss.mediqueue.common.jms.*;
import tn.fss.mediqueue.common.jndi.ResourceLocator;
import tn.fss.mediqueue.common.ui.ClinicStyle;

/** Écran public. Seuls les numéros de ticket et de service apparaissent. */
public final class Main {
    private static final Logger LOG = LoggerFactory.getLogger(Main.class);
    private final JFrame window = new JFrame("MediQueue · Salle d’attente");
    private final JLabel called = ClinicStyle.label("En attente", 52, Color.WHITE, true);
    private final JLabel destination = ClinicStyle.label("", 26, ClinicStyle.MINT, false);
    private final JPanel queues = new JPanel();
    private final JLabel status = new JLabel("Connexion au service d’affichage…");
    private final Map<Long, String> waitingByService = new TreeMap<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ClinicSubscriber subscription;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FlatLightLaf.setup();
            ClinicStyle.configure();
            new Main().open();
        });
    }

    private void layout() {
        JPanel panel = new JPanel(new BorderLayout(12, 22));
        panel.setBorder(new EmptyBorder(30, 38, 22, 38));
        JPanel header = new JPanel(new BorderLayout(0, 22));
        header.add(ClinicStyle.masthead("Salle d’attente"), BorderLayout.NORTH);
        JPanel signal = ClinicStyle.signalPanel();
        signal.add(ClinicStyle.label("Dernier appel", 18, ClinicStyle.MINT, false), BorderLayout.NORTH);
        signal.add(called);
        signal.add(destination, BorderLayout.SOUTH);
        header.add(signal);
        panel.add(header, BorderLayout.NORTH);
        queues.setLayout(new BoxLayout(queues, BoxLayout.Y_AXIS));
        queues.add(new JLabel("En attente de la première mise à jour…"));
        JScrollPane scroll = new JScrollPane(queues);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JPanel board = new JPanel(new BorderLayout(0, 12));
        board.add(ClinicStyle.label("Tickets en attente", 22, ClinicStyle.INK, true), BorderLayout.NORTH);
        board.add(scroll);
        panel.add(board);
        panel.add(status, BorderLayout.SOUTH);
        window.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        window.setContentPane(panel);
        window.setSize(980, 680);
        window.setMinimumSize(new java.awt.Dimension(580, 500));
        window.setLocationRelativeTo(null);
    }

    private void open() {
        layout();
        window.addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent event) {
                worker.execute(() -> {
                    try {
                        if (subscription != null) subscription.close();
                    } catch (JMSException failure) {
                        LOG.warn("Fermeture de l’abonnement incomplète.", failure);
                    }
                });
                worker.shutdown();
            }
        });
        window.setVisible(true);
        worker.execute(() -> {
            try (ResourceLocator resources = new ResourceLocator()) {
                subscription = new ClinicSubscriber(resources, ClinicTopic.QUEUE_DISPLAY, null, this::receive);
                SwingUtilities.invokeLater(() -> status.setText("En direct   ·   Simulation pédagogique"));
            } catch (Exception failure) {
                LOG.error("Connexion à l’affichage impossible.", failure);
                SwingUtilities.invokeLater(() -> status.setText("Connexion impossible. Vérifiez le serveur puis relancez l’écran."));
            }
        });
    }

    private void receive(Message raw) {
        if (!(raw instanceof MapMessage)) {
            LOG.warn("Type de message inattendu sur le topic d’affichage.");
            return;
        }
        try {
            MapMessage update = (MapMessage) raw;
            long service = update.getLongProperty(ClinicMessages.SERVICE_ID);
            String waiting = update.getString(ClinicMessages.WAITING_TICKETS);
            String ticket = update.itemExists(ClinicMessages.CALLED_TICKET_ID)
                    ? Long.toString(update.getLong(ClinicMessages.CALLED_TICKET_ID)) : null;
            // Copie des valeurs JMS avant de rendre la main au fournisseur.
            SwingUtilities.invokeLater(() -> render(service, waiting, ticket));
        } catch (JMSException failure) {
            LOG.warn("Mise à jour de file illisible.", failure);
        }
    }

    private void render(long service, String waiting, String ticket) {
        if (ticket != null) {
            called.setText("Ticket " + ticket);
            destination.setText("Service " + service);
        }
        String value = waiting == null || waiting.isEmpty() ? "File vide" : waiting.replace(",", "    ·    ");
        if (value.equals(waitingByService.put(service, value))) return;
        queues.removeAll();
        waitingByService.forEach((id, tickets) -> {
            JPanel row = new JPanel(new BorderLayout(24, 0));
            row.setBackground(Color.WHITE);
            row.setBorder(new EmptyBorder(14, 20, 14, 20));
            JLabel serviceName = ClinicStyle.label("Service " + id, 20, ClinicStyle.INK, true);
            serviceName.setVerticalAlignment(SwingConstants.TOP);
            row.add(serviceName, BorderLayout.WEST);
            JTextArea numbers = new JTextArea(tickets);
            numbers.setFont(numbers.getFont().deriveFont(21f));
            numbers.setLineWrap(true);
            numbers.setWrapStyleWord(true);
            numbers.setEditable(false);
            numbers.setOpaque(false);
            numbers.setBorder(BorderFactory.createEmptyBorder());
            row.add(numbers);
            queues.add(row);
            queues.add(Box.createVerticalStrut(6));
        });
        queues.revalidate();
        queues.repaint();
    }
}
