package app.nexiquar.drive.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Client Telegram Bot API (stesso backend del sito), senza dipendenze. */
public final class Tg {
    // Sovrascrivibili nei test offline (mock locale).
    public static String apiBase = Config.API_BASE;
    public static String fileBase = Config.FILE_BASE;
    public static String chatId = Config.CHAT_ID;

    private Tg() {}

    private static boolean isLoopback(URL u) {
        String h = u.getHost();
        return "127.0.0.1".equals(h) || "localhost".equals(h) || "::1".equals(h);
    }

    public interface Progress { void onProgress(long sent, long total); }

    /** Trasporto iniettabile: HTTP reale in produzione, fake nei test offline. */
    public interface Transport {
        Map<String, Object> call(String method, byte[] body, String contentType, Progress progress) throws Exception;
        byte[] download(String url, long maxBytes, Progress progress) throws Exception;
    }
    public static Transport transport = null; // null = HTTP

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static Map<String, Object> call(String method, byte[] body, String contentType, int timeoutMs, Progress progress) throws Exception {
        if (transport != null) return transport.call(method, body, contentType, progress);
        int retries = 3;
        for (;;) {
            URL url = new URL(apiBase + method);
            HttpURLConnection c = (HttpURLConnection) (isLoopback(url)
                ? url.openConnection(java.net.Proxy.NO_PROXY) : url.openConnection());
            c.setRequestMethod("POST");
            c.setConnectTimeout(20000);
            c.setReadTimeout(timeoutMs);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", contentType);
            c.setFixedLengthStreamingMode(body.length);
            try (OutputStream os = c.getOutputStream()) {
                int off = 0;
                while (off < body.length) {
                    int chunk = Math.min(65536, body.length - off);
                    os.write(body, off, chunk);
                    off += chunk;
                    if (progress != null) progress.onProgress(off, body.length);
                }
            } catch (Exception e) {
                if (retries > 0) { retries--; Thread.sleep(600); continue; }
                throw new Exception("Telegram non raggiungibile: controlla la connessione e riprova. (" + e + ")");
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = in == null ? "" : new String(readAll(in), StandardCharsets.UTF_8);
            Map<String, Object> data = null;
            try { data = Json.obj(Json.parse(text)); } catch (Exception ignored) {}
            if (data != null && Json.bool(data.get("ok")) && data.containsKey("result")) return data;
            int errCode = data != null && data.get("error_code") != null ? (int) Json.lng(data.get("error_code")) : code;
            if ((errCode == 429 || errCode >= 500) && retries > 0) {
                retries--;
                long wait = 800;
                if (errCode == 429 && data != null) {
                    long ra = Json.lng(Json.obj(data.get("parameters")).get("retry_after"));
                    wait = Math.min(60000, Math.max(1000, ra * 1000));
                }
                Thread.sleep(wait);
                continue;
            }
            String desc = data != null ? Json.str(data.get("description")) : null;
            throw new Exception(desc != null ? desc : ("HTTP " + code));
        }
    }

    public static Object method(String method, Map<String, String> params) throws Exception {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (e.getValue() == null) continue;
            if (b.length() > 0) b.append('&');
            b.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=')
             .append(URLEncoder.encode(e.getValue(), "UTF-8"));
        }
        return call(method, b.toString().getBytes(StandardCharsets.UTF_8),
            "application/x-www-form-urlencoded", 30000, null).get("result");
    }

    public static Map<String, String> params(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    /** sendDocument: ritorna il messaggio Telegram (Map). */
    public static Map<String, Object> uploadDocument(byte[] bytes, String filename, String caption, Progress progress) throws Exception {
        String boundary = "----NexiquarDrive" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writePart(body, boundary, "chat_id", null, chatId.getBytes(StandardCharsets.UTF_8));
        writePart(body, boundary, "caption", null, (caption == null ? "Nexiquar Cloud Drive" : caption).getBytes(StandardCharsets.UTF_8));
        writePart(body, boundary, "document", filename, bytes);
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        Map<String, Object> data = call("sendDocument", body.toByteArray(),
            "multipart/form-data; boundary=" + boundary, 180000, progress);
        return Json.obj(data.get("result"));
    }

    private static void writePart(ByteArrayOutputStream body, String boundary, String name, String filename, byte[] data) throws Exception {
        StringBuilder h = new StringBuilder();
        h.append("--").append(boundary).append("\r\n");
        h.append("Content-Disposition: form-data; name=\"").append(name).append('"');
        if (filename != null) h.append("; filename=\"").append(filename.replace("\"", "")).append('"');
        h.append("\r\n");
        if (filename != null) h.append("Content-Type: application/octet-stream\r\n");
        h.append("\r\n");
        body.write(h.toString().getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    public static byte[] downloadFile(String fileId, long maxBytes, Progress progress) throws Exception {
        Map<String, Object> info = Json.obj(method("getFile", params("file_id", fileId)));
        String path = Json.str(info.get("file_path"));
        if (path == null) throw new Exception("Percorso file Telegram non disponibile");
        StringBuilder url = new StringBuilder(fileBase);
        String[] parts = path.replaceFirst("^/+", "").split("/");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) url.append('/');
            url.append(URLEncoder.encode(parts[i], "UTF-8").replace("+", "%20"));
        }
        if (transport != null) return transport.download(url.toString(), maxBytes, progress);
        URL dlUrl = new URL(url.toString());
        HttpURLConnection c = (HttpURLConnection) (isLoopback(dlUrl)
            ? dlUrl.openConnection(java.net.Proxy.NO_PROXY) : dlUrl.openConnection());
        c.setConnectTimeout(20000);
        c.setReadTimeout(180000);
        int code = c.getResponseCode();
        if (code >= 400) throw new Exception("Download non riuscito (HTTP " + code + ")");
        long total = c.getContentLengthLong();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (maxBytes > 0 && out.size() > maxBytes)
                    throw new Exception("Il file supera " + (maxBytes / 1048576) + " MB");
                if (progress != null) progress.onProgress(out.size(), total);
            }
        }
        return out.toByteArray();
    }
}
