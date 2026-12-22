package app.nexiquar.quar.android;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import app.nexiquar.drive.core.*;
import app.nexiquar.quar.core.AiClient;
import java.util.*;

/** Quar AI nativa Android: NexiAgent/Altre AI, login Nexiquar, file cloud. Niente WebView. */
public final class MainActivity extends Activity {
    private final AiClient ai = new AiClient();
    private final DriveClient drive = new DriveClient();
    private TextView chat, status;
    private EditText input;
    private ScrollView scroll;
    private String allegatoNome, allegatoTesto;
    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Glass.color = Color.rgb(124, 58, 237);
        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraView(this), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(20), dp(16), dp(16));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        TextView title = new TextView(this); title.setText("Quar AI ✦"); title.setTextColor(Color.WHITE);
        title.setTextSize(30); title.setTypeface(Typeface.DEFAULT_BOLD); col.addView(title);
        status = new Glass.Pill(this); status.setText("NexiAgent • gratis"); status.setTextColor(Color.WHITE);
        status.setPadding(dp(14), dp(7), dp(14), dp(7));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2); slp.topMargin = dp(8); slp.bottomMargin = dp(10);
        col.addView(status, slp);

        LinearLayout actions = new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
        Glass.Btn altre = btn("✦ Altre AI", false), login = btn("Accedi", false), cloud = btn("☁ Cloud", false);
        for (Glass.Btn x : new Glass.Btn[]{altre, login, cloud}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(50), 1); p.setMargins(dp(3), 0, dp(3), dp(10));
            actions.addView(x, p);
        }
        col.addView(actions);

        Glass.Layout panel = new Glass.Layout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(14), dp(14));
        scroll = new ScrollView(this);
        chat = new TextView(this); chat.setTextColor(Color.WHITE); chat.setTextSize(16); chat.setLineSpacing(0, 1.25f);
        chat.setText("Ciao! Sono Quar AI con NexiAgent, l'AI ufficiale Nexiquar. Scrivimi, scegli un'altra AI o allega un file dal tuo Nexiquar Cloud.\n\n");
        scroll.addView(chat); panel.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        col.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = new LinearLayout(this); bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, dp(10), 0, 0);
        input = new Glass.Field(this); input.setHint("Scrivi a Quar AI…"); input.setTextColor(Color.rgb(20, 20, 40));
        input.setPadding(dp(16), dp(12), dp(16), dp(12)); input.setSingleLine(false); input.setMaxLines(3);
        Glass.Btn send = btn("Invia ➤", true);
        bottom.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-2, dp(54)); sp2.leftMargin = dp(8);
        bottom.addView(send, sp2); col.addView(bottom);
        setContentView(root);
        root.post(() -> Glass.captureBackdrop(root));

        send.setOnClickListener(v -> invia());
        altre.setOnClickListener(v -> altreAi());
        login.setOnClickListener(v -> login(login));
        cloud.setOnClickListener(v -> cloudPicker());
    }

    Glass.Btn btn(String t, boolean primary) {
        Glass.Btn b = new Glass.Btn(this); b.setText(t); b.primary = primary;
        b.setTextColor(primary ? Color.WHITE : Color.rgb(30, 20, 70)); b.setTextSize(14); b.setAllCaps(false);
        return b;
    }
    void append(String chi, String testo) {
        runOnUiThread(() -> { chat.append(chi + ": " + testo + "\n\n"); scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); });
    }
    void setStatus(String s) { runOnUiThread(() -> status.setText(s)); }
    void toast(String s) { runOnUiThread(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show()); }

    void invia() {
        String msg = input.getText().toString().trim(); if (msg.isEmpty()) return;
        input.setText(""); append("Tu", msg + (allegatoNome != null ? "  [📎 " + allegatoNome + "]" : ""));
        String full = allegatoTesto != null ? msg + "\n\nContenuto del file allegato (" + allegatoNome + "):\n" + allegatoTesto : msg;
        allegatoNome = null; allegatoTesto = null;
        setStatus(ai.spaceName + " sta scrivendo…");
        new Thread(() -> {
            try { append(ai.spaceName, ai.chat(full)); setStatus(ai.spaceName + " • gratis"); }
            catch (Exception e) { append("Sistema", "⚠️ " + e.getMessage()); setStatus(ai.spaceName); }
        }).start();
    }

    void altreAi() {
        setStatus("Carico catalogo Altre AI…");
        new Thread(() -> {
            try {
                List<AiClient.SpaceInfo> l = AiClient.catalogo("");
                String[] names = l.stream().map(s -> s.title).toArray(String[]::new);
                runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("✦ Altre AI (Hugging Face, gratis)")
                    .setItems(names, (d, i) -> {
                        AiClient.SpaceInfo s = l.get(i); setStatus("Collego " + s.title + "…");
                        new Thread(() -> { ai.useSpace(s.id, s.title); setStatus(s.title);
                            append("Sistema", "Ora parli con " + s.title + ". Se non risponde, quello Space non è compatibile chat."); }).start();
                    }).show());
                setStatus(ai.spaceName);
            } catch (Exception e) { toast("Catalogo non caricato: " + e.getMessage()); setStatus(ai.spaceName); }
        }).start();
    }

    void login(Glass.Btn loginBtn) {
        LinearLayout form = new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), 0);
        EditText user = new EditText(this); user.setHint("Utente Nexiquar");
        EditText pass = new EditText(this); pass.setHint("Password account");
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(user); form.addView(pass);
        new AlertDialog.Builder(this).setTitle("Accedi Nexiquar").setView(form)
            .setPositiveButton("Accedi", (d, i) -> {
                setStatus("Accesso…");
                new Thread(() -> {
                    try { drive.login(user.getText().toString(), pass.getText().toString());
                        runOnUiThread(() -> loginBtn.setText("👤 " + drive.nome));
                        setStatus("Ciao " + drive.nome);
                        append("Sistema", "Accesso Nexiquar riuscito. Ora puoi allegare file dal Cloud.");
                    } catch (Exception e) { toast("Accesso fallito: " + e.getMessage()); setStatus(ai.spaceName); }
                }).start();
            }).setNegativeButton("Annulla", null).show();
    }

    void cloudPicker() {
        if (!drive.loggedIn()) { toast("Prima accedi con il tuo account Nexiquar."); return; }
        setStatus("Carico i tuoi file cloud…");
        new Thread(() -> {
            try {
                drive.loadIndex();
                List<Map<String, Object>> files = new ArrayList<>();
                for (Map<String, Object> it : drive.miei())
                    if ("file".equals(it.get("tipo")) && !Json.bool(it.get("cestinato"))) files.add(it);
                if (files.isEmpty()) { toast("Nessun file nel tuo Nexiquar Cloud."); setStatus(ai.spaceName); return; }
                String[] names = files.stream().map(f -> Json.str(f.get("nome"), "?")).toArray(String[]::new);
                runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("☁ File Nexiquar Cloud")
                    .setItems(names, (d, i) -> {
                        setStatus("Scarico e decifro " + names[i] + "…");
                        new Thread(() -> {
                            try { byte[] data = drive.download(files.get(i), null);
                                allegatoNome = names[i]; allegatoTesto = AiClient.estraiTesto(allegatoNome, data);
                                setStatus("📎 " + allegatoNome + " allegato");
                                append("Sistema", "File cloud allegato: " + allegatoNome + ". Scrivi la domanda e invia.");
                            } catch (Exception e) { toast("Download fallito: " + e.getMessage()); }
                        }).start();
                    }).show());
            } catch (Exception e) { toast("Cloud non raggiungibile: " + e.getMessage()); setStatus(ai.spaceName); }
        }).start();
    }
}
