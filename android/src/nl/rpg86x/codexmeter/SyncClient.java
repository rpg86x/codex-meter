package nl.rpg86x.codexmeter;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/** Interoperable receiver for the existing sync.cjs v1 protocol using platform AES-GCM. */
public final class SyncClient {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final java.util.Base64.Encoder ENCODER = java.util.Base64.getUrlEncoder().withoutPadding();
    public static JSONObject parseCode(String input) throws Exception {
        String text = input.trim();
        if (text.length() > 600 || !text.startsWith("CM1.")) throw new IOException("invalid_code");
        JSONObject value = new JSONObject(new String(java.util.Base64.getUrlDecoder().decode(text.substring(4)), StandardCharsets.UTF_8));
        String host = value.getString("host"), key = value.getString("key");
        if (!host.matches("\\d{1,3}(\\.\\d{1,3}){3}") || value.getInt("port") != 43127
                || !key.matches("[A-Za-z0-9_-]{43}") || java.util.Base64.getUrlDecoder().decode(key).length != 32) throw new IOException("invalid_code");
        for (String part : host.split("\\.")) if (Integer.parseInt(part) > 255) throw new IOException("invalid_code");
        return new JSONObject().put("host", host).put("port", 43127).put("key", key);
    }
    private static String seal(String key, JSONObject value) throws Exception {
        byte[] iv = new byte[12]; RANDOM.nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(java.util.Base64.getUrlDecoder().decode(key), "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD("codex-meter-sync-v1:request".getBytes(StandardCharsets.UTF_8));
        byte[] encrypted = cipher.doFinal(value.toString().getBytes(StandardCharsets.UTF_8));
        byte[] envelope = new byte[12 + encrypted.length];
        System.arraycopy(iv, 0, envelope, 0, 12);
        System.arraycopy(encrypted, encrypted.length - 16, envelope, 12, 16);
        System.arraycopy(encrypted, 0, envelope, 28, encrypted.length - 16);
        return ENCODER.encodeToString(envelope);
    }
    private static JSONObject open(String key, String text) throws Exception {
        byte[] envelope = java.util.Base64.getUrlDecoder().decode(text);
        if (envelope.length < 28) throw new IOException("invalid_response");
        byte[] encrypted = new byte[envelope.length - 12];
        System.arraycopy(envelope, 28, encrypted, 0, envelope.length - 28);
        System.arraycopy(envelope, 12, encrypted, envelope.length - 28, 16);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(java.util.Base64.getUrlDecoder().decode(key), "AES"), new GCMParameterSpec(128, Arrays.copyOf(envelope, 12)));
        cipher.updateAAD("codex-meter-sync-v1:response".getBytes(StandardCharsets.UTF_8));
        return new JSONObject(new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8));
    }
    public static JSONObject read(JSONObject config) throws Exception {
        byte[] random = new byte[24]; RANDOM.nextBytes(random);
        String id = ENCODER.encodeToString(random);
        String body = seal(config.getString("key"), new JSONObject().put("id", id).put("at", System.currentTimeMillis()));
        HttpURLConnection connection = (HttpURLConnection)new URL("http", config.getString("host"), 43127, "/sync").openConnection();
        connection.setConnectTimeout(8000); connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(false); connection.setRequestMethod("POST");
        connection.setRequestProperty("Content-Type", "text/plain"); connection.setUseCaches(false);
        connection.setDoOutput(true); byte[] bytes = body.getBytes(StandardCharsets.UTF_8); connection.setFixedLengthStreamingMode(bytes.length);
        try {
            try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            if (connection.getResponseCode() != 200) throw new IOException("sync_unavailable");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[4096]; int n;
                while ((n = in.read(buffer)) != -1) { if (out.size() + n > 262144) throw new IOException("response_too_large"); out.write(buffer, 0, n); }
            }
            JSONObject reply = open(config.getString("key"), new String(out.toByteArray(), StandardCharsets.UTF_8));
            JSONObject state = reply.getJSONObject("state");
            if (!id.equals(reply.getString("id")) || !state.has("data") || !state.has("updated")) throw new IOException("invalid_response");
            return state;
        } finally { connection.disconnect(); }
    }
}
