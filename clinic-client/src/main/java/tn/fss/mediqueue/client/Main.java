package tn.fss.mediqueue.client;

import javax.swing.SwingUtilities;
import com.formdev.flatlaf.FlatLightLaf;
import tn.fss.mediqueue.client.ui.ClinicWindow;

public final class Main {
    private Main() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FlatLightLaf.setup();
            tn.fss.mediqueue.common.ui.ClinicStyle.configure();
            new ClinicWindow().setVisible(true);
        });
    }
}
