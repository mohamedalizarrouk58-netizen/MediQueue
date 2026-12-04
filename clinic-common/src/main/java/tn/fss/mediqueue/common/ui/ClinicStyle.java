package tn.fss.mediqueue.common.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Repères communs au poste de travail et au panneau public. */
public final class ClinicStyle {
    public static final Color INK = new Color(18, 51, 51);
    public static final Color ACCENT = new Color(15, 108, 100);
    public static final Color MINT = new Color(192, 238, 212);
    public static final Color PAPER = new Color(245, 247, 241);

    private ClinicStyle() { }

    public static void configure() {
        UIManager.put("defaultFont", new Font("Segoe UI", Font.PLAIN, 15));
        UIManager.put("Panel.background", PAPER);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Component.arc", 10);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("Button.margin", new Insets(9, 14, 9, 14));
        UIManager.put("TextField.margin", new Insets(8, 10, 8, 10));
        UIManager.put("PasswordField.margin", new Insets(8, 10, 8, 10));
        UIManager.put("ProgressBar.foreground", ACCENT);
    }

    public static JLabel label(String text, int size, Color color, boolean bold) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }

    public static JPanel masthead(String section) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        JLabel mark = label("MediQueue", 24, INK, true);
        mark.setIcon(new Icon() {
            public int getIconWidth() { return 32; }
            public int getIconHeight() { return 32; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D pen = (Graphics2D) g.create();
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                pen.setColor(ACCENT);
                pen.fillRoundRect(x, y, 32, 32, 10, 10);
                pen.setColor(Color.WHITE);
                pen.fillRoundRect(x + 7, y + 13, 18, 6, 2, 2);
                pen.fillRoundRect(x + 13, y + 7, 6, 18, 2, 2);
                pen.dispose();
            }
        });
        mark.setIconTextGap(10);
        bar.add(mark, BorderLayout.WEST);
        bar.add(label(section, 16, INK, false), BorderLayout.EAST);
        return bar;
    }

    /** Cartouche inspiré des lignes de circulation, dessiné à la taille de la fenêtre. */
    public static JPanel signalPanel() {
        JPanel panel = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D pen = (Graphics2D) g.create();
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                pen.setColor(new Color(40, 89, 81));
                pen.setStroke(new BasicStroke(3));
                for (int i = 0; i < 10; i++) {
                    int r = 24 + 24 * i;
                    pen.draw(new RoundRectangle2D.Float(getWidth() - r / 2f, getHeight() - r,
                            r + 100, 2 * r, r, r));
                }
                pen.dispose();
            }
        };
        panel.setBackground(INK);
        panel.setBorder(new EmptyBorder(26, 30, 26, 30));
        return panel;
    }
}
