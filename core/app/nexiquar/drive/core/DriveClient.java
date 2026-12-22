package app.nexiquar.drive.core;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Nexiquar Drive nativo: stesso backend del sito (indice fissato nel canale
 * Telegram del bot Nexiquar Cloud, account Nexiquar, file cifrati nexqenc-v1).
 * Ogni mutazione ricarica l'indice fresco prima di scrivere, per non
 * sovrascrivere modifiche fatte dal sito o da altre app.
 */
public final class DriveClient {
    public static final long MAX_UPLOAD = 50L * 1048576;
    public static final long MAX_DOWNLOAD = 20L * 1048576;
    private static final String AUTH_SHA256 = "574a2df8887f25cb13064a1f0cb78e0db99af35f7866518d053b07c0df273cfe";
    private static final String LEGACY_OWNER = "nn lo so";
    private static final Map<String, String> ALIASES = new LinkedHashMap<>();
    static { ALIASES.put("nexiquar@gmail.com", LEGACY_OWNER); }

    public Map<String, Object> account;
    public String username;
    public String nome;
    private byte[] masterRaw;
    private String companySpki;
    public Map<String, Object> index;
    private String pinnedFileId;
    private long pinnedMessageId;

    public boolean loggedIn() { return account != null && masterRaw != null; }

    public void logout() { account = null; username = null; nome = null; masterRaw = null; index = null; }

    static String nowIso() { return Instant.now().toString(); }
    static String nid() {
        return "i" + Long.toString(System.currentTimeMillis(), 36)
            + Long.toString((long) (Math.random() * 2176782336L), 36);
    }
    public static String normalizzaUserId(String raw) {
        String r = raw == null ? "" : raw.trim();
        String alias = ALIASES.get(r.toLowerCase());
        return alias != null ? alias : r;
    }

    // ---------- indice ----------
    public synchronized Map<String, Object> loadIndex() throws Exception {
        Map<String, Object> chat = Json.obj(Tg.method("getChat", Tg.params("chat_id", Tg.chatId)));
        Map<String, Object> msg = Json.obj(chat.get("pinned_message"));
        Map<String, Object> doc = Json.obj(msg.get("document"));
        String fileId = Json.str(doc.get("file_id"));
        if (fileId == null) {
            index = new LinkedHashMap<>();
            index.put("accounts", new ArrayList<>());
            index.put("items", new ArrayList<>());
            pinnedFileId = null; pinnedMessageId = 0;
            return index;
        }
        byte[] bytes = Tg.downloadFile(fileId, MAX_DOWNLOAD, null);
        Object parsed = Json.parse(new String(bytes, StandardCharsets.UTF_8));
        index = normalizeIndex(Json.obj(parsed));
        pinnedFileId = fileId;
        pinnedMessageId = Json.lng(msg.get("message_id"));
        return index;
    }

    static Map<String, Object> normalizeIndex(Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>(raw);
        List<Object> items = new ArrayList<>();
        if (raw.get("items") instanceof List) {
            for (Object o : Json.arr(raw.get("items"))) if (o != null) items.add(normalizeItem(Json.obj(o)));
        } else {
            for (Object o : Json.arr(raw.get("folders"))) {
                Map<String, Object> f = new LinkedHashMap<>(Json.obj(o)); f.put("tipo", "cartella");
                items.add(normalizeItem(f));
            }
            for (Object o : Json.arr(raw.get("files"))) {
                Map<String, Object> f = new LinkedHashMap<>(Json.obj(o)); f.put("tipo", "file");
                items.add(normalizeItem(f));
            }
        }
        out.put("items", items);
        if (!(out.get("accounts") instanceof List)) out.put("accounts", new ArrayList<>());
        return out;
    }

    static Map<String, Object> normalizeItem(Map<String, Object> it) {
        Map<String, Object> out = new LinkedHashMap<>(it);
        boolean folder = "cartella".equals(Json.str(it.get("tipo")))
            || (it.get("file") == null && it.get("fileId") == null && it.get("messageId") == null);
        Object gen = it.containsKey("genitore") ? it.get("genitore")
            : it.containsKey("parentId") ? it.get("parentId") : it.get("folderId");
        Object orig = it.containsKey("genitore_originale") ? it.get("genitore_originale")
            : it.containsKey("originalParentId") ? it.get("originalParentId") : it.get("originalFolderId");
        out.put("id", Json.str(it.get("id"), nid()));
        out.put("tipo", folder ? "cartella" : "file");
        out.put("nome", Json.str(it.get("nome"), Json.str(it.get("name"), folder ? "Cartella" : "file")));
        out.put("genitore", gen == null || "root".equals(gen) ? null : String.valueOf(gen));
        out.put("owner", Json.str(it.get("owner"), LEGACY_OWNER));
        out.put("preferito", Json.bool(it.get("preferito")) || Json.bool(it.get("starred")));
        boolean trashed = it.containsKey("cestinato") ? Json.bool(it.get("cestinato")) : Json.bool(it.get("trashed"));
        out.put("cestinato", trashed);
        out.put("cestinato_il", it.get("cestinato_il") != null ? it.get("cestinato_il") : it.get("trashedAt"));
        out.put("genitore_originale", orig == null || "root".equals(orig) ? null : String.valueOf(orig));
        String creato = Json.str(it.get("creato_il"), Json.str(it.get("createdAt"), Json.str(it.get("upload_at"), nowIso())));
        out.put("creato_il", creato);
        out.put("upload_at", Json.str(it.get("upload_at"), Json.str(it.get("createdAt"), creato)));
        if (!folder) {
            Object file = it.get("file") != null ? it.get("file") : it.get("fileId");
            out.put("file", file);
            out.put("fileId", file);
            out.put("messageId", it.get("messageId"));
            out.put("size", (double) Json.lng(it.get("size")));
            out.put("mime", Json.str(it.get("mime"), "application/octet-stream"));
            boolean enc = it.containsKey("encrypted") ? Json.bool(it.get("encrypted")) : Json.bool(it.get("enc"));
            out.put("encrypted", enc);
            out.put("enc", enc);
            out.put("encFormat", Json.str(it.get("encFormat"), Crypto.ENC_FORMAT));
            out.put("maxPrivacy", Json.bool(it.get("maxPrivacy")));
            out.put("encryptedSize", (double) (Json.lng(it.get("encryptedSize")) > 0
                ? Json.lng(it.get("encryptedSize")) : Json.lng(it.get("size"))));
        }
        return out;
    }

    /** Mantiene la compatibilità folders/files/items come il sito. */
    static void syncCompat(Map<String, Object> copia) {
        List<Object> folders = new ArrayList<>(), files = new ArrayList<>(), items = new ArrayList<>();
        for (Object o : Json.arr(copia.get("items"))) {
            if (o == null) continue;
            Map<String, Object> it = normalizeItem(Json.obj(o));
            items.add(it);
            if ("cartella".equals(it.get("tipo"))) {
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("id", it.get("id")); f.put("name", it.get("nome")); f.put("owner", it.get("owner"));
                f.put("parentId", it.get("genitore") == null ? "root" : it.get("genitore"));
                f.put("createdAt", it.get("creato_il"));
                f.put("trashed", it.get("cestinato")); f.put("trashedAt", it.get("cestinato_il"));
                f.put("originalParentId", it.get("genitore_originale"));
                f.put("starred", it.get("preferito"));
                folders.add(f);
            } else {
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("id", it.get("id")); f.put("name", it.get("nome")); f.put("owner", it.get("owner"));
                f.put("size", it.get("size")); f.put("mime", it.get("mime"));
                f.put("fileId", it.get("file")); f.put("messageId", it.get("messageId"));
                f.put("folderId", it.get("genitore") == null ? "root" : it.get("genitore"));
                f.put("createdAt", it.get("upload_at"));
                f.put("trashed", it.get("cestinato")); f.put("trashedAt", it.get("cestinato_il"));
                f.put("originalFolderId", it.get("genitore_originale"));
                f.put("starred", it.get("preferito"));
                f.put("enc", !Boolean.FALSE.equals(it.get("encrypted")));
                f.put("encFormat", it.get("encFormat"));
                f.put("maxPrivacy", it.get("maxPrivacy"));
                f.put("encryptedSize", it.get("encryptedSize"));
                files.add(f);
            }
        }
        copia.put("items", items);
        copia.put("app", "Nexiquar Cloud Drive");
        copia.put("version", 2.0);
        copia.put("updatedAt", nowIso());
        copia.put("folders", folders);
        copia.put("files", files);
    }

    public synchronized void writeIndex() throws Exception {
        Map<String, Object> copia = Json.obj(Json.parse(Json.stringify(index)));
        syncCompat(copia);
        copia.remove("_telegram");
        byte[] bytes = Json.stringify(copia).getBytes(StandardCharsets.UTF_8);
        Map<String, Object> msg = Tg.uploadDocument(bytes, Config.INDEX_FILE, "Nexiquar Cloud Drive - indice", null);
        long newMsgId = Json.lng(msg.get("message_id"));
        try {
            Tg.method("pinChatMessage", Tg.params("chat_id", Tg.chatId, "message_id", String.valueOf(newMsgId)));
        } catch (Exception e) {
            throw new Exception("Permesso \"Fissa messaggi\" mancante per il bot: " + e.getMessage());
        }
        if (pinnedMessageId > 0 && pinnedMessageId != newMsgId) {
            try { Tg.method("deleteMessage", Tg.params("chat_id", Tg.chatId, "message_id", String.valueOf(pinnedMessageId))); }
            catch (Exception ignored) {}
        }
        pinnedMessageId = newMsgId;
        pinnedFileId = Json.str(Json.obj(msg.get("document")).get("file_id"));
        index = copia;
    }

    // ---------- account ----------
    private static Map<String, Object> trovaAccount(List<Object> lista, String userId, String raw) {
        String rawLower = raw.trim().toLowerCase();
        for (Object o : lista) {
            Map<String, Object> a = Json.obj(o);
            String email = Json.str(a.get("email"));
            if (userId.equals(Json.str(a.get("username")))
                    || rawLower.equals(Json.str(a.get("username")))
                    || (email != null && email.toLowerCase().equals(rawLower))) return a;
        }
        return null;
    }

    private static boolean verificaPassword(Map<String, Object> acc, String password) throws Exception {
        Map<String, Object> pw = Json.obj(acc.get("password"));
        String hash = Json.str(pw.get("hash"));
        if (hash == null) return false;
        String salt = Json.str(pw.get("salt"));
        String calc = salt != null ? Crypto.sha256Hex(salt + ":" + password + ":" + salt)
                                   : Crypto.sha256Hex(password);
        return Crypto.costanteUguale(calc, hash);
    }

    private static Map<String, Object> nuovoAccount(List<Object> lista, String userId, String raw, String password) throws Exception {
        Map<String, Object> acc = new LinkedHashMap<>();
        long maxId = 0;
        for (Object o : lista) maxId = Math.max(maxId, Json.lng(Json.obj(o).get("id")));
        acc.put("id", (double) (maxId + 1));
        acc.put("username", userId);
        acc.put("nome", raw);
        acc.put("email", raw.contains("@") ? raw : "");
        Map<String, Object> pw = new LinkedHashMap<>();
        pw.put("alg", "sha256");
        pw.put("hash", Crypto.sha256Hex(password));
        acc.put("password", pw);
        acc.put("icona", null); acc.put("icona_originale", null); acc.put("icona_aggiornata_il", null);
        acc.put("creato_il", nowIso()); acc.put("ultimo_accesso", nowIso()); acc.put("accessi", 1.0);
        return acc;
    }

    /** Login identico a drive.html, inclusa derivazione chiave cifratura. */
    public synchronized void login(String rawInput, String password) throws Exception {
        String raw = rawInput == null ? "" : rawInput.trim();
        if (raw.isEmpty() || password == null || password.isEmpty())
            throw new Exception("Inserisci ID utente e password Nexiquar");
        String userId = normalizzaUserId(raw);
        loadIndex();
        List<Object> lista = Json.arr(index.get("accounts"));
        Map<String, Object> acc = trovaAccount(lista, userId, raw);
        String hash = Crypto.sha256Hex(password);
        boolean created = false;
        if (acc == null && Crypto.costanteUguale(hash, AUTH_SHA256)) {
            acc = nuovoAccount(lista, userId, raw, password);
            lista.add(acc);
            index.put("accounts", lista);
            created = true;
        }
        if (acc == null) throw new Exception("ID utente non riconosciuto");
        if (!verificaPassword(acc, password)) throw new Exception("Password Nexiquar non corretta");

        // Chiave cifratura: master wrappata oppure meta account/indice.
        Map<String, Object> idxCrypto = Json.obj(index.get("crypto"));
        companySpki = Json.str(idxCrypto.get("companyPublicKey"), Crypto.COMPANY_PUBLIC_KEY_SPKI);
        boolean indexDirty = created;
        if (acc.get("wrappedMasterKey") != null) {
            int iterations = iterationsOf(idxCrypto);
            String saltB64 = Json.str(acc.get("kdfSalt"), Json.str(idxCrypto.get("userSalt")));
            byte[] userRaw = Crypto.deriveRawKey(password, Json.str(acc.get("keyUserId"), userId),
                Crypto.unb64(saltB64), iterations);
            if (!Crypto.costanteUguale(Crypto.verifier(userRaw), Json.str(acc.get("keyVerifier"))))
                throw new Exception("Password Nexiquar non corretta");
            masterRaw = Crypto.aesGcmDecrypt(userRaw, Crypto.unb64(Json.str(acc.get("wrapIv"))),
                Crypto.unb64(Json.str(acc.get("wrappedMasterKey"))));
        } else {
            Map<String, Object> accCrypto = Json.obj(acc.get("crypto"));
            Map<String, Object> meta = accCrypto.get("userSalt") != null ? accCrypto : idxCrypto;
            if (meta.get("userSalt") == null || meta.get("verifier") == null) {
                meta = Crypto.creaCryptoMeta(password, Json.str(acc.get("keyUserId"), userId));
                if (acc.get("crypto") == null) acc.put("crypto", meta);
                if (index.get("crypto") == null) index.put("crypto", meta);
                acc.put("kdfSalt", meta.get("userSalt"));
                acc.put("keyVerifier", meta.get("verifier"));
                if (acc.get("keyUserId") == null) acc.put("keyUserId", userId);
                indexDirty = true;
            }
            masterRaw = preparaChiave(meta, password, Json.str(acc.get("keyUserId"), userId),
                new String[]{raw, raw.toLowerCase(), Json.str(acc.get("username"))});
        }

        acc.put("ultimo_accesso", nowIso());
        acc.put("accessi", (double) (Json.lng(acc.get("accessi")) + 1));
        account = acc;
        username = Json.str(acc.get("username"));
        nome = Json.str(acc.get("nome"), username);
        if (indexDirty) {
            index.put("accounts", lista);
            index.put("accountsSchema", "nexiquar-account/v1");
            index.put("accountsUpdatedAt", nowIso());
            writeIndex();
            // writeIndex sostituisce index: riallinea il riferimento account
            account = trovaAccount(Json.arr(index.get("accounts")), username, username);
        }
    }

    private static int iterationsOf(Map<String, Object> meta) {
        long it = Json.lng(Json.obj(meta.get("kdf")).get("iterations"));
        return it > 0 ? (int) it : Crypto.KDF_ITERATIONS;
    }

    private static byte[] preparaChiave(Map<String, Object> meta, String password, String userId, String[] candidati) throws Exception {
        int iterations = iterationsOf(meta);
        byte[] salt = Crypto.unb64(Json.str(meta.get("userSalt")));
        List<String> ids = new ArrayList<>();
        ids.add(userId);
        for (String id : new String[]{LEGACY_OWNER, "nexiquar@gmail.com", "Nexiquar", "nexiquar", "admin", "Administrator"})
            if (!ids.contains(id)) ids.add(id);
        for (String id : candidati) if (id != null && !ids.contains(id)) ids.add(id);
        for (String id : ids) {
            byte[] raw = Crypto.deriveRawKey(password, id, salt, iterations);
            if (Crypto.costanteUguale(Crypto.verifier(raw), Json.str(meta.get("verifier")))) return raw;
        }
        throw new Exception("ID utente o password non corretti per questo cloud");
    }

    /** Registrazione come drive.html (primo account libero, poi password esistente). */
    public synchronized void register(String rawInput, String password, String masterPassword) throws Exception {
        String raw = rawInput == null ? "" : rawInput.trim();
        if (raw.isEmpty()) throw new Exception("Inserisci il nuovo ID utente");
        if (password == null || password.length() < 6)
            throw new Exception("La nuova password deve avere almeno 6 caratteri");
        String userId = normalizzaUserId(raw);
        loadIndex();
        List<Object> lista = Json.arr(index.get("accounts"));
        if (trovaAccount(lista, userId, raw) != null) throw new Exception("ID utente già in uso");
        for (Object o : lista) {
            String email = Json.str(Json.obj(o).get("email"));
            if (email != null && email.toLowerCase().equals(raw.toLowerCase()))
                throw new Exception("Email già in uso");
        }
        Map<String, Object> idxCrypto = Json.obj(index.get("crypto"));
        Map<String, Object> acc;
        if (lista.isEmpty()) {
            byte[] chiave = null;
            String keyUserId = userId;
            Map<String, Object> meta = idxCrypto;
            if (meta.get("userSalt") != null) {
                for (String id : new String[]{LEGACY_OWNER, "nexiquar@gmail.com", "Nexiquar", "nexiquar", "admin", "Administrator"}) {
                    byte[] prova = Crypto.deriveRawKey(password, id, Crypto.unb64(Json.str(meta.get("userSalt"))), iterationsOf(meta));
                    if (Crypto.costanteUguale(Crypto.verifier(prova), Json.str(meta.get("verifier")))) {
                        chiave = prova; keyUserId = id; break;
                    }
                }
            }
            Map<String, Object> cryptoPersonale = null;
            if (chiave == null) {
                cryptoPersonale = Crypto.creaCryptoMeta(password, userId);
                meta = cryptoPersonale;
                chiave = Crypto.deriveRawKey(password, userId, Crypto.unb64(Json.str(meta.get("userSalt"))), iterationsOf(meta));
            }
            acc = nuovoAccount(lista, userId, raw, password);
            acc.put("keyUserId", keyUserId);
            acc.put("kdfSalt", meta.get("userSalt"));
            acc.put("keyVerifier", Crypto.verifier(chiave));
            acc.put("crypto", cryptoPersonale);
        } else {
            if (masterPassword == null || masterPassword.isEmpty())
                throw new Exception("Inserisci la password di un account già esistente");
            if (!Crypto.costanteUguale(Crypto.sha256Hex(masterPassword), AUTH_SHA256))
                throw new Exception("Password Nexiquar non corretta");
            if (idxCrypto.get("userSalt") == null) throw new Exception("Indice senza metadati di cifratura");
            byte[] master = null;
            for (String id : new String[]{LEGACY_OWNER, "nexiquar@gmail.com", "Nexiquar", "nexiquar", "admin", "Administrator"}) {
                byte[] prova = Crypto.deriveRawKey(masterPassword, id,
                    Crypto.unb64(Json.str(idxCrypto.get("userSalt"))), iterationsOf(idxCrypto));
                if (Crypto.costanteUguale(Crypto.verifier(prova), Json.str(idxCrypto.get("verifier")))) { master = prova; break; }
            }
            if (master == null) throw new Exception("Password Nexiquar attuale non corretta");
            byte[] userRaw = Crypto.deriveRawKey(password, userId,
                Crypto.unb64(Json.str(idxCrypto.get("userSalt"))), iterationsOf(idxCrypto));
            byte[] iv = Crypto.random(12);
            acc = nuovoAccount(lista, userId, raw, password);
            acc.put("keyUserId", userId);
            acc.put("kdfSalt", idxCrypto.get("userSalt"));
            acc.put("keyVerifier", Crypto.verifier(userRaw));
            acc.put("wrapIv", Crypto.b64(iv));
            acc.put("wrappedMasterKey", Crypto.b64(Crypto.aesGcmEncrypt(userRaw, iv, master)));
        }
        lista.add(acc);
        index.put("accounts", lista);
        index.put("accountsSchema", "nexiquar-account/v1");
        index.put("accountsUpdatedAt", nowIso());
        writeIndex();
    }

    // ---------- file ----------
    public List<Map<String, Object>> items() {
        List<Map<String, Object>> out = new ArrayList<>();
        if (index == null) return out;
        for (Object o : Json.arr(index.get("items"))) out.add(Json.obj(o));
        return out;
    }

    public List<Map<String, Object>> miei() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> it : items()) if (username != null && username.equals(it.get("owner"))) out.add(it);
        return out;
    }

    public List<Map<String, Object>> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> it : miei()) {
            if (Json.bool(it.get("cestinato"))) continue;
            if (q.isEmpty() || Json.str(it.get("nome"), "").toLowerCase().contains(q)) out.add(it);
        }
        return out;
    }

    public long quotaUsata() {
        long tot = 0;
        for (Map<String, Object> it : miei()) if ("file".equals(it.get("tipo"))) tot += Json.lng(it.get("size"));
        return tot;
    }

    private interface Mutazione { void applica(List<Object> items) throws Exception; }

    /** Ricarica indice fresco, applica, scrive: niente sovrascritture cieche. */
    private synchronized void mutate(Mutazione m) throws Exception {
        loadIndex();
        List<Object> items = Json.arr(index.get("items"));
        m.applica(items);
        index.put("items", items);
        writeIndex();
    }

    public Map<String, Object> nuovaCartella(String nomeCartella, String genitore) throws Exception {
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", nid()); item.put("tipo", "cartella"); item.put("nome", nomeCartella);
        item.put("genitore", genitore); item.put("owner", username); item.put("creato_il", nowIso());
        mutate(items -> items.add(normalizeItem(item)));
        return item;
    }

    public void rinomina(String id, String nuovoNome) throws Exception {
        mutate(items -> {
            for (Object o : items) {
                Map<String, Object> it = Json.obj(o);
                if (id.equals(it.get("id")) && username.equals(it.get("owner"))) {
                    it.put("nome", nuovoNome);
                    it.put("rinominato_il", nowIso());
                }
            }
        });
    }

    public void setPreferito(String id, boolean fav) throws Exception {
        mutate(items -> {
            for (Object o : items) {
                Map<String, Object> it = Json.obj(o);
                if (id.equals(it.get("id")) && username.equals(it.get("owner"))) it.put("preferito", fav);
            }
        });
    }

    private List<String> discendenti(List<Object> items, String id) {
        List<String> out = new ArrayList<>();
        List<String> queue = new ArrayList<>();
        queue.add(id);
        while (!queue.isEmpty()) {
            String cur = queue.remove(0);
            for (Object o : items) {
                Map<String, Object> it = Json.obj(o);
                if (cur.equals(it.get("genitore")) && !out.contains(Json.str(it.get("id")))) {
                    out.add(Json.str(it.get("id")));
                    queue.add(Json.str(it.get("id")));
                }
            }
        }
        return out;
    }

    public void cestina(String id) throws Exception {
        mutate(items -> {
            List<String> gruppo = new ArrayList<>();
            gruppo.add(id);
            gruppo.addAll(discendenti(items, id));
            for (Object o : items) {
                Map<String, Object> it = Json.obj(o);
                if (gruppo.contains(Json.str(it.get("id"))) && username.equals(it.get("owner"))) {
                    it.put("genitore_originale", it.get("genitore"));
                    it.put("cestinato", true);
                    it.put("cestinato_il", nowIso());
                }
            }
        });
    }

    public void ripristina(String id) throws Exception {
        mutate(items -> {
            List<String> gruppo = new ArrayList<>();
            gruppo.add(id);
            gruppo.addAll(discendenti(items, id));
            for (Object o : items) {
                Map<String, Object> it = Json.obj(o);
                if (gruppo.contains(Json.str(it.get("id"))) && username.equals(it.get("owner"))) {
                    it.put("cestinato", false);
                    it.put("cestinato_il", null);
                }
            }
        });
    }

    /** Eliminazione definitiva: rimuove dall'indice e cancella i messaggi Telegram. */
    public void eliminaDefinitivo(String id) throws Exception {
        final List<Long> messaggi = new ArrayList<>();
        mutate(items -> {
            List<String> gruppo = new ArrayList<>();
            gruppo.add(id);
            gruppo.addAll(discendenti(items, id));
            items.removeIf(o -> {
                Map<String, Object> it = Json.obj(o);
                boolean del = gruppo.contains(Json.str(it.get("id"))) && username.equals(it.get("owner"));
                if (del && Json.lng(it.get("messageId")) > 0) messaggi.add(Json.lng(it.get("messageId")));
                return del;
            });
        });
        for (long mid : messaggi) {
            try { Tg.method("deleteMessage", Tg.params("chat_id", Tg.chatId, "message_id", String.valueOf(mid))); }
            catch (Exception ignored) {}
        }
    }

    public Map<String, Object> upload(byte[] plain, String nomeFile, String mime, String genitore,
                                      boolean maxPrivacy, Tg.Progress progress) throws Exception {
        if (!loggedIn()) throw new Exception("Accedi prima a Nexiquar Drive");
        if (plain.length > MAX_UPLOAD) throw new Exception(nomeFile + ": massimo 50 MB");
        byte[] encrypted = Crypto.encryptNexqenc(plain, masterRaw, companySpki, maxPrivacy);
        String nomeServer = "nexqenc_" + Long.toString(System.currentTimeMillis(), 36)
            + "_" + Long.toString((long) (Math.random() * 2176782336L), 36) + ".nexqenc";
        Map<String, Object> msg = Tg.uploadDocument(encrypted, nomeServer, "Nexiquar Cloud Drive", progress);
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", nid()); item.put("tipo", "file"); item.put("nome", nomeFile);
        item.put("file", Json.str(Json.obj(msg.get("document")).get("file_id")));
        item.put("messageId", (double) Json.lng(msg.get("message_id")));
        item.put("genitore", genitore); item.put("owner", username);
        item.put("size", (double) plain.length);
        item.put("mime", mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
        item.put("caricato_da", username); item.put("upload_at", nowIso());
        item.put("encrypted", true); item.put("enc", true); item.put("encFormat", Crypto.ENC_FORMAT);
        item.put("maxPrivacy", maxPrivacy); item.put("encryptedSize", (double) encrypted.length);
        item.put("preferito", false); item.put("cestinato", false);
        item.put("cestinato_il", null); item.put("genitore_originale", null);
        mutate(items -> items.add(normalizeItem(item)));
        return item;
    }

    public byte[] download(Map<String, Object> item, Tg.Progress progress) throws Exception {
        if (!loggedIn()) throw new Exception("Accedi prima a Nexiquar Drive");
        String fileId = Json.str(item.get("file"), Json.str(item.get("fileId")));
        if (fileId == null) throw new Exception("File non disponibile");
        byte[] bytes = Tg.downloadFile(fileId, MAX_DOWNLOAD, progress);
        if (Crypto.isNexqenc(bytes)) return Crypto.decryptNexqenc(bytes, masterRaw);
        boolean enc = item.containsKey("encrypted") ? Json.bool(item.get("encrypted")) : Json.bool(item.get("enc"));
        if (enc) return Crypto.decryptLegacy(bytes, masterRaw);
        return bytes;
    }
}
