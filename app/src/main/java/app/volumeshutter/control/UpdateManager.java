package app.volumeshutter.control;

import android.content.Context;
import android.os.Build;
import android.os.Handler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

public final class UpdateManager {
    private static final String API = "https://api.github.com/repos/2denver79-prog/android_volume-shutter/releases/latest";
    private static final String ASSET_PREFIX = "https://github.com/2denver79-prog/android_volume-shutter/releases/download/";
    private static final String APK = "VolumeShutter.apk";
    private static final String SUMS = "SHA256SUMS.txt";
    private static final long MAX_APK = 60L * 1024L * 1024L;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "volume-shutter-updater");
        t.setDaemon(true);
        return t;
    });

    private UpdateManager() {}

    public interface CheckCallback { void onComplete(UpdateInfo update, String error); }
    public interface DownloadCallback { void onComplete(File apk, String error); }

    public static final class UpdateInfo {
        public final String versionName;
        public final String releaseNotes;
        private final String apkUrl;
        private final String sumsUrl;
        private UpdateInfo(String version, String notes, String apk, String sums) {
            versionName = version; releaseNotes = notes; apkUrl = apk; sumsUrl = sums;
        }
    }

    public static void checkForUpdate(Context context, CheckCallback callback) {
        EXECUTOR.execute(() -> {
            UpdateInfo found = null;
            String error = null;
            try {
                JSONObject release = json(API);
                if (release.optBoolean("draft", true) || release.optBoolean("prerelease", true))
                    throw new Exception("Последний выпуск не является стабильным.");
                String version = cleanVersion(release.optString("tag_name", ""));
                if (compare(version, cleanVersion(BuildConfig.VERSION_NAME)) > 0) {
                    JSONArray assets = release.optJSONArray("assets");
                    String apk = asset(assets, APK);
                    String sums = asset(assets, SUMS);
                    if (apk == null || sums == null || !apk.startsWith(ASSET_PREFIX) || !sums.startsWith(ASSET_PREFIX))
                        throw new Exception("В выпуске отсутствуют нужные файлы или адреса не соответствуют репозиторию.");
                    String notes = release.optString("body", "").trim();
                    if (notes.length() > 3000) notes = notes.substring(0, 3000) + "…";
                    found = new UpdateInfo(version, notes, apk, sums);
                }
            } catch (Exception e) { error = safe(e); }
            UpdateInfo result = found;
            String failure = error;
            new Handler(context.getMainLooper()).post(() -> callback.onComplete(result, failure));
        });
    }

    public static void downloadAndVerify(Context context, UpdateInfo update, DownloadCallback callback) {
        EXECUTOR.execute(() -> {
            File result = null;
            String error = null;
            try {
                String expected = expectedHash(text(update.sumsUrl, 65536));
                File dir = new File(context.getCacheDir(), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Не удалось создать временную папку обновления.");
                File part = new File(dir, APK + ".part");
                File complete = new File(dir, APK);
                if (part.exists() && !part.delete()) throw new Exception("Не удалось очистить предыдущую загрузку.");
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                long total = 0;
                HttpsURLConnection c = connect(update.apkUrl, true);
                try {
                    int status = c.getResponseCode();
                    checkDownloadHost(c);
                    if (status != 200) throw new Exception("GitHub вернул ошибку HTTP " + status + ".");
                    if (c.getContentLengthLong() > MAX_APK) throw new Exception("APK превышает допустимый размер.");
                    try (InputStream in = new BufferedInputStream(c.getInputStream());
                         FileOutputStream out = new FileOutputStream(part)) {
                        byte[] buffer = new byte[16384];
                        int count;
                        while ((count = in.read(buffer)) != -1) {
                            total += count;
                            if (total > MAX_APK) throw new Exception("APK превышает допустимый размер.");
                            digest.update(buffer, 0, count);
                            out.write(buffer, 0, count);
                        }
                        out.getFD().sync();
                    }
                } finally { c.disconnect(); }
                if (total == 0) throw new Exception("GitHub вернул пустой APK.");
                String actual = hex(digest.digest());
                if (!MessageDigest.isEqual(expected.getBytes("US-ASCII"), actual.getBytes("US-ASCII")))
                    throw new Exception("Контрольная сумма APK не совпала. Установка отменена.");
                if (complete.exists() && !complete.delete()) throw new Exception("Не удалось заменить старый APK.");
                if (!part.renameTo(complete)) throw new Exception("Не удалось сохранить загруженный APK.");
                result = complete;
            } catch (Exception e) { error = safe(e); }
            File apk = result;
            String failure = error;
            new Handler(context.getMainLooper()).post(() -> callback.onComplete(apk, failure));
        });
    }

    private static JSONObject json(String address) throws Exception {
        HttpsURLConnection c = connect(address, false);
        try {
            int status = c.getResponseCode();
            if (status == 404) throw new Exception("Пока нет опубликованных выпусков приложения.");
            if (status != 200) throw new Exception("GitHub вернул ошибку HTTP " + status + ".");
            return new JSONObject(new String(read(c.getInputStream(), 1024 * 1024), java.nio.charset.StandardCharsets.UTF_8));
        } finally { c.disconnect(); }
    }

    private static String text(String address, int max) throws Exception {
        HttpsURLConnection c = connect(address, true);
        try {
            int status = c.getResponseCode();
            checkDownloadHost(c);
            if (status != 200) throw new Exception("Не удалось получить контрольные суммы (HTTP " + status + ").");
            return new String(read(c.getInputStream(), max), java.nio.charset.StandardCharsets.UTF_8);
        } finally { c.disconnect(); }
    }

    private static HttpsURLConnection connect(String address, boolean redirects) throws Exception {
        if (address == null || !address.startsWith("https://")) throw new Exception("Разрешены только HTTPS-соединения.");
        HttpsURLConnection c = (HttpsURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(redirects);
        c.setRequestProperty("User-Agent", "VolumeShutter-Android-Updater");
        c.setRequestProperty("Accept", "application/vnd.github+json");
        return c;
    }

    private static void checkDownloadHost(HttpsURLConnection c) throws Exception {
        String host = c.getURL().getHost().toLowerCase(Locale.ROOT);
        if (!"github.com".equals(host) && !host.endsWith(".githubusercontent.com"))
            throw new Exception("Загрузка с неизвестного сервера заблокирована.");
    }

    private static byte[] read(InputStream in, int limit) throws Exception {
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0, n;
            while ((n = input.read(buffer)) != -1) {
                total += n;
                if (total > limit) throw new Exception("Ответ GitHub превышает допустимый размер.");
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static String asset(JSONArray assets, String name) {
        if (assets == null) return null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject item = assets.optJSONObject(i);
            if (item != null && name.equals(item.optString("name"))) return item.optString("browser_download_url", null);
        }
        return null;
    }

    private static String expectedHash(String content) throws Exception {
        Matcher m = Pattern.compile("(?im)^\\s*([0-9a-f]{64})\\s+\\*?" + Pattern.quote(APK) + "\\s*$").matcher(content);
        if (!m.find()) throw new Exception("В файле выпуска нет SHA-256 для APK.");
        return m.group(1).toLowerCase(Locale.ROOT);
    }

    private static String cleanVersion(String value) throws Exception {
        String v = value == null ? "" : value.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        if (!v.matches("[1-9][0-9]*\\.(0|[1-9]|[1-9][0-9])")) throw new Exception("Неверный номер версии в выпуске GitHub.");
        return v;
    }

    private static int compare(String left, String right) {
        String[] a = left.split("\\."), b = right.split("\\.");
        int major = Integer.compare(Integer.parseInt(a[0]), Integer.parseInt(b[0]));
        return major != 0 ? major : Integer.compare(Integer.parseInt(a[1]), Integer.parseInt(b[1]));
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return out.toString();
    }

    private static String safe(Exception e) {
        return e.getMessage() == null || e.getMessage().trim().isEmpty()
                ? "Не удалось выполнить операцию обновления." : e.getMessage();
    }
}
