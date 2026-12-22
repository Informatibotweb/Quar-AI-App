package app.nexiquar.quar.core;

import app.nexiquar.drive.core.Json;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Chat AI native: NexiAgent (HF Space Nexiquar, gratis) + Altre AI (catalogo HF Spaces). */
public final class AiClient {
    public static final String NEXIAGENT_SPACE = "https://nexiquar-nexiquar-llm-zero.hf.space";
    public String spaceBase = NEXIAGENT_SPACE;
    public String spaceName = "NexiAgent";
    private String endpoint = "chat";

    private static String http(String method, String url, String json, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(15000); c.setReadTimeout(timeoutMs);
        c.setRequestProperty("User-Agent", "QuarAI-Native/1.0");
        if (json != null) {
            c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        if (code >= 400) throw new IOException("HTTP " + code + ": " + body.substring(0, Math.min(200, body.length())));
        return body;
    }

    /** Scopre endpoint chat/predict dello Space via /gradio_api/info. */
    public void discover() {
        for (String ep : new String[]{"chat", "chat_reply", "predict", "respond"}) {
            try {
                String info = http("GET", spaceBase + "/gradio_api/info", null, 20000);
                if (info.contains("\"/" + ep + "\"") || info.contains("/" + ep)) { endpoint = ep; return; }
            } catch (Exception ignored) { return; }
        }
    }

    public String chat(String message) throws Exception {
        String payload = "{\"data\":[" + Json.compact(message) + "]}";
        String post = http("POST", spaceBase + "/gradio_api/call/" + endpoint, payload, 30000);
        String eventId = Json.str(Json.obj(Json.parse(post)).get("event_id"), "");
        if (eventId.isEmpty()) throw new IOException("Nessun event_id da " + spaceName);
        // SSE: leggi finche' arriva data: con output, deadline 120s
        HttpURLConnection c = (HttpURLConnection) new URL(spaceBase + "/gradio_api/call/" + endpoint + "/" + URLEncoder.encode(eventId, "UTF-8")).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(120000);
        c.setRequestProperty("User-Agent", "QuarAI-Native/1.0");
        String last = null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
            String line; long deadline = System.currentTimeMillis() + 120000;
            while ((line = r.readLine()) != null && System.currentTimeMillis() < deadline) {
                if (line.startsWith("data:")) {
                    String d = line.substring(5).trim();
                    if (!d.isEmpty() && !d.equals("null")) last = d;
                    if (d.contains("\"output\"") || d.startsWith("[")) break;
                }
                if (line.contains("event: complete") && last != null) break;
                if (line.contains("event: error")) throw new IOException(spaceName + " ha dato errore");
            }
        }
        if (last == null) throw new IOException("Nessuna risposta da " + spaceName + " (timeout/limite gratuito?)");
        Object parsed = Json.parse(last);
        Object data = parsed instanceof Map ? Json.obj(parsed).get("data") : parsed;
        List<Object> arr = Json.arr(data);
        if (!arr.isEmpty()) {
            Object first = arr.get(0);
            if (first instanceof String) return (String) first;
            // history style [[user,bot],...]
            List<Object> pairs = Json.arr(first);
            if (!pairs.isEmpty()) {
                List<Object> pair = Json.arr(pairs.get(pairs.size() - 1));
                if (pair.size() > 1) return String.valueOf(pair.get(1));
            }
            return Json.compact(first);
        }
        return last;
    }

    public static final class SpaceInfo {
        public String id, title; public int likes;
        public String toString() { return title + "  (" + id + ")"; }
    }

    /** Catalogo Altre AI: Spaces HF popolari con gradio. */
    public static List<SpaceInfo> catalogo(String query) throws Exception {
        String url = "https://huggingface.co/api/spaces?sdk=gradio&sort=likes&direction=-1&limit=40"
            + (query == null || query.trim().isEmpty() ? "" : "&search=" + URLEncoder.encode(query.trim(), "UTF-8"));
        List<SpaceInfo> out = new ArrayList<>();
        SpaceInfo nx = new SpaceInfo(); nx.id = "Nexiquar/Nexiquar-LLM-Zero"; nx.title = "✦ NexiAgent (ufficiale Nexiquar)"; out.add(nx);
        for (Object o : Json.arr(Json.parse(http("GET", url, null, 30000)))) {
            Map<String, Object> m = Json.obj(o);
            SpaceInfo s = new SpaceInfo();
            s.id = Json.str(m.get("id"), "");
            Map<String, Object> card = Json.obj(m.get("cardData"));
            s.title = Json.str(card.get("title"), s.id);
            s.likes = (int) Json.lng(m.get("likes"));
            if (!s.id.isEmpty()) out.add(s);
        }
        return out;
    }

    public void useNexiAgent() {
        spaceName = "NexiAgent";
        spaceBase = NEXIAGENT_SPACE;
        endpoint = "chat";
        discover();
    }

    public void useSpace(String id, String title) {
        spaceName = title;
        spaceBase = "https://" + id.toLowerCase().replace("/", "-").replace("_", "-").replace(".", "-") + ".hf.space";
        endpoint = "chat";
        discover();
    }

    /** Estrae testo da file cloud decifrati per allegarlo alla chat. */
    public static String estraiTesto(String nome, byte[] data) {
        String n = nome.toLowerCase();
        try {
            if (n.matches(".*\\.(txt|md|csv|json|html|htm|xml|java|py|js|css|log)$")) {
                String t = new String(data, StandardCharsets.UTF_8);
                if (n.endsWith(".html") || n.endsWith(".htm")) t = t.replaceAll("<[^>]+>", " ");
                return taglia(t);
            }
            if (n.matches(".*\\.(docx|pptx|xlsx|odt|ods|odp)$")) {
                StringBuilder sb = new StringBuilder();
                try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
                    ZipEntry e;
                    while ((e = z.getNextEntry()) != null) {
                        String en = e.getName();
                        if (en.endsWith(".xml") && (en.contains("document") || en.contains("slide") || en.contains("sharedStrings") || en.equals("content.xml"))) {
                            String xml = new String(z.readAllBytes(), StandardCharsets.UTF_8);
                            sb.append(xml.replaceAll("<[^>]+>", " ")).append("\n");
                        }
                    }
                }
                return taglia(sb.toString().replaceAll("\\s+", " "));
            }
        } catch (Exception ex) { return "[estrazione fallita: " + ex.getMessage() + "]"; }
        return "[formato non testuale: " + nome + ", " + data.length + " byte]";
    }
    private static String taglia(String t) { return t.length() > 12000 ? t.substring(0, 12000) + "\n[...tagliato]" : t; }
}
