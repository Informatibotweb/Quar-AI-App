package app.nexiquar.drive.core;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/** Cifratura identica a drive.html: PBKDF2-HMAC-SHA256, AES-256-GCM nexqenc-v1. */
public final class Crypto {
    public static final int KDF_ITERATIONS = 310000;
    public static final String ENC_FORMAT = "nexqenc-v1";
    public static final String KEY_VERIFIER_MESSAGE = "nexiquar-user-key-verifier-v1";
    public static final String COMPANY_PUBLIC_KEY_SPKI =
        "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEAsU+gwkuPgnNGRrOQQ1DeufyAQ5AF7y5Wqhg/cy83kxZj5NUVHhEUJee5cjxkPUKD6AmBharx4YBc+qlBs8LXc8po0YnOLcg/rEo3zIsQgkVMhfMbUz2bMcQGLLvG1bRLn8EY7K+S6J8yoDCZNBlPCAygYl284Fvf2C/vEx4cnaWQehNB+UQ4snTn+HtwSMDD1GY2dURxtQZ/xP9pljyciRER1v0S6YSatEkohfMkQyfA3U/yCotGh5i8XNADiDm5JhBip2nJQ2O66fnllTmTpjfxMd5QiuCzQ2yl/zwQiTxYXw+sMR/89cUoNJ4DOSSTrgXxIi468J+j4LCaZaAyI3jVL+4ozDRmHhdr8Voni8ZVdpbzT106RmIJeUAZUqUXO6Ck4Cr6Vh+kxCjJ1k6sV5y5AnfAQtu/JlMoHaz//Yqcjn0TuuBjYLbGUj8jATNkUWaRIuZtf0v6axuKFMCBDlAwyzm7bGwqVliZw+O4q0kFikcv2qKurVBr6ig5yilDAgMBAAE=";
    private static final byte[] MAGIC = "NEXQENC1".getBytes(StandardCharsets.US_ASCII);
    private static final SecureRandom RNG = new SecureRandom();

    private Crypto() {}

    public static byte[] random(int n) { byte[] b = new byte[n]; RNG.nextBytes(b); return b; }
    public static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }
    public static byte[] unb64(String s) { return Base64.getDecoder().decode(s == null ? "" : s); }

    public static String sha256Hex(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder b = new StringBuilder();
        for (byte x : d) b.append(String.format("%02x", x));
        return b.toString();
    }

    public static boolean costanteUguale(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) diff |= a.charAt(i) ^ b.charAt(i);
        return diff == 0;
    }

    /** WebCrypto PBKDF2: materiale = password + "\0" + userId (byte UTF-8). */
    public static byte[] deriveRawKey(String password, String userId, byte[] salt, int iterations) throws Exception {
        char[] material = (password + "\u0000" + userId).toCharArray();
        // PBEKeySpec codifica i char in byte bassi: per materiale ASCII coincide con UTF-8.
        // Per password non-ASCII usiamo PBKDF2 manuale su byte UTF-8.
        byte[] matBytes = (password + "\u0000" + userId).getBytes(StandardCharsets.UTF_8);
        boolean ascii = true;
        for (byte x : matBytes) if (x < 0) { ascii = false; break; }
        if (ascii) {
            PBEKeySpec spec = new PBEKeySpec(material, salt, iterations, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        }
        return pbkdf2(matBytes, salt, iterations, 32);
    }

    static byte[] pbkdf2(byte[] password, byte[] salt, int iterations, int dkLen) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password, "HmacSHA256"));
        byte[] out = new byte[dkLen];
        int blocks = (dkLen + 31) / 32;
        for (int block = 1; block <= blocks; block++) {
            mac.update(salt);
            mac.update(new byte[]{(byte) (block >>> 24), (byte) (block >>> 16), (byte) (block >>> 8), (byte) block});
            byte[] u = mac.doFinal();
            byte[] t = u.clone();
            for (int i = 1; i < iterations; i++) {
                u = mac.doFinal(u);
                for (int j = 0; j < 32; j++) t[j] ^= u[j];
            }
            System.arraycopy(t, 0, out, (block - 1) * 32, Math.min(32, dkLen - (block - 1) * 32));
        }
        return out;
    }

    public static String verifier(byte[] rawKey) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(rawKey, "HmacSHA256"));
        return b64(mac.doFinal(KEY_VERIFIER_MESSAGE.getBytes(StandardCharsets.UTF_8)));
    }

    public static Map<String, Object> creaCryptoMeta(String password, String userId) throws Exception {
        byte[] salt = random(16);
        byte[] raw = deriveRawKey(password, userId, salt, KDF_ITERATIONS);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("v", 1.0);
        meta.put("userSalt", b64(salt));
        meta.put("verifier", verifier(raw));
        Map<String, Object> kdf = new LinkedHashMap<>();
        kdf.put("name", "PBKDF2"); kdf.put("hash", "SHA-256"); kdf.put("iterations", (double) KDF_ITERATIONS);
        meta.put("kdf", kdf);
        meta.put("companyPublicKey", COMPANY_PUBLIC_KEY_SPKI);
        return meta;
    }

    public static byte[] aesGcmEncrypt(byte[] key, byte[] iv, byte[] plain) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return c.doFinal(plain);
    }

    public static byte[] aesGcmDecrypt(byte[] key, byte[] iv, byte[] cipher) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return c.doFinal(cipher);
    }

    private static byte[] companyWrap(byte[] fileKey, String spkiB64) {
        try {
            PublicKey pub = KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(unb64(spkiB64 == null ? COMPANY_PUBLIC_KEY_SPKI : spkiB64)));
            Cipher c = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
            c.init(Cipher.ENCRYPT_MODE, pub,
                new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
            return c.doFinal(fileKey);
        } catch (Exception e) { return null; }
    }

    /** Formato nexqenc-v1 identico al sito. masterRaw = chiave utente/master. */
    public static byte[] encryptNexqenc(byte[] plain, byte[] masterRaw, String companySpki, boolean maxPrivacy) throws Exception {
        byte[] fileKey = random(32);
        byte[] nonce = random(12);
        byte[] userIv = random(12);
        byte[] encrypted = aesGcmEncrypt(fileKey, nonce, plain);
        byte[] userWrapped = aesGcmEncrypt(masterRaw, userIv, fileKey);
        byte[] companyWrapped = maxPrivacy ? null : companyWrap(fileKey, companySpki);
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("v", 1.0);
        header.put("format", ENC_FORMAT);
        header.put("nonce", b64(nonce));
        header.put("userIv", b64(userIv));
        header.put("userWrappedKey", b64(userWrapped));
        header.put("companyWrappedKey", companyWrapped == null ? null : b64(companyWrapped));
        byte[] headerBytes = Json.compact(header).getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[MAGIC.length + 4 + headerBytes.length + encrypted.length];
        System.arraycopy(MAGIC, 0, out, 0, MAGIC.length);
        int hl = headerBytes.length;
        out[8] = (byte) (hl >>> 24); out[9] = (byte) (hl >>> 16); out[10] = (byte) (hl >>> 8); out[11] = (byte) hl;
        System.arraycopy(headerBytes, 0, out, 12, hl);
        System.arraycopy(encrypted, 0, out, 12 + hl, encrypted.length);
        return out;
    }

    public static boolean isNexqenc(byte[] b) {
        if (b == null || b.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (b[i] != MAGIC[i]) return false;
        return true;
    }

    public static byte[] decryptNexqenc(byte[] bytes, byte[] masterRaw) throws Exception {
        if (bytes.length < 12) throw new IllegalArgumentException("File cifrato non valido");
        int hl = ((bytes[8] & 255) << 24) | ((bytes[9] & 255) << 16) | ((bytes[10] & 255) << 8) | (bytes[11] & 255);
        int start = 12 + hl;
        if (hl < 0 || start > bytes.length) throw new IllegalArgumentException("Header cifrato non valido");
        Map<String, Object> header = Json.obj(Json.parse(new String(bytes, 12, hl, StandardCharsets.UTF_8)));
        byte[] fileKey = aesGcmDecrypt(masterRaw, unb64(Json.str(header.get("userIv"))),
            unb64(Json.str(header.get("userWrappedKey"))));
        byte[] payload = new byte[bytes.length - start];
        System.arraycopy(bytes, start, payload, 0, payload.length);
        return aesGcmDecrypt(fileKey, unb64(Json.str(header.get("nonce"))), payload);
    }

    /** Vecchio formato: iv(12) + AES-GCM(headerLen BE32 + meta JSON + dati), chiave = masterRaw. */
    public static byte[] decryptLegacy(byte[] bytes, byte[] masterRaw) throws Exception {
        if (bytes.length < 28) throw new IllegalArgumentException("File corrotto o troppo piccolo");
        byte[] iv = new byte[12];
        System.arraycopy(bytes, 0, iv, 0, 12);
        byte[] cipher = new byte[bytes.length - 12];
        System.arraycopy(bytes, 12, cipher, 0, cipher.length);
        byte[] plain = aesGcmDecrypt(masterRaw, iv, cipher);
        int headerLen = ((plain[0] & 255) << 24) | ((plain[1] & 255) << 16) | ((plain[2] & 255) << 8) | (plain[3] & 255);
        if (headerLen < 2 || headerLen > 4096 || 4 + headerLen > plain.length)
            throw new IllegalArgumentException("Intestazione non valida");
        byte[] data = new byte[plain.length - 4 - headerLen];
        System.arraycopy(plain, 4 + headerLen, data, 0, data.length);
        return data;
    }
}
