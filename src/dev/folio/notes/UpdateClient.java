package dev.folio.notes;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/** Checks the Vercel OTA endpoint and downloads the next APK. */
public final class UpdateClient {
    public static final String DEFAULT_ENDPOINT = "https://folio-dev-notes.vercel.app/api/update";

    public static class UpdateInfo {
        public int versionCode;
        public String versionName = "";
        public int minSdk = 24;
        public String apkUrl = "";
        public String sha256 = "";
        public long size = 0;
        public String notes = "";
    }

    public interface CheckCallback {
        void done(boolean ok, UpdateInfo info, String error);
    }

    public interface DownloadCallback {
        void progress(int percent, long bytes, long total);
        void done(boolean ok, String error);
    }

    private UpdateClient() {}

    public static void check(final String endpoint, final int currentVersion, final CheckCallback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                UpdateInfo info = null;
                String error = null;
                HttpURLConnection connection = null;
                try {
                    String separator = endpoint.contains("?") ? "&" : "?";
                    String url = endpoint + separator + "current=" + currentVersion + "&platform=android";
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(25000);
                    connection.setRequestMethod("GET");
                    connection.setRequestProperty("Accept", "application/json");
                    connection.setRequestProperty("User-Agent", "FolioNotes/" + AppInfo.VERSION_NAME + " (Android)");
                    int code = connection.getResponseCode();
                    InputStream in = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
                    String body = in == null ? "" : readStream(in);
                    if (code < 200 || code >= 300) throw new IllegalStateException("Server returned HTTP " + code);
                    JSONObject root = new JSONObject(body);
                    info = new UpdateInfo();
                    info.versionCode = root.optInt("versionCode", 0);
                    info.versionName = root.optString("versionName", "");
                    info.minSdk = root.optInt("minSdk", 24);
                    info.apkUrl = root.optString("apkUrl", "");
                    info.sha256 = root.optString("sha256", "");
                    info.size = root.optLong("size", 0);
                    info.notes = root.optString("notes", "");
                    ok = info.versionCode > 0 && !info.apkUrl.isEmpty();
                    if (!ok) error = "Update server reply is missing versionCode or apkUrl";
                } catch (Exception e) {
                    error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                } finally {
                    if (connection != null) connection.disconnect();
                }
                final boolean finalOk = ok;
                final UpdateInfo finalInfo = info;
                final String finalError = error;
                main.post(new Runnable() {
                    @Override public void run() { callback.done(finalOk, finalInfo, finalError); }
                });
            }
        }, "folio-update-check").start();
    }

    public static void download(final String apkUrl, final File directory, final String name,
                                final String expectedSha256, final DownloadCallback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                String error = null;
                HttpURLConnection connection = null;
                try {
                    if (!directory.exists()) directory.mkdirs();
                    File target = new File(directory, name);
                    File temp = new File(directory, name + ".tmp");
                    if (temp.exists()) temp.delete();
                    connection = (HttpURLConnection) new URL(apkUrl).openConnection();
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(120000);
                    connection.setRequestMethod("GET");
                    connection.setRequestProperty("User-Agent", "FolioNotes/" + AppInfo.VERSION_NAME + " (Android)");
                    connection.setInstanceFollowRedirects(true);
                    int code = connection.getResponseCode();
                    if (code < 200 || code >= 300) throw new IllegalStateException("Download failed with HTTP " + code);
                    long total = connection.getContentLengthLong();
                    InputStream in = connection.getInputStream();
                    FileOutputStream out = new FileOutputStream(temp);
                    MessageDigest digest = MessageDigest.getInstance("SHA-256");
                    byte[] buffer = new byte[16384];
                    long written = 0;
                    int lastPercent = -1;
                    int read;
                    try {
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                            written += read;
                            int percent = total > 0 ? (int) (written * 100 / total) : -1;
                            if (percent != lastPercent) {
                                lastPercent = percent;
                                final int p = percent;
                                final long w = written;
                                final long t = total;
                                main.post(new Runnable() {
                                    @Override public void run() { callback.progress(p, w, t); }
                                });
                            }
                        }
                    } finally {
                        out.close();
                        in.close();
                    }
                    if (expectedSha256 != null && !expectedSha256.trim().isEmpty()
                            && !"placeholder".equalsIgnoreCase(expectedSha256.trim())) {
                        StringBuilder hex = new StringBuilder();
                        for (byte b : digest.digest()) hex.append(String.format(Locale.US, "%02x", b));
                        if (!hex.toString().equalsIgnoreCase(expectedSha256.trim()))
                            throw new IllegalStateException("Checksum mismatch — download was discarded");
                    }
                    if (target.exists()) target.delete();
                    if (!temp.renameTo(target)) throw new IllegalStateException("Couldn't store update file");
                    ok = true;
                } catch (Exception e) {
                    error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                } finally {
                    if (connection != null) connection.disconnect();
                }
                final boolean finalOk = ok;
                final String finalError = error;
                main.post(new Runnable() {
                    @Override public void run() { callback.done(finalOk, finalError); }
                });
            }
        }, "folio-update-download").start();
    }

    private static String readStream(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }
}
