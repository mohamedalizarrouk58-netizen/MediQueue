package tn.fss.mediqueue.client.ui;

import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.jms.JMSException;
import javax.jms.TextMessage;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tn.fss.mediqueue.client.service.RmiClient;
import tn.fss.mediqueue.common.jms.*;
import tn.fss.mediqueue.common.jndi.ResourceLocator;
import tn.fss.mediqueue.common.model.*;
import tn.fss.mediqueue.common.remote.ClinicService;
import tn.fss.mediqueue.common.ui.ClinicStyle;

/** Poste du personnel. Le serveur décide des droits et de toutes les transitions métier. */
public final class ClinicWindow extends JFrame {
    private static final Logger LOG = LoggerFactory.getLogger(ClinicWindow.class);
    private final JPanel center = new JPanel(new BorderLayout(16, 16));
    private final JPanel actions = new JPanel();
    private final JTextArea details = new JTextArea();
    private final JScrollPane workView = new JScrollPane(details);
    private final JTextArea alerts = new JTextArea(4, 45);
    private final JLabel status = new JLabel("Simulation pédagogique · Données fictives");
    // Un seul travail réseau à la fois préserve l'ordre des actions et libère le thread Swing.
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<ClinicSubscriber> subscriptions = new ArrayList<>();
    private ClinicService service;
    private Session session;
    private List<ClinicDepartment> departments;
    private final List<User> doctors = new ArrayList<>();

    public ClinicWindow() {
        super("MediQueue · Poste clinique");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1000, 690);
        setMinimumSize(new Dimension(740, 600));
        setLocationRelativeTo(null);
        JPanel shell = new JPanel(new BorderLayout(16, 18));
        shell.setBorder(new EmptyBorder(24, 28, 20, 28));
        shell.add(ClinicStyle.masthead("Poste clinique"), BorderLayout.NORTH);
        shell.add(center);
        shell.add(status, BorderLayout.SOUTH);
        setContentPane(shell);
        details.setEditable(false);
        details.setMargin(new Insets(20, 22, 20, 22));
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        alerts.setEditable(false);
        alerts.setLineWrap(true);
        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent event) {
                worker.execute(() -> closeSubscriptions());
                worker.shutdown();
            }
        });
        loginView();
    }

    private void loginView() {
        JPanel login = new JPanel();
        login.setLayout(new BoxLayout(login, BoxLayout.Y_AXIS));
        login.setOpaque(false);
        login.setBorder(new EmptyBorder(24, 22, 24, 22));
        JTextField email = new JTextField(18);
        JPasswordField password = new JPasswordField();
        JButton enter = new JButton("Se connecter");
        login.add(ClinicStyle.label("Connexion", 32, ClinicStyle.INK, true));
        login.add(Box.createVerticalStrut(24));
        JLabel emailLabel = new JLabel("Adresse e-mail");
        emailLabel.setLabelFor(email);
        login.add(emailLabel);
        login.add(Box.createVerticalStrut(6));
        login.add(email);
        login.add(Box.createVerticalStrut(16));
        JLabel passwordLabel = new JLabel("Mot de passe");
        passwordLabel.setLabelFor(password);
        login.add(passwordLabel);
        login.add(Box.createVerticalStrut(6));
        login.add(password);
        login.add(Box.createVerticalStrut(24));
        enter.setBackground(ClinicStyle.ACCENT);
        enter.setForeground(Color.WHITE);
        enter.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        login.add(enter);
        for (Component item : login.getComponents()) {
            if (item instanceof JComponent) ((JComponent) item).setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        enter.addActionListener(event -> {
            String account = email.getText();
            char[] secret = password.getPassword();
            password.setText("");
            run(() -> {
                try {
                    service = RmiClient.connect();
                    session = service.login(account, new String(secret));
                    departments = service.listServices(token());
                    doctors.clear();
                    for (ClinicDepartment department : departments) {
                        doctors.addAll(service.listDoctors(token(), department.getId()));
                    }
                    return session;
                } finally {
                    Arrays.fill(secret, '\0');
                }
            }, ignored -> dashboard());
        });
        getRootPane().setDefaultButton(enter);
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.add(login);
        JPanel welcome = ClinicStyle.signalPanel();
        welcome.add(ClinicStyle.label("Espace du personnel", 17, ClinicStyle.MINT, false), BorderLayout.NORTH);
        welcome.add(ClinicStyle.label("<html>Poste<br>clinique</html>", 50, Color.WHITE, true));
        JPanel split = new JPanel(new GridLayout(1, 2));
        split.add(welcome);
        split.add(card);
        center.add(split);
    }

    private void dashboard() {
        center.removeAll();
        User user = session.getUser();
        JPanel identity = ClinicStyle.signalPanel();
        identity.add(ClinicStyle.label(user.getName(), 27, Color.WHITE, true));
        identity.add(ClinicStyle.label(user.getRole().name(), 15, ClinicStyle.MINT, true), BorderLayout.EAST);
        center.add(identity, BorderLayout.NORTH);
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        center.add(actions, BorderLayout.WEST);
        center.add(workView);
        switch (user.getRole()) {
            case RECEPTION:
                button("Enregistrer un patient", this::register);
                button("Prendre rendez-vous", this::appointment);
                button("Patients", this::patients);
                patients();
                break;
            case INFIRMIER:
                button("Trier un patient", this::triage);
                button("Voir une file", this::chooseQueue);
                button("Patients", this::patients);
                patients();
                break;
            case MEDECIN:
                button("Appeler le suivant", () -> run(() -> service.callNext(token()), this::showTicket));
                button("Consultation en cours", this::active);
                button("Demander une analyse", this::lab);
                button("Terminer la consultation", this::finish);
                button("Actualiser la file", () -> queue(user.getServiceId()));
                JScrollPane notifications = new JScrollPane(alerts);
                notifications.setBorder(BorderFactory.createTitledBorder("Alertes et notifications"));
                center.add(notifications, BorderLayout.SOUTH);
                subscribe(user);
                queue(user.getServiceId());
                break;
            case ADMIN:
                button("Actualiser les statistiques", this::statistics);
                statistics();
                break;
        }
        button("Ouvrir un autre poste", () -> {
            // Chaque fenêtre conserve sa propre session RMI et ses abonnements JMS.
            ClinicWindow other = new ClinicWindow();
            other.setLocationRelativeTo(this);
            other.setVisible(true);
        });
        getRootPane().setDefaultButton(null);
        center.revalidate();
        center.repaint();
    }

    private void button(String title, Runnable action) {
        JButton button = new JButton(title);
        button.setMaximumSize(new Dimension(240, 42));
        button.setHorizontalAlignment(SwingConstants.LEADING);
        if (actions.getComponentCount() == 0) {
            button.setBackground(ClinicStyle.ACCENT);
            button.setForeground(Color.WHITE);
        }
        button.addActionListener(event -> action.run());
        actions.add(button);
        actions.add(Box.createVerticalStrut(6));
    }

    private void register() {
        JTextField first = new JTextField(), last = new JTextField(), birth = new JTextField();
        if (!form("Enregistrement", "Prénom", first, "Nom", last, "Naissance (AAAA-MM-JJ)", birth)) return;
        String f = first.getText(), l = last.getText(), b = birth.getText();
        run(() -> service.registerPatient(token(), f, l, LocalDate.parse(b)),
                patient -> showDetails("Patient enregistré\n\n" + patientLabel(patient)));
    }

    private void patients() {
        run(() -> service.listPatients(token()), list -> {
            Object[][] rows = new Object[list.size()][3];
            for (int i = 0; i < list.size(); i++) {
                Patient p = list.get(i);
                rows[i] = new Object[]{p.getId(), p.getFirstName(), p.getLastName()};
            }
            showTable("Patients enregistrés", new String[]{"N° patient", "Prénom", "Nom"}, rows);
        });
    }

    private void triage() {
        run(() -> service.listPatients(token()), list -> {
            if (list.isEmpty()) { status.setText("Enregistrez d’abord un patient."); return; }
            JComboBox<String> patient = patientBox(list);
            JComboBox<String> department = departmentBox();
            JComboBox<String> priority = new JComboBox<>(new String[]{"1 · Urgence vitale", "2", "3", "4", "5 · Non urgent"});
            priority.setSelectedIndex(2);
            JTextField reason = new JTextField();
            if (!form("Triage", "Patient", patient, "Service", department, "Priorité", priority, "Motif", reason)) return;
            long id = list.get(patient.getSelectedIndex()).getId();
            long group = departments.get(department.getSelectedIndex()).getId();
            Priority level = Priority.values()[priority.getSelectedIndex()];
            String note = reason.getText();
            run(() -> service.triage(token(), id, group, level, note), this::showTicket);
        });
    }

    private void chooseQueue() {
        JComboBox<String> box = departmentBox();
        if (form("File d’attente", "Service", box)) queue(departments.get(box.getSelectedIndex()).getId());
    }

    private void queue(long serviceId) {
        run(() -> service.getQueue(token(), serviceId), list -> {
            if (list.isEmpty()) {
                showDetails("Aucun patient en attente.");
                return;
            }
            Object[][] rows = new Object[list.size()][3];
            for (int i = 0; i < list.size(); i++) {
                Ticket t = list.get(i);
                rows[i] = new Object[]{t.getId(), t.getPriority().getLevel(), t.getEstimatedWaitMinutes() + " min"};
            }
            showTable("File du service", new String[]{"Ticket", "Priorité", "Attente estimée"}, rows);
        });
    }

    private void showTable(String title, String[] columns, Object[][] rows) {
        JTable table = new JTable(rows, columns) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        table.setRowHeight(36);
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(false);
        workView.setBorder(BorderFactory.createTitledBorder(title));
        workView.setViewportView(table);
    }

    private void showDetails(String text) {
        workView.setBorder(BorderFactory.createEmptyBorder());
        workView.setColumnHeaderView(null);
        workView.setViewportView(details);
        details.setText(text);
        details.setCaretPosition(0);
    }

    private void active() {
        run(() -> service.getActiveConsultation(token()), this::showTicket);
    }

    private void showTicket(Ticket ticket) {
        showDetails(ticket == null ? "Aucune consultation en cours." :
                "Ticket " + ticket.getId() + "\n\nPatient " + ticket.getPatientId()
                + "\nPriorité " + ticket.getPriority().getLevel() + "\nMotif : " + ticket.getReason());
    }

    private void finish() {
        run(() -> service.getActiveConsultation(token()), ticket -> {
            if (ticket == null) { showTicket(null); return; }
            JTextArea notes = new JTextArea(3, 25), prescription = new JTextArea(3, 25);
            if (!form("Consultation " + ticket.getId(), "Notes", new JScrollPane(notes),
                    "Prescription", new JScrollPane(prescription))) return;
            String n = notes.getText(), p = prescription.getText();
            run(() -> service.finishConsultation(token(), ticket.getId(), n, p),
                    result -> showDetails("Consultation terminée · Ticket " + result.getId()));
        });
    }

    private void lab() {
        run(() -> service.getActiveConsultation(token()), ticket -> {
            if (ticket == null) { showTicket(null); return; }
            JTextField test = new JTextField();
            if (!form("Laboratoire", "Analyse demandée", test)) return;
            String name = test.getText();
            run(() -> service.requestLabTest(token(), ticket.getId(), name),
                    id -> showDetails("Demande envoyée au laboratoire · " + id));
        });
    }

    private void appointment() {
        run(() -> service.listPatients(token()), list -> {
            if (list.isEmpty() || doctors.isEmpty()) { status.setText("Patient et médecin requis."); return; }
            JComboBox<String> patient = patientBox(list);
            JComboBox<String> doctor = new JComboBox<>(doctors.stream().map(User::getName).toArray(String[]::new));
            JTextField start = new JTextField(), end = new JTextField();
            if (!form("Rendez-vous", "Patient", patient, "Médecin", doctor,
                    "Début (AAAA-MM-JJTHH:mm)", start, "Fin (AAAA-MM-JJTHH:mm)", end)) return;
            long pid = list.get(patient.getSelectedIndex()).getId(), did = doctors.get(doctor.getSelectedIndex()).getId();
            String from = start.getText(), until = end.getText();
            run(() -> service.scheduleAppointment(token(), pid, did, localTime(from), localTime(until)),
                    result -> showDetails("Rendez-vous enregistré · N° " + result.getId()));
        });
    }

    private static Instant localTime(String value) {
        return LocalDateTime.parse(value.trim()).atZone(ZoneId.systemDefault()).toInstant();
    }

    private void statistics() {
        Instant today = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
        run(() -> service.getStatistics(token(), today, Instant.now()), stats -> {
            JPanel chart = new JPanel();
            chart.setLayout(new BoxLayout(chart, BoxLayout.Y_AXIS));
            chart.setBorder(new EmptyBorder(14, 16, 14, 16));
            Double wait = stats.getAverageWaitMinutes();
            chart.add(new JLabel(wait == null ? "Aucune consultation terminée aujourd’hui"
                    : String.format("Attente moyenne aujourd’hui · %.1f min", wait)));
            chart.add(Box.createVerticalStrut(20));
            int max = stats.getDoctorLoads().stream().mapToInt(DoctorLoad::getCompletedConsultations).max().orElse(1);
            for (DoctorLoad load : stats.getDoctorLoads()) {
                String name = doctors.stream().filter(u -> u.getId() == load.getDoctorId()).map(User::getName)
                        .findFirst().orElse("Médecin " + load.getDoctorId());
                chart.add(new JLabel(name));
                JProgressBar bar = new JProgressBar(0, Math.max(1, max));
                bar.setValue(load.getCompletedConsultations());
                bar.setString(load.getCompletedConsultations() + " consultation(s) terminée(s)");
                bar.setStringPainted(true);
                bar.setMaximumSize(new Dimension(750, 24));
                bar.setAlignmentX(Component.LEFT_ALIGNMENT);
                chart.add(bar);
                chart.add(Box.createVerticalStrut(10));
            }
            BorderLayout layout = (BorderLayout) center.getLayout();
            center.remove(layout.getLayoutComponent(BorderLayout.CENTER));
            center.add(new JScrollPane(chart), BorderLayout.CENTER);
            center.revalidate();
            center.repaint();
        });
    }

    private void subscribe(User doctor) {
        run(() -> {
            try (ResourceLocator resources = new ResourceLocator()) {
                String serviceFilter = ClinicMessages.SERVICE_ID + " = " + doctor.getServiceId();
                listen(resources, ClinicTopic.URGENT, serviceFilter);
                listen(resources, ClinicTopic.ESCALATION, serviceFilter);
                listen(resources, ClinicTopic.DOCTOR_NOTIFICATIONS, ClinicSubscriber.forDoctor(doctor.getId()));
            } catch (Exception failure) {
                closeSubscriptions();
                throw failure;
            }
            return true;
        }, ready -> alerts.append("Abonnement aux notifications actif.\n"));
    }

    private void listen(ResourceLocator resources, ClinicTopic topic, String selector) throws Exception {
        subscriptions.add(new ClinicSubscriber(resources, topic, selector, message -> {
            try {
                if (message instanceof TextMessage) {
                    String body = ((TextMessage) message).getText();
                    SwingUtilities.invokeLater(() -> alerts.append(body + "\n"));
                }
            } catch (JMSException exception) {
                LOG.error("Lecture de la notification impossible.", exception);
            }
        }));
    }

    private void closeSubscriptions() {
        for (ClinicSubscriber subscriber : subscriptions) {
            try { subscriber.close(); }
            catch (JMSException failure) { LOG.warn("Fermeture JMS incomplète.", failure); }
        }
        subscriptions.clear();
    }

    private String token() { return session.getToken(); }

    private static String patientLabel(Patient p) {
        return p.getId() + "   ·   " + p.getFirstName() + " " + p.getLastName();
    }

    private static JComboBox<String> patientBox(List<Patient> patients) {
        return new JComboBox<>(patients.stream().map(ClinicWindow::patientLabel).toArray(String[]::new));
    }

    private JComboBox<String> departmentBox() {
        return new JComboBox<>(departments.stream().map(ClinicDepartment::getName).toArray(String[]::new));
    }

    private boolean form(String title, Object... fields) {
        JPanel panel = new JPanel(new GridLayout(0, 1, 4, 4));
        for (int i = 0; i < fields.length; i += 2) {
            JLabel label = new JLabel((String) fields[i]);
            JComponent input = (JComponent) fields[i + 1];
            label.setLabelFor(input);
            panel.add(label);
            panel.add(input);
        }
        return JOptionPane.showConfirmDialog(this, panel, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private <T> void run(Callable<T> operation, Consumer<T> success) {
        getGlassPane().setVisible(true);
        worker.execute(() -> {
            try {
                T result = operation.call();
                SwingUtilities.invokeLater(() -> {
                    getGlassPane().setVisible(false);
                    if (isDisplayable()) success.accept(result);
                });
            } catch (Exception failure) {
                LOG.warn("Opération clinique interrompue.", failure);
                SwingUtilities.invokeLater(() -> {
                    getGlassPane().setVisible(false);
                    if (isDisplayable()) JOptionPane.showMessageDialog(this, failure.getMessage(),
                            "MediQueue", JOptionPane.WARNING_MESSAGE);
                });
            }
        });
    }
}
