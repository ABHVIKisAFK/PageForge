package com.pageforge.capture;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.database.Cursor;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class UpdateChecker {
    private static final String API = "https://api.github.com/repos/ABHVIKisAFK/PageForge/releases/latest";
    private static final String PREFS = "pageforge_updates";
    private static final String KEY_DOWNLOAD_ID = "download_id";
    private static final String KEY_PENDING_PATH = "pending_path";
    private UpdateChecker() {}

    public static void check(Activity activity, boolean manual) {
        long last = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last_check", 0L);
        if (!manual && System.currentTimeMillis() - last < 24L * 60L * 60L * 1000L) return;
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(API).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "PageForge-Android-Updater");
                if (connection.getResponseCode() != 200) throw new IllegalStateException("Release check returned HTTP " + connection.getResponseCode());
                java.io.InputStream input = connection.getInputStream();
                java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                input.close();
                JSONObject release = new JSONObject(output.toString("UTF-8"));
                String tag = release.optString("tag_name", "");
                String latest = tag.startsWith("v") ? tag.substring(1) : tag;
                String current = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
                String apkUrl = null;
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.optString("name", "");
                        if (name.matches("PageForge-[0-9]+\\.[0-9]+\\.[0-9]+(?:[-.][A-Za-z0-9.-]+)?\\.apk")) {
                            apkUrl = asset.optString("browser_download_url", null);
                            break;
                        }
                    }
                }
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("last_check", System.currentTimeMillis()).apply();
                if (apkUrl == null || compareVersions(latest, current) <= 0) {
                    if (manual) activity.runOnUiThread(() -> Toast.makeText(activity, "PageForge is up to date.", Toast.LENGTH_SHORT).show());
                    return;
                }
                final String download = apkUrl;
                activity.runOnUiThread(() -> showUpdate(activity, latest, download));
            } catch (Exception error) {
                if (manual) activity.runOnUiThread(() -> Toast.makeText(activity, "Could not check for updates. Try again later.", Toast.LENGTH_LONG).show());
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    private static int compareVersions(String left, String right) {
        String[] a = left.split("[.-]");
        String[] b = right.split("[.-]");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            String x = i < a.length ? a[i] : "0";
            String y = i < b.length ? b[i] : "0";
            int result;
            try { result = Integer.compare(Integer.parseInt(x), Integer.parseInt(y)); }
            catch (NumberFormatException ignored) { result = x.compareToIgnoreCase(y); }
            if (result != 0) return result;
        }
        return 0;
    }

    private static void showUpdate(Activity activity, String version, String url) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity)
            .setTitle("PageForge " + version + " is available")
            .setMessage("Download the official signed update? Android will ask you to confirm installation.")
            .setNegativeButton("Later", null)
            .setPositiveButton("Download", (dialog, which) -> download(activity, version, url))
            .show();
    }

    private static void download(Activity activity, String version, String url) {
        try {
            DownloadManager manager = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
            File destination = new File(activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "PageForge-" + version + ".apk");
            if (destination.exists()) destination.delete();
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle("PageForge " + version);
            request.setDescription("Downloading the official PageForge update");
            request.setMimeType("application/vnd.android.package-archive");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, destination.getName());
            long id = manager.enqueue(request);
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_DOWNLOAD_ID, id).putString("download_version", version).apply();
            Toast.makeText(activity, "Update downloading. Open PageForge when it finishes to install.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(activity, "Could not start the update download.", Toast.LENGTH_LONG).show();
        }
    }

    public static void resume(Activity activity) {
        android.content.SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String pending = prefs.getString(KEY_PENDING_PATH, null);
        if (pending != null) {
            File file = new File(pending);
            if (file.isFile()) {
                if (Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls()) {
                    install(activity, file);
                } else {
                    return;
                }
            } else prefs.edit().remove(KEY_PENDING_PATH).apply();
            return;
        }
        long id = prefs.getLong(KEY_DOWNLOAD_ID, -1L);
        if (id < 0) return;
        DownloadManager manager = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
        DownloadManager.Query query = new DownloadManager.Query().setFilterById(id);
        try (Cursor cursor = manager.query(query)) {
            if (cursor == null || !cursor.moveToFirst()) return;
            int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (status == DownloadManager.STATUS_FAILED) {
                prefs.edit().remove(KEY_DOWNLOAD_ID).apply();
                Toast.makeText(activity, "Update download failed. Try again.", Toast.LENGTH_LONG).show();
            } else if (status == DownloadManager.STATUS_SUCCESSFUL) {
                String path = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                Uri local = Uri.parse(path);
                File file = new File(local.getPath());
                prefs.edit().putString(KEY_PENDING_PATH, file.getAbsolutePath()).apply();
                if (Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls()) install(activity, file);
                else new AlertDialog.Builder(activity)
                    .setTitle("Allow PageForge updates")
                    .setMessage("Android requires permission to install updates downloaded by PageForge. Enable 'Allow from this source', then return to PageForge.")
                    .setNegativeButton("Later", null)
                    .setPositiveButton("Open settings", (d, w) -> activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.getPackageName()))))
                    .show();
            }
        } catch (Exception ignored) { }
    }

    private static void install(Activity activity, File apkFile) {
        try {
            PackageManager pm = activity.getPackageManager();
            PackageInfo installed;
            PackageInfo candidate;
            if (Build.VERSION.SDK_INT >= 28) {
                installed = pm.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                candidate = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
                String expectedVersion = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("download_version", "");
                if (candidate == null || !activity.getPackageName().equals(candidate.packageName) ||
                    !expectedVersion.equals(candidate.versionName) ||
                    candidate.getLongVersionCode() <= installed.getLongVersionCode() ||
                    candidate.signingInfo == null || installed.signingInfo == null ||
                    !sameSigners(installed.signingInfo.getApkContentsSigners(), candidate.signingInfo.getApkContentsSigners())) {
                    throw new SecurityException("The update package or signing identity did not match.");
                }
            } else throw new SecurityException("This Android version is not supported for verified updates.");
            DownloadManager manager = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
            long id = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DOWNLOAD_ID, -1L);
            Uri uri = id >= 0 ? manager.getUriForDownloadedFile(id) : null;
            if (uri == null) throw new IllegalStateException("Downloaded APK is unavailable.");
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PENDING_PATH).remove(KEY_DOWNLOAD_ID).apply();
        } catch (Exception error) {
            Toast.makeText(activity, "Update could not be installed: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static boolean sameSigners(android.content.pm.Signature[] installed, android.content.pm.Signature[] candidate) throws Exception {
        if (installed == null || candidate == null || installed.length != candidate.length) return false;
        List<String> a = new ArrayList<>();
        List<String> b = new ArrayList<>();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (android.content.pm.Signature signature : installed) a.add(hex(digest.digest(signature.toByteArray())));
        for (android.content.pm.Signature signature : candidate) b.add(hex(digest.digest(signature.toByteArray())));
        Collections.sort(a);
        Collections.sort(b);
        return a.equals(b);
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte value : bytes) out.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }
}
