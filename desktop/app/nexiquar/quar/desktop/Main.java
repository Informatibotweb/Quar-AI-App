package app.nexiquar.quar.desktop;

import app.nexiquar.drive.core.*;
import app.nexiquar.quar.core.AiClient;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;

/** Quar AI nativa desktop: chat NexiAgent/Altre AI, login Nexiquar, file cloud. Niente WebView. */
public final class Main extends JFrame {
    private final AiClient ai = new AiClient();
    private final DriveClient drive = new DriveClient();
    private final JTextArea chat = new JTextArea();
    private final JTextField input = new JTextField();
    private final JLabel status = new JLabel("NexiAgent • gratis");
    private final DefaultListModel<AiClient.SpaceInfo> model = new DefaultListModel<>();
    private String allegatoNome, allegatoTesto;

    static final class Aurora extends JPanel {
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setPaint(new GradientPaint(0, 0, new Color(24, 10, 54), getWidth(), getHeight(), new Color(8, 40, 70)));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            blob(g2, getWidth() * .15f, getHeight() * .2f, 340, new Color(0, 200, 255, 70));
            blob(g2, getWidth() * .85f, getHeight() * .75f, 380, new Color(255, 0, 170, 60));
            blob(g2, getWidth() * .6f, getHeight() * .1f, 260, new Color(130, 80, 255, 70));
        }
        void blob(Graphics2D g2, float x, float y, int r, Color c) {
            RadialGradientPaint p = new RadialGradientPaint(x, y, r, new float[]{0, 1}, new Color[]{c, new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)});
            g2.setPaint(p); g2.fillOval((int) x - r, (int) y - r, r * 2, r * 2);
        }
    }
    static JPanel glass(LayoutManager lm) {
        JPanel p = new JPanel(lm) {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                RoundRectangle2D r = new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, 24, 24);
                g2.setColor(new Color(255, 255, 255, 38)); g2.fill(r);
                g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 90), 0, 60, new Color(255, 255, 255, 0)));
                g2.fill(new RoundRectangle2D.Float(1, 1, getWidth() - 2, Math.min(70, getHeight() - 2), 24, 24));
                g2.setStroke(new BasicStroke(1.4f)); g2.setColor(new Color(255, 255, 255, 150)); g2.draw(r);
            }
        };
        p.setOpaque(false); return p;
    }
    static JButton btn(String t) {
        JButton b = new JButton(t);
        b.setForeground(Color.WHITE); b.setFocusPainted(false); b.setBorderPainted(false);
        b.setBackground(new Color(120, 70, 255)); b.setFont(b.getFont().deriveFont(Font.BOLD, 13f));
        b.setBorder(BorderFactory.createEmptyBorder(9, 16, 9, 16)); return b;
    }

    public Main() {
        super("Quar AI — Nexiquar");
        setDefaultCloseOperation(EXIT_ON_CLOSE); setSize(1080, 720); setLocationRelativeTo(null);
        try { setIconImage(new ImageIcon(Objects.requireNonNull(getClass().getResourceAsStream("/icon.png")).readAllBytes()).getImage()); } catch (Exception ignored) {}
        Aurora root = new Aurora(); root.setLayout(new BorderLayout(14, 14));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16)); setContentPane(root);

        // Sidebar Altre AI
        JPanel side = glass(new BorderLayout(8, 8)); side.setPreferredSize(new Dimension(280, 0));
        side.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        JLabel st = new JLabel("✦ Altre AI"); st.setForeground(Color.WHITE); st.setFont(st.getFont().deriveFont(Font.BOLD, 18f));
        JTextField cerca = new JTextField(); cerca.setToolTipText("Cerca Spaces Hugging Face");
        JList<AiClient.SpaceInfo> list = new JList<>(model);
        list.setOpaque(false); list.setForeground(Color.WHITE); list.setBackground(new Color(20, 14, 50, 120));
        list.setSelectionBackground(new Color(120, 70, 255, 180));
        list.setCellRenderer((l, v, i, sel, foc) -> { JLabel c = new JLabel(String.valueOf(v));
            c.setOpaque(sel); c.setBackground(new Color(120, 70, 255, 180)); c.setForeground(Color.WHITE);
            c.setBorder(BorderFactory.createEmptyBorder(7, 9, 7, 9)); return c; });
        JButton cercaBtn = btn("Cerca"), loginBtn = btn("Accedi Nexiquar"), cloudBtn = btn("☁ File Nexiquar Cloud");
        JPanel sideTop = new JPanel(new BorderLayout(6, 6)); sideTop.setOpaque(false);
        sideTop.add(st, BorderLayout.NORTH);
        JPanel cercaRow = new JPanel(new BorderLayout(6, 0)); cercaRow.setOpaque(false);
        cercaRow.add(cerca, BorderLayout.CENTER); cercaRow.add(cercaBtn, BorderLayout.EAST);
        sideTop.add(cercaRow, BorderLayout.SOUTH);
        side.add(sideTop, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(list); sp.setOpaque(false); sp.getViewport().setOpaque(false); sp.setBorder(null);
        side.add(sp, BorderLayout.CENTER);
        JPanel sideBot = new JPanel(new GridLayout(2, 1, 0, 8)); sideBot.setOpaque(false);
        sideBot.add(loginBtn); sideBot.add(cloudBtn); side.add(sideBot, BorderLayout.SOUTH);
        root.add(side, BorderLayout.WEST);

        // Chat
        JPanel main = glass(new BorderLayout(10, 10)); main.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        JLabel title = new JLabel("Quar AI"); title.setForeground(Color.WHITE); title.setFont(title.getFont().deriveFont(Font.BOLD, 26f));
        status.setForeground(new Color(200, 220, 255));
        JPanel head = new JPanel(new BorderLayout()); head.setOpaque(false);
        head.add(title, BorderLayout.WEST); head.add(status, BorderLayout.EAST);
        main.add(head, BorderLayout.NORTH);
        chat.setEditable(false); chat.setLineWrap(true); chat.setWrapStyleWord(true);
        chat.setOpaque(false); chat.setForeground(Color.WHITE); chat.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        chat.setText("Ciao! Sono Quar AI con NexiAgent, l'AI ufficiale Nexiquar. Scrivimi pure, oppure scegli un'altra AI a sinistra e allega un file dal tuo Nexiquar Cloud.\n\n");
        JScrollPane cs = new JScrollPane(chat); cs.setOpaque(false); cs.getViewport().setOpaque(false); cs.setBorder(null);
        main.add(cs, BorderLayout.CENTER);
        JButton send = btn("Invia ➤");
        JPanel bottom = new JPanel(new BorderLayout(8, 0)); bottom.setOpaque(false);
        input.setFont(input.getFont().deriveFont(15f));
        bottom.add(input, BorderLayout.CENTER); bottom.add(send, BorderLayout.EAST);
        main.add(bottom, BorderLayout.SOUTH);
        root.add(main, BorderLayout.CENTER);

        Runnable invia = this::invia;
        send.addActionListener(e -> invia.run());
        input.addActionListener(e -> invia.run());
        cercaBtn.addActionListener(e -> caricaCatalogo(cerca.getText()));
        list.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                AiClient.SpaceInfo s = list.getSelectedValue(); if (s == null) return;
                status.setText("Collego " + s.title + "…");
                new Thread(() -> { ai.useSpace(s.id, s.title);
                    SwingUtilities.invokeLater(() -> { status.setText(s.title); append("Sistema", "Ora parli con " + s.title + " (Space gratuito; se non risponde, non è compatibile chat)."); });
                }).start();
            }
        });
        loginBtn.addActionListener(e -> login(loginBtn));
        cloudBtn.addActionListener(e -> cloudPicker());
        caricaCatalogo("");
    }

    void append(String chi, String testo) { chat.append(chi + ": " + testo + "\n\n"); chat.setCaretPosition(chat.getDocument().getLength()); }

    void invia() {
        String msg = input.getText().trim(); if (msg.isEmpty()) return;
        input.setText(""); append("Tu", msg + (allegatoNome != null ? "  [📎 " + allegatoNome + "]" : ""));
        String full = allegatoTesto != null ? msg + "\n\nContenuto del file allegato (" + allegatoNome + "):\n" + allegatoTesto : msg;
        allegatoNome = null; allegatoTesto = null;
        status.setText(ai.spaceName + " sta scrivendo…");
        new Thread(() -> {
            try { String r = ai.chat(full); SwingUtilities.invokeLater(() -> { append(ai.spaceName, r); status.setText(ai.spaceName + " • gratis"); }); }
            catch (Exception ex) { SwingUtilities.invokeLater(() -> { append("Sistema", "⚠️ " + ex.getMessage()); status.setText(ai.spaceName); }); }
        }).start();
    }

    void caricaCatalogo(String q) {
        new Thread(() -> {
            try { List<AiClient.SpaceInfo> l = AiClient.catalogo(q);
                SwingUtilities.invokeLater(() -> { model.clear(); l.forEach(model::addElement); });
            } catch (Exception ex) { SwingUtilities.invokeLater(() -> append("Sistema", "Catalogo Altre AI non caricato: " + ex.getMessage())); }
        }).start();
    }

    void login(JButton loginBtn) {
        JTextField user = new JTextField(); JPasswordField pass = new JPasswordField();
        Object[] form = {"Utente Nexiquar:", user, "Password account:", pass};
        if (JOptionPane.showConfirmDialog(this, form, "Accedi Nexiquar", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        status.setText("Accesso…");
        new Thread(() -> {
            try { drive.login(user.getText(), new String(pass.getPassword()));
                SwingUtilities.invokeLater(() -> { loginBtn.setText("👤 " + drive.nome); status.setText("Ciao " + drive.nome); append("Sistema", "Accesso Nexiquar riuscito. Ora puoi allegare file dal Cloud."); });
            } catch (Exception ex) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, "Accesso fallito: " + ex.getMessage())); }
        }).start();
    }

    void cloudPicker() {
        if (!drive.loggedIn()) { JOptionPane.showMessageDialog(this, "Prima accedi con il tuo account Nexiquar."); return; }
        status.setText("Carico i tuoi file cloud…");
        new Thread(() -> {
            try {
                drive.loadIndex();
                List<Map<String, Object>> files = new ArrayList<>();
                for (Map<String, Object> it : drive.miei())
                    if ("file".equals(it.get("tipo")) && !Json.bool(it.get("cestinato"))) files.add(it);
                SwingUtilities.invokeLater(() -> {
                    if (files.isEmpty()) { JOptionPane.showMessageDialog(this, "Nessun file nel tuo Nexiquar Cloud."); return; }
                    String[] names = files.stream().map(f -> Json.str(f.get("nome"), "?")).toArray(String[]::new);
                    Object sel = JOptionPane.showInputDialog(this, "Scegli il file da inviare all'AI:", "☁ File Nexiquar Cloud",
                        JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
                    if (sel == null) return;
                    Map<String, Object> item = files.get(Arrays.asList(names).indexOf(sel));
                    status.setText("Scarico e decifro " + sel + "…");
                    new Thread(() -> {
                        try { byte[] data = drive.download(item, null);
                            allegatoNome = String.valueOf(sel); allegatoTesto = AiClient.estraiTesto(allegatoNome, data);
                            SwingUtilities.invokeLater(() -> { status.setText("📎 " + allegatoNome + " allegato"); append("Sistema", "File cloud allegato: " + allegatoNome + ". Scrivi la domanda e invia."); });
                        } catch (Exception ex) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, "Download fallito: " + ex.getMessage())); }
                    }).start();
                });
            } catch (Exception ex) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, "Cloud non raggiungibile: " + ex.getMessage())); }
        }).start();
    }

    public static void main(String[] args) { SwingUtilities.invokeLater(() -> new Main().setVisible(true)); }
}
