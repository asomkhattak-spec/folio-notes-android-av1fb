package dev.folio.notes;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Stores API keys encrypted with an AES-256-GCM key held by Android Keystore.
 * The encrypted blob lives in the app's private files directory and is saved
 * atomically (temp file + rename).
 */
public class ApiKeyStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "folio_api_keys_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private final File directory;
    private final File file;
    private final File temp;
    private final List<ApiKey> keys = new ArrayList<>();
    private String error = null;

    public ApiKeyStore(Context context) {
        directory = context.getFilesDir();
        file = new File(directory, "api_keys.json");
        temp = new File(directory, "api_keys.json.tmp");
        load();
    }

    public String getError() {
        return error;
    }

    public List<ApiKey> getKeys() {
        return keys;
    }

    public ApiKey find(String id) {
        if (id == null) return null;
        for (ApiKey key : keys) if (id.equals(key.id)) return key;
        return null;
    }

    public ApiKey add(String label, String provider, String keyValue, String baseUrl, String model) {
        ApiKey item = ApiKey.createNew();
        item.label = label;
        item.provider = provider;
        item.key = keyValue;
        item.baseUrl = baseUrl;
        item.model = model;
        keys.add(0, item);
        return item;
    }

    public void sort() {
        Collections.sort(keys, new Comparator<ApiKey>() {
            @Override public int compare(ApiKey a, ApiKey b) {
                if (a.createdAt != b.createdAt) return a.createdAt > b.createdAt ? -1 : 1;
                return a.id.compareTo(b.id);
            }
        });
    }

    public void delete(String id) {
        ApiKey key = find(id);
        if (key != null) keys.remove(key);
    }

    public void reload() {
        keys.clear();
        error = null;
        load();
    }

    private void load() {
        if (!file.exists()) return;
        try {
            byte[] data = readFile(file);
            JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray array = root.optJSONArray("keys");
            if (array == null) return;
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                ApiKey item = new ApiKey();
                item.id = object.optString("id", "");
                item.label = object.optString("label", "");
                item.provider = object.optString("provider", "openai");
                item.baseUrl = object.optString("baseUrl", "");
                item.model = object.optString("model", "");
                item.createdAt = object.optLong("createdAt", 0);
                item.lastStatus = object.optString("lastStatus", "");
                item.lastMessage = object.optString("lastMessage", "");
                item.lastTestedAt = object.optLong("lastTestedAt", 0);
                String encrypted = object.optString("encryptedKey", "");
                try {
                    item.key = decrypt(encrypted);
                } catch (Exception e) {
                    item.key = "";
                    item.lastStatus = "error";
                    item.lastMessage = "Couldn't decrypt saved key: " + e.getMessage();
                }
                if (!item.id.isEmpty()) keys.add(item);
            }
            sort();
            error = null;
        } catch (Exception e) {
            keys.clear();
            error = "Couldn't read saved keys: " + e.getMessage();
        }
    }

    public boolean saveNow() {
        try {
            if (!directory.exists()) directory.mkdirs();
            JSONObject root = new JSONObject();
            root.put("version", 1);
            JSONArray array = new JSONArray();
            for (ApiKey item : keys) {
                JSONObject object = new JSONObject();
                object.put("id", item.id);
                object.put("label", item.label);
                object.put("provider", item.provider);
                object.put("baseUrl", item.baseUrl);
                object.put("model", item.model);
                object.put("createdAt", item.createdAt);
                object.put("lastStatus", item.lastStatus);
                object.put("lastMessage", item.lastMessage);
                object.put("lastTestedAt", item.lastTestedAt);
                object.put("encryptedKey", encrypt(item.key));
                array.put(object);
            }
            root.put("keys", array);
            byte[] payload = root.toString(2).getBytes(StandardCharsets.UTF_8);
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(payload);
                out.getFD().sync();
            } finally {
                out.close();
            }
            if (!temp.renameTo(file)) {
                if (file.exists()) file.delete();
                if (!temp.renameTo(file)) {
                    copyFile(temp, file);
                    temp.delete();
                }
            }
            error = null;
            return true;
        } catch (Exception e) {
            error = "Couldn't save keys: " + e.getMessage();
            return false;
        }
    }

    private SecretKey secretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
        keyStore.load(null);
        if (!keyStore.containsAlias(ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();
            generator.init(spec);
            generator.generateKey();
        }
        return (SecretKey) keyStore.getKey(ALIAS, null);
    }

    private String encrypt(String plaintext) throws Exception {
        if (plaintext == null) plaintext = "";
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey());
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] combined = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private String decrypt(String encoded) throws Exception {
        if (encoded == null || encoded.isEmpty()) return "";
        byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
        if (combined.length < 13) return "";
        byte[] iv = new byte[12];
        System.arraycopy(combined, 0, iv, 0, 12);
        byte[] ciphertext = new byte[combined.length - 12];
        System.arraycopy(combined, 12, ciphertext, 0, ciphertext.length);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    private static byte[] readFile(File source) throws Exception {
        FileInputStream in = new FileInputStream(source);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void copyFile(File source, File target) throws Exception {
        FileInputStream in = new FileInputStream(source);
        try {
            FileOutputStream out = new FileOutputStream(target);
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }
}
