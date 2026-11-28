package isleofsouls.launcher;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/** Small status window shown while the launcher checks files and starts the client. */
final class Splash {
    private static final Color BG = new Color(0x14, 0x1B, 0x2D);
    private static final Color ACCENT = new Color(0x20, 0xC2, 0xFE);

    private final JFrame frame;
    private final JLabel status;
    private final JProgressBar bar;

    private Splash(String appName) {
        frame = new JFrame(appName);
        frame.setUndecorated(true);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(BG);
        root.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ACCENT, 1), BorderFactory.createEmptyBorder(18, 22, 18, 22)));
        JLabel title = new JLabel(appName, SwingConstants.CENTER);
        title.setForeground(ACCENT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        status = new JLabel("Starting...", SwingConstants.CENTER);
        status.setForeground(Color.WHITE);
        bar = new JProgressBar();
        bar.setIndeterminate(true);
        bar.setForeground(ACCENT);
        bar.setBackground(BG.brighter());
        bar.setBorderPainted(false);
        bar.setPreferredSize(new Dimension(360, 8));
        root.add(title, BorderLayout.NORTH);
        root.add(status, BorderLayout.CENTER);
        root.add(bar, BorderLayout.SOUTH);
        frame.setContentPane(root);
        frame.pack();
        frame.setSize(Math.max(frame.getWidth(), 420), frame.getHeight());
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    static Splash show(String appName) {
        Splash[] s = new Splash[1];
        try {
            SwingUtilities.invokeAndWait(() -> s[0] = new Splash(appName));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return s[0];
    }

    void status(String text) {
        SwingUtilities.invokeLater(() -> {
            status.setText(text);
            bar.setIndeterminate(true);
        });
    }

    void progress(String text, long done, long total) {
        SwingUtilities.invokeLater(() -> {
            status.setText(text);
            bar.setIndeterminate(false);
            bar.setMaximum(1000);
            bar.setValue(total <= 0 ? 0 : (int) Math.min(1000, done * 1000 / total));
        });
    }

    void close() {
        SwingUtilities.invokeLater(frame::dispose);
    }

    /** Shows a blocking error dialog, then closes the splash. */
    void error(String appName, String message) {
        try {
            SwingUtilities.invokeAndWait(() -> {
                frame.setVisible(false);
                JOptionPane.showMessageDialog(null, message, appName, JOptionPane.ERROR_MESSAGE);
                frame.dispose();
            });
        } catch (Exception ignored) {
            // nothing else to do while failing
        }
    }
}
