package app.nexiquar.quar.desktop;

import app.nexiquar.drive.core.*;
import app.nexiquar.quar.core.AiClient;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/**
 * Quar AI desktop 1.1 — Liquid Glass vero (backdrop blur campionato
 * dall'aurora dietro ogni pannello), bordi stondati, design della pagina
 * Quar (index.html integrato nel jar, apribile offline).
 * Offline: interfaccia e cronologia visibili, l'AI risponde con internet.
 */
public final class Main extends JFrame {
    private final AiClient ai = new AiClient();
    private final DriveClient drive = new DriveClient();
    private final JLabel status = new JLabel("✦ NexiAgent • gratis");
    private final JLabel netPill = new JLabel("● Online");
    private final DefaultListModel<AiClient.SpaceInfo> model = new DefaultListModel<>();
    private final JPanel chatBox = new JPanel();
    private final JScrollPane chatScroll;
    private final JPanel hero;
    private final JTextField input = new JTextField();
    private String allegatoNome, allegatoTesto;
    private volatile boolean online = true;
    private boolean hasMessages = false;
    static BufferedImage backdrop;
    static Component rootRef;

    // ── Aurora + vetro vero ──────────────────────────────────────────
    static final class Aurora extends JPanel {
        Aurora() { setLayout(new BorderLayout(16, 16)); setBorder(new EmptyBorder(18, 18, 18, 18)); }
        protected void paintComponent(Graphics g) {
            int w = getWidth(), h = getHeight();
            if (backdrop == null || backdrop.getWidth() != w || backdrop.getHeight() != h) {
                backdrop = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_RGB);
                Graphics2D b = backdrop.createGraphics();
                b.setPaint(new GradientPaint(0, 0, new Color(27, 11, 61), w, h, new Color(10, 42, 74)));
                b.fillRect(0, 0, w, h);
                blob(b, w * .12f, h * .08f, 420, new Color(0, 200, 255, 110));
                blob(b, w * .9f, h * .92f, 460, new Color(255, 0, 170, 90));
                blob(b, w * .66f, h * .02f, 340, new Color(130, 80, 255, 115));
                blob(b, w * .35f, h * .95f, 300, new Color(0, 230, 190, 60));
                b.dispose();
            }
            g.drawImage(backdrop, 0, 0, null);
        }
        static void blob(Graphics2D g2, float x, float y, int r, Color c) {
            RadialGradientPaint p = new RadialGradientPaint(x, y, r, new float[]{0, 1},
                new Color[]{c, new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)});
            g2.setPaint(p); g2.fillOval((int) x - r, (int) y - r, r * 2, r * 2);
        }
    }

    /** Pannello Liquid Glass: sfoca davvero l'aurora dietro di sé. */
    static class Glass extends JPanel {
        int radius = 28; Color tint = new Color(255, 255, 255, 26);
        Glass(LayoutManager lm) { super(lm); setOpaque(false); }
        Glass(LayoutManager lm, int radius, Color tint) { this(lm); this.radius = radius; this.tint = tint; }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            int arc = Math.min(radius * 2, Math.min(w, h));
            RoundRectangle2D r = new RoundRectangle2D.Float(1, 1, w - 2, h - 2, arc, arc);
            // ombra morbida
            g2.setColor(new Color(0, 0, 25, 70));
            g2.fill(new RoundRectangle2D.Float(2, 6, w - 4, h - 4, arc, arc));
            // backdrop blur reale: campiona l'aurora, riduce e ri-ingrandisce
            if (backdrop != null && rootRef != null) {
                Point p = SwingUtilities.convertPoint(this, 0, 0, rootRef);
                int x = Math.max(0, Math.min(p.x, backdrop.getWidth() - 2));
                int y = Math.max(0, Math.min(p.y, backdrop.getHeight() - 2));
                int sw = Math.max(2, Math.min(w, backdrop.getWidth() - x));
                int sh = Math.max(2, Math.min(h, backdrop.getHeight() - y));
                BufferedImage sub = backdrop.getSubimage(x, y, sw, sh);
                BufferedImage small = new BufferedImage(Math.max(2, sw / 10), Math.max(2, sh / 10), BufferedImage.TYPE_INT_RGB);
                Graphics2D sg = small.createGraphics();
                sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                sg.drawImage(sub, 0, 0, small.getWidth(), small.getHeight(), null); sg.dispose();
                Shape clip = g2.getClip(); g2.clip(r);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(small, 0, 0, w, h, null);
                g2.setClip(clip);
            }
            g2.setColor(tint); g2.fill(r);
            // riflesso speculare in alto + luce di rimbalzo in basso
            Shape clip = g2.getClip(); g2.clip(r);
            g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 95), 0, Math.min(90, h), new Color(255, 255, 255, 0)));
            g2.fillRect(0, 0, w, Math.min(90, h));
            g2.setPaint(new GradientPaint(0, h - 40, new Color(255, 255, 255, 0), 0, h, new Color(160, 220, 255, 45)));
            g2.fillRect(0, Math.max(0, h - 40), w, 40);
            g2.setClip(clip);
            // bordo luminoso con frangia cromatica
            g2.setStroke(new BasicStroke(1.3f));
            g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 210), w, h, new Color(140, 220, 255, 120)));
            g2.draw(r);
            g2.dispose();
        }
    }

    static class GlassBtn extends JButton {
        boolean primary; private boolean hover, press;
        GlassBtn(String t, boolean primary) {
            super(t); this.primary = primary;
            setForeground(Color.WHITE); setFocusPainted(false); setContentAreaFilled(false);
            setBorderPainted(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(getFont().deriveFont(Font.BOLD, 13.5f));
            setBorder(new EmptyBorder(11, 18, 11, 18));
            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                public void mouseExited(MouseEvent e) { hover = false; press = false; repaint(); }
                public void mousePressed(MouseEvent e) { press = true; repaint(); }
                public void mouseReleased(MouseEvent e) { press = false; repaint(); }
            });
        }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (press) { g2.translate(w / 2.0, h / 2.0); g2.scale(.96, .96); g2.translate(-w / 2.0, -h / 2.0); }
            RoundRectangle2D r = new RoundRectangle2D.Float(1, 1, w - 2, h - 2, h - 2, h - 2);
            if (primary) g2.setPaint(new GradientPaint(0, 0, new Color(124, 92, 255), w, h, new Color(0, 160, 255)));
            else g2.setColor(new Color(255, 255, 255, hover ? 62 : 38));
            g2.fill(r);
            g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 110), 0, h / 2f, new Color(255, 255, 255, 0)));
            g2.fill(new RoundRectangle2D.Float(1, 1, w - 2, h / 2f, h, h));
            g2.setStroke(new BasicStroke(1.2f)); g2.setColor(new Color(255, 255, 255, 170)); g2.draw(r);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static JTextField glassField(String hint) {
        JTextField f = new JTextField();
        f.setOpaque(false); f.setBorder(new EmptyBorder(10, 16, 10, 16));
        f.setForeground(Color.WHITE); f.setCaretColor(Color.WHITE);
        f.setFont(f.getFont().deriveFont(14.5f));
        f.setText(hint); f.setForeground(new Color(180, 198, 235));
        f.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (f.getText().equals(hint)) { f.setText(""); f.setForeground(Color.WHITE); } }
            public void focusLost(FocusEvent e) {
                if (f.getText().isEmpty()) { f.setText(hint); f.setForeground(new Color(180, 198, 235)); } }
        });
        return f;
    }
    static JLabel label(String t, float size, boolean bold, Color c) {
        JLabel l = new JLabel(t); l.setForeground(c);
        l.setFont(l.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, size)); return l;
    }

    public Main() {
        super("Quar AI — Nexiquar");
        setDefaultCloseOperation(EXIT_ON_CLOSE); setSize(1180, 760); setMinimumSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
        Image logo = null;
        try {
            logo = new ImageIcon(Objects.requireNonNull(getClass().getResourceAsStream("/icon.png")).readAllBytes()).getImage();
            setIconImage(logo);
        } catch (Exception ignored) {}
        Aurora root = new Aurora(); rootRef = root; setContentPane(root);

        // ── Sidebar ──
        Glass side = new Glass(new BorderLayout(10, 12), 32, new Color(255, 255, 255, 24));
        side.setPreferredSize(new Dimension(300, 0));
        side.setBorder(new EmptyBorder(20, 18, 18, 18));
        JPanel brand = new JPanel(new BorderLayout(12, 0)); brand.setOpaque(false);
        if (logo != null) {
            JLabel li = new JLabel(new ImageIcon(logo.getScaledInstance(46, 46, Image.SCALE_SMOOTH)));
            brand.add(li, BorderLayout.WEST);
        }
        JPanel bt = new JPanel(new GridLayout(2, 1)); bt.setOpaque(false);
        bt.add(label("Quar AI", 21, true, Color.WHITE));
        bt.add(label("Nexiquar · Intelligence Suite", 11.5f, false, new Color(190, 205, 240)));
        brand.add(bt, BorderLayout.CENTER);
        JPanel sideTop = new JPanel(new BorderLayout(0, 14)); sideTop.setOpaque(false);
        sideTop.add(brand, BorderLayout.NORTH);
        GlassBtn nuova = new GlassBtn("＋  Nuova chat", true);
        sideTop.add(nuova, BorderLayout.CENTER);
        JPanel cercaBox = new Glass(new BorderLayout(), 999, new Color(255, 255, 255, 30));
        JTextField cerca = glassField("Cerca Altre AI…");
        cercaBox.add(cerca, BorderLayout.CENTER);
        sideTop.add(cercaBox, BorderLayout.SOUTH);
        side.add(sideTop, BorderLayout.NORTH);

        JList<AiClient.SpaceInfo> list = new JList<>(model);
        list.setOpaque(false); list.setBackground(new Color(0, 0, 0, 0));
        list.setSelectionBackground(new Color(124, 92, 255, 150));
        list.setCellRenderer((l, v, i, sel, foc) -> {
            JPanel c = new JPanel(new GridLayout(2, 1)); c.setOpaque(sel);
            c.setBackground(new Color(124, 92, 255, 150));
            c.setBorder(new EmptyBorder(7, 12, 7, 12));
            c.add(label("✦ " + v.title, 13.5f, true, Color.WHITE));
            c.add(label(v.id, 11f, false, new Color(195, 210, 245)));
            return c;
        });
        JScrollPane sp = new JScrollPane(list); sp.setOpaque(false); sp.getViewport().setOpaque(false);
        sp.setBorder(null); sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        JPanel listWrap = new JPanel(new BorderLayout(0, 8)); listWrap.setOpaque(false);
        listWrap.add(label("ALTRE AI · HUGGING FACE GRATIS", 10.5f, true, new Color(175, 195, 235)), BorderLayout.NORTH);
        listWrap.add(sp, BorderLayout.CENTER);
        side.add(listWrap, BorderLayout.CENTER);

        GlassBtn loginBtn = new GlassBtn("Accedi Nexiquar", false);
        GlassBtn cloudBtn = new GlassBtn("☁  File Nexiquar Cloud", false);
        GlassBtn paginaBtn = new GlassBtn("◎  Pagina Quar (offline)", false);
        JPanel sideBot = new JPanel(new GridLayout(3, 1, 0, 9)); sideBot.setOpaque(false);
        sideBot.add(loginBtn); sideBot.add(cloudBtn); sideBot.add(paginaBtn);
        side.add(sideBot, BorderLayout.SOUTH);
        root.add(side, BorderLayout.WEST);

        // ── Chat ──
        Glass main = new Glass(new BorderLayout(12, 12), 32, new Color(255, 255, 255, 20));
        main.setBorder(new EmptyBorder(20, 22, 18, 22));
        JPanel head = new JPanel(new BorderLayout()); head.setOpaque(false);
        head.add(label("Come posso aiutarti? ✦", 24, true, Color.WHITE), BorderLayout.WEST);
        JPanel pills = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); pills.setOpaque(false);
        for (JLabel p : new JLabel[]{status, netPill}) {
            p.setForeground(Color.WHITE); p.setFont(p.getFont().deriveFont(Font.BOLD, 12.5f));
            Glass pill = new Glass(new BorderLayout(), 999, new Color(255, 255, 255, 34));
            pill.setBorder(new EmptyBorder(6, 14, 6, 14)); pill.add(p, BorderLayout.CENTER);
            pills.add(pill);
        }
        head.add(pills, BorderLayout.EAST);
        main.add(head, BorderLayout.NORTH);

        chatBox.setOpaque(false);
        chatBox.setLayout(new BoxLayout(chatBox, BoxLayout.Y_AXIS));
        hero = new JPanel(); hero.setOpaque(false);
        hero.setLayout(new BoxLayout(hero, BoxLayout.Y_AXIS));
        hero.setBorder(new EmptyBorder(70, 30, 30, 30));
        JLabel h1 = label("Ciao, sono Quar AI ✦", 34, true, Color.WHITE); h1.setAlignmentX(.5f);
        JLabel h2 = label("NexiAgent, l'AI ufficiale Nexiquar — gratis, con i tuoi file Cloud.", 15, false, new Color(205, 218, 248));
        h2.setAlignmentX(.5f);
        JPanel chips = new JPanel(new GridLayout(2, 2, 12, 12)); chips.setOpaque(false);
        chips.setMaximumSize(new Dimension(640, 120)); chips.setAlignmentX(.5f);
        for (String c : new String[]{"✎  Scrivimi un testo", "✦  Ho un'idea, sviluppala", "</>  Genera del codice", "◎  Traduci in un'altra lingua"}) {
            GlassBtn chip = new GlassBtn(c, false);
            String prompt = c.substring(c.indexOf("  ") + 2);
            chip.addActionListener(e -> { input.setText(prompt + ": "); input.setForeground(Color.WHITE); input.requestFocus(); });
            chips.add(chip);
        }
        hero.add(h1); hero.add(Box.createVerticalStrut(10)); hero.add(h2);
        hero.add(Box.createVerticalStrut(26)); hero.add(chips);
        chatBox.add(hero);
        chatScroll = new JScrollPane(chatBox);
        chatScroll.setOpaque(false); chatScroll.getViewport().setOpaque(false); chatScroll.setBorder(null);
        chatScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        main.add(chatScroll, BorderLayout.CENTER);

        // Composer pillola di vetro
        Glass composer = new Glass(new BorderLayout(10, 0), 999, new Color(255, 255, 255, 34));
        composer.setBorder(new EmptyBorder(7, 10, 7, 7));
        GlassBtn attach = new GlassBtn("☁", false); attach.setToolTipText("Allega un file dal Nexiquar Cloud");
        attach.setBorder(new EmptyBorder(9, 15, 9, 15));
        input.setOpaque(false); input.setBorder(new EmptyBorder(10, 8, 10, 8));
        input.setForeground(Color.WHITE); input.setCaretColor(Color.WHITE);
        input.setFont(input.getFont().deriveFont(15.5f));
        String hint = "Chiedi qualcosa a Quar…";
        input.setText(hint); input.setForeground(new Color(180, 198, 235));
        input.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (input.getText().equals(hint)) { input.setText(""); input.setForeground(Color.WHITE); } }
            public void focusLost(FocusEvent e) {
                if (input.getText().isEmpty()) { input.setText(hint); input.setForeground(new Color(180, 198, 235)); } }
        });
        GlassBtn send = new GlassBtn("➤", true); send.setBorder(new EmptyBorder(10, 20, 10, 20));
        composer.add(attach, BorderLayout.WEST);
        composer.add(input, BorderLayout.CENTER);
        composer.add(send, BorderLayout.EAST);
        JPanel bottom = new JPanel(new BorderLayout(0, 8)); bottom.setOpaque(false);
        bottom.add(composer, BorderLayout.CENTER);
        JLabel foot = label("Quar è l'IA ufficiale di Nexiquar · la pagina e le chat si vedono anche offline", 11, false, new Color(175, 195, 235));
        foot.setHorizontalAlignment(SwingConstants.CENTER);
        bottom.add(foot, BorderLayout.SOUTH);
        main.add(bottom, BorderLayout.SOUTH);
        root.add(main, BorderLayout.CENTER);

        send.addActionListener(e -> invia());
        input.addActionListener(e -> invia());
        attach.addActionListener(e -> cloudPicker());
        cloudBtn.addActionListener(e -> cloudPicker());
        loginBtn.addActionListener(e -> login(loginBtn));
        paginaBtn.addActionListener(e -> apriPaginaOffline());
        nuova.addActionListener(e -> { chatBox.removeAll(); chatBox.add(hero); hasMessages = false;
            status.setText("✦ NexiAgent • gratis"); ai.useNexiAgent(); salvaCronologia(); refreshChat(); });
        cerca.addActionListener(e -> caricaCatalogo(cerca.getText().startsWith("Cerca") ? "" : cerca.getText()));
        list.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                AiClient.SpaceInfo s = list.getSelectedValue(); if (s == null) return;
                status.setText("Collego " + s.title + "…");
                new Thread(() -> { ai.useSpace(s.id, s.title);
                    SwingUtilities.invokeLater(() -> { status.setText("✦ " + s.title);
                        append("Sistema", "Ora parli con " + s.title + " (Space gratuito; se non risponde, non è compatibile chat)."); });
                }).start();
            }
        });
        caricaCronologia();
        caricaCatalogo("");
        avviaControlloRete();
    }

    void refreshChat() {
        chatBox.revalidate(); chatBox.repaint();
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = chatScroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    void append(String chi, String testo) { append(chi, testo, true); }
    void append(String chi, String testo, boolean salva) {
        if (!hasMessages) { chatBox.remove(hero); hasMessages = true; }
        boolean user = chi.equals("Tu");
        JTextArea ta = new JTextArea(testo);
        ta.setEditable(false); ta.setLineWrap(true); ta.setWrapStyleWord(true); ta.setOpaque(false);
        ta.setForeground(Color.WHITE); ta.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        ta.setBorder(new EmptyBorder(2, 4, 2, 4));
        int w = Math.min(620, Math.max(260, testo.length() * 8));
        ta.setSize(w, Short.MAX_VALUE);
        Glass bubble = new Glass(new BorderLayout(0, 4), 26,
            user ? new Color(124, 92, 255, 120) : new Color(255, 255, 255, 34));
        bubble.setBorder(new EmptyBorder(12, 16, 12, 16));
        bubble.add(label(chi, 11.5f, true, new Color(200, 218, 255)), BorderLayout.NORTH);
        bubble.add(ta, BorderLayout.CENTER);
        bubble.setMaximumSize(new Dimension(w + 40, Integer.MAX_VALUE));
        JPanel row = new JPanel(new FlowLayout(user ? FlowLayout.RIGHT : FlowLayout.LEFT, 4, 5));
        row.setOpaque(false); row.add(bubble);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, bubble.getPreferredSize().height + 12));
        chatBox.add(row);
        refreshChat();
        if (salva) salvaCronologia();
    }

    // ── Cronologia locale: visibile offline ──
    Path cronologiaPath() { return Paths.get(System.getProperty("user.home"), ".quar-ai", "chat-history.txt"); }
    final List<String[]> cronologia = new ArrayList<>();
    void salvaCronologia() {
        try {
            Files.createDirectories(cronologiaPath().getParent());
            StringBuilder sb = new StringBuilder();
            for (String[] m : cronologia)
                sb.append(m[0]).append('\t')
                  .append(m[1].replace("\\", "\\\\").replace("\n", "\\n")).append('\n');
            Files.writeString(cronologiaPath(), sb.toString(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
    }
    void caricaCronologia() {
        try {
            if (!Files.exists(cronologiaPath())) return;
            for (String line : Files.readAllLines(cronologiaPath(), StandardCharsets.UTF_8)) {
                int t = line.indexOf('\t'); if (t < 0) continue;
                String chi = line.substring(0, t);
                String testo = line.substring(t + 1).replace("\\n", "\n").replace("\\\\", "\\");
                cronologia.add(new String[]{chi, testo});
                append(chi, testo, false);
            }
        } catch (Exception ignored) {}
    }
    void registra(String chi, String testo) { cronologia.add(new String[]{chi, testo}); append(chi, testo); }

    // ── Rete: offline la pagina si vede, l'AI aspetta ──
    void avviaControlloRete() {
        new Thread(() -> {
            while (true) {
                boolean ok;
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress("nexiquar-nexiquar-llm-zero.hf.space", 443), 3500);
                    ok = true;
                } catch (Exception e) { ok = false; }
                if (ok != online) {
                    online = ok;
                    SwingUtilities.invokeLater(() -> {
                        netPill.setText(online ? "● Online" : "📴 Offline — AI in pausa");
                        if (!online) registra("Sistema", "📴 Sei offline: la pagina e le chat si vedono, l'AI risponde quando torna internet.");
                    });
                }
                try { Thread.sleep(20000); } catch (InterruptedException ignored) {}
            }
        }).start();
    }

    void apriPaginaOffline() {
        try {
            Path dir = Paths.get(System.getProperty("user.home"), ".quar-ai");
            Files.createDirectories(dir);
            Path page = dir.resolve("index.html");
            try (InputStream in = getClass().getResourceAsStream("/index.html")) {
                if (in == null) throw new IOException("index.html non trovato nel pacchetto");
                Files.copy(in, page, StandardCopyOption.REPLACE_EXISTING);
            }
            Desktop.getDesktop().browse(page.toUri());
            registra("Sistema", "🌐 Pagina Quar aperta dal file integrato: si vede anche senza internet, l'AI risponde solo online.");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Pagina non aperta: " + ex.getMessage());
        }
    }

    void invia() {
        String msg = input.getText().trim(); if (msg.isEmpty() || msg.startsWith("Chiedi qualcosa")) return;
        input.setText("");
        registra("Tu", msg + (allegatoNome != null ? "  [📎 " + allegatoNome + "]" : ""));
        if (!online) {
            registra("Sistema", "📴 Offline: ho salvato la domanda nella chat, l'AI risponderà quando torna internet. Rimandala pure allora.");
            allegatoNome = null; allegatoTesto = null;
            return;
        }
        String full = allegatoTesto != null ? msg + "\n\nContenuto del file allegato (" + allegatoNome + "):\n" + allegatoTesto : msg;
        allegatoNome = null; allegatoTesto = null;
        status.setText("✦ " + ai.spaceName + " sta scrivendo…");
        new Thread(() -> {
            try { String r = ai.chat(full);
                SwingUtilities.invokeLater(() -> { registra(ai.spaceName, r); status.setText("✦ " + ai.spaceName + " • gratis"); }); }
            catch (Exception ex) { SwingUtilities.invokeLater(() -> {
                registra("Sistema", "⚠️ " + ex.getMessage()); status.setText("✦ " + ai.spaceName); }); }
        }).start();
    }

    void caricaCatalogo(String q) {
        new Thread(() -> {
            try { List<AiClient.SpaceInfo> l = AiClient.catalogo(q);
                SwingUtilities.invokeLater(() -> { model.clear(); l.forEach(model::addElement); }); }
            catch (Exception ex) { SwingUtilities.invokeLater(() ->
                registra("Sistema", "Catalogo Altre AI non caricato (offline?): " + ex.getMessage())); }
        }).start();
    }

    void login(JButton loginBtn) {
        JTextField user = new JTextField(); JPasswordField pass = new JPasswordField();
        Object[] form = {"Utente Nexiquar:", user, "Password account:", pass};
        if (JOptionPane.showConfirmDialog(this, form, "Accedi Nexiquar", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        status.setText("Accesso…");
        new Thread(() -> {
            try { drive.login(user.getText(), new String(pass.getPassword()));
                SwingUtilities.invokeLater(() -> { loginBtn.setText("✓  " + drive.nome);
                    status.setText("✦ Ciao " + drive.nome);
                    registra("Sistema", "Accesso Nexiquar riuscito. Ora puoi allegare file dal Cloud."); }); }
            catch (Exception ex) { SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(this, "Accesso fallito: " + ex.getMessage())); }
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
                            SwingUtilities.invokeLater(() -> { status.setText("📎 " + allegatoNome);
                                registra("Sistema", "File cloud allegato: " + allegatoNome + ". Scrivi la domanda e invia."); }); }
                        catch (Exception ex) { SwingUtilities.invokeLater(() ->
                            JOptionPane.showMessageDialog(this, "Download fallito: " + ex.getMessage())); }
                    }).start();
                });
            } catch (Exception ex) { SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(this, "Cloud non raggiungibile: " + ex.getMessage())); }
        }).start();
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        SwingUtilities.invokeLater(() -> new Main().setVisible(true));
    }
}
