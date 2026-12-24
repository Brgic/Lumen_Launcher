package ch.lumen.launcher;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Backup-Datei: lesbarer Text mit einer Einstellung je Zeile oder, mit Passwort, verschlüsselt
 * (AES-256-GCM, Schlüssel per PBKDF2-HMAC-SHA256). Reines Java, ohne Android testbar.
 */
final class Backup {
    static final class BadFile extends Exception {
        BadFile(String m) {
            super(m);
        }
    }

    static final int MIN_PASSWORD = 8;
    private static final String PLAIN = "LUMEN-LAUNCHER-BACKUP 1", LOCKED = "LUMEN-LAUNCHER-BACKUP 1 VERSCHLUESSELT";
    private static final int ROUNDS = 600_000, SALT = 16, IV = 12;

    private Backup() {
    }

    static String write(Map<String, String> values) {
        StringBuilder sb = new StringBuilder(PLAIN).append('\n');
        for (Map.Entry<String, String> e : new TreeMap<>(values).entrySet()) {
            sb.append(e.getKey()).append('=').append(escape(e.getValue())).append('\n');
        }
        return sb.toString();
    }

    static Map<String, String> read(String text) throws BadFile {
        String[] lines = text.split("\r?\n");
        if (!lines[0].trim().equals(PLAIN)) throw new BadFile("Das ist kein Lumen-Backup");
        Map<String, String> out = new TreeMap<>();
        for (int i = 1; i < lines.length; i++) {
            int at = lines[i].indexOf('=');
            if (at > 0) out.put(lines[i].substring(0, at), unescape(lines[i].substring(at + 1)));
        }
        return out;
    }

    static boolean isLocked(String text) {
        return text.startsWith(LOCKED + "\n") || text.startsWith(LOCKED + "\r\n");
    }

    static String lock(String plain, char[] password) throws GeneralSecurityException {
        byte[] salt = new byte[SALT], iv = new byte[IV];
        SecureRandom r = new SecureRandom();
        r.nextBytes(salt);
        r.nextBytes(iv);
        byte[] secret = cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] all = ByteBuffer.allocate(SALT + IV + secret.length).put(salt).put(iv).put(secret).array();
        return LOCKED + "\n" + Base64.getMimeEncoder(76, new byte[]{'\n'}).encodeToString(all) + "\n";
    }

    static String unlock(String text, char[] password) throws BadFile {
        try {
            byte[] all = Base64.getMimeDecoder().decode(text.substring(text.indexOf('\n') + 1));
            if (all.length <= SALT + IV) throw new BadFile("Die Datei ist unvollständig");
            byte[] salt = new byte[SALT], iv = new byte[IV], secret = new byte[all.length - SALT - IV];
            ByteBuffer.wrap(all).get(salt).get(iv).get(secret);
            return new String(cipher(Cipher.DECRYPT_MODE, password, salt, iv).doFinal(secret), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new BadFile("Passwort falsch oder Datei beschädigt");
        }
    }

    private static Cipher cipher(int mode, char[] password, byte[] salt, byte[] iv) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ROUNDS, 256);
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(LOCKED.getBytes(StandardCharsets.UTF_8));
        return c;
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 == s.length()) {
                sb.append(c);
                continue;
            }
            char n = s.charAt(++i);
            sb.append(n == 'n' ? '\n' : n == 'r' ? '\r' : n == 't' ? '\t' : n);
        }
        return sb.toString();
    }
}
