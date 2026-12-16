package gui.views;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.KeyEvent;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

import gui.components.Button;
import gui.components.Column;
import gui.components.Flow;
import gui.components.InputField;
import gui.components.TextBlock;
import gui.theme.Theme;

/** Small dialog to choose the server address (host and port). */
public final class ServerDialog {

    public interface Listener { void connect(String host, int port); }

    private ServerDialog() { }

    public static void open(Window owner, String host, int port, Listener listener) {
        JDialog d = new JDialog(owner, "Server", JDialog.ModalityType.APPLICATION_MODAL);
        d.setIconImages(owner != null ? owner.getIconImages() : null);

        InputField hostField = new InputField(host, 18);
        InputField portField = new InputField(String.valueOf(port), 6);
        TextBlock error = new TextBlock("", Theme.sans(13f), Theme.ERROR);

        Column col = new Column();
        col.setBorder(BorderFactory.createEmptyBorder(28, 30, 26, 30));
        col.add(new TextBlock("Server address", Theme.serif(26f), Theme.INK), 0);
        col.add(new TextBlock("The dictionary server this app sends its requests to. Use localhost when the "
                + "server runs on this computer, or the IP address of the computer that runs it.",
                Theme.sans(14f), Theme.MUTED).lineHeight(1.5f), 8);
        col.add(label("HOST"), 22);
        col.add(hostField, 6);
        col.add(label("PORT"), 16);
        col.add(portField, 6, false);
        col.add(error, 12);

        Button cancel = new Button("Cancel", Button.Variant.SECONDARY);
        Button connect = new Button("Connect", Button.Variant.PRIMARY);
        Flow buttons = new Flow(10, 0);
        buttons.add(cancel);
        buttons.add(connect);
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.add(buttons, BorderLayout.EAST);
        bar.setPreferredSize(new Dimension(300, 42));
        col.add(bar, 8);

        Runnable submit = () -> {
            String h = hostField.getText().trim();
            int p;
            try {
                p = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException e) {
                p = -1;
            }
            hostField.setInvalid(h.isEmpty() || h.contains(" "));
            portField.setInvalid(p < 1 || p > 65535);
            if (h.isEmpty() || h.contains(" ")) {
                error.setText("Enter a host name or an IP address, for example localhost or 192.168.1.20.");
            } else if (p < 1 || p > 65535) {
                error.setText("The port must be a number between 1 and 65535 (the server uses 5000 by default).");
            } else {
                d.dispose();
                listener.connect(h, p);
                return;
            }
            col.refresh();
            d.pack();
        };
        connect.addActionListener(e -> submit.run());
        cancel.addActionListener(e -> d.dispose());
        hostField.addActionListener(e -> submit.run());
        portField.addActionListener(e -> submit.run());

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BG);
        root.add(col, BorderLayout.CENTER);
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        root.getActionMap().put("close", new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent e) { d.dispose(); }
        });

        d.setContentPane(root);
        col.setSize(440, 10);
        root.setPreferredSize(new Dimension(440, col.heightForWidth(440)));
        d.pack();
        d.setResizable(false);
        d.setLocationRelativeTo(owner);
        hostField.requestFocusInWindow();
        d.setVisible(true);
    }

    private static JComponent label(String text) {
        return new TextBlock(text, Theme.label(10.5f), Theme.MUTED);
    }
}
