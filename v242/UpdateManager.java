package br.com.wificonfig;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Window;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.URI;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.HttpsURLConnection;

/**
 * Manual updater for the permanently signed WiFi Config app.
 * Checks are read-only. Only the user's explicit actions may start a download
 * and a PackageInstaller session, which in turn requires Android confirmation.
 */
public final class UpdateManager {
    private UpdateManager() {}

    static final String APP_ID = "br.com.wificonfig.stable";
    static final String CERT_SHA256 = "b97d97e23a9feae50564da61796e381838e1a65ccfa535e2c5da2734a0109f1f";
    static final String FEED = "https://raw.githubusercontent.com/g7190373-star/Wifitest/wifi-updates/latest.json";
    static final String APK_PREFIX = "/g7190373-star/Wifitest/wifi-updates/releases/";
    static final long MAX_APK = 100L * 1024L * 1024L;
    static final int MAX_FEED = 64 * 1024;
    private static final String INSTALL_RESULT = APP_ID + ".UPDATE_INSTALL_RESULT";
    private static final String EXPECTED_SESSION = APP_ID + ".EXPECTED_UPDATE_SESSION";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newFixedThreadPool(2);
    private static final AtomicBoolean UPDATE_BUSY = new AtomicBoolean();
    private static volatile WeakReference<Activity> installActivity = new WeakReference<>(null);

    public static boolean isBusy() { return UPDATE_BUSY.get(); }

    public enum State { AVAILABLE, UP_TO_DATE, OFFLINE, ERROR }
    public interface CheckCallback { void onResult(CheckResult result); }

    public static final class CheckResult {
        public final State state;
        public final UpdateInfo update;
        public final String message;
        private CheckResult(State state, UpdateInfo update, String message) {
            this.state = state;
            this.update = update;
            this.message = message;
        }
    }

    public static final class UpdateInfo {
        public final long versionCode;
        public final long sizeBytes;
        public final String versionName;
        public final String notes;
        private final String apkUrl;
        private final String sha256;

        private UpdateInfo(long versionCode, String versionName, String apkUrl,
                           String sha256, long sizeBytes, String notes) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.sha256 = sha256;
            this.sizeBytes = sizeBytes;
            this.notes = notes;
        }
    }

    private static class UpdateException extends Exception {
        UpdateException(String message) { super(message); }
    }

    private static final class OfflineException extends UpdateException {
        OfflineException() { super("Sem uma conexão de internet validada. Tente novamente quando estiver online."); }
    }

    private static final class CanceledException extends UpdateException {
        CanceledException() { super("Atualização cancelada."); }
    }

    private static boolean alive(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    private static void message(Activity a, String title, String text) {
        if (alive(a)) new AlertDialog.Builder(a).setTitle(title).setMessage(text)
                .setPositiveButton("Fechar", null).show();
    }

    // Never change bindProcessToNetwork: the configuration engine owns that binding.
    static Network internetNetwork(Context context) throws OfflineException {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) throw new OfflineException();
        try {
            Network active = cm.getActiveNetwork();
            if (validated(cm, active)) return active;
            for (Network n : cm.getAllNetworks()) {
                if (validated(cm, n)) return n;
            }
        } catch (SecurityException e) {
            // ACCESS_NETWORK_STATE absent: fail closed, do not use the process-bound ONT.
        }
        throw new OfflineException();
    }

    private static boolean validated(ConnectivityManager cm, Network n) {
        if (n == null) return false;
        NetworkCapabilities cap = cm.getNetworkCapabilities(n);
        return cap != null
                && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    /** No URL escapes, query, credentials, fragments, cross-origin or cross-repo redirects. */
    static boolean allowedApkUrl(String candidate) {
        if (candidate == null || candidate.length() > 1024) return false;
        try {
            URI u = new URI(candidate);
            if (!"https".equals(u.getScheme())
                    || !"raw.githubusercontent.com".equals(u.getHost())
                    || u.getRawUserInfo() != null || u.getPort() != -1
                    || u.getRawQuery() != null || u.getRawFragment() != null) return false;
            String p = u.getRawPath();
            if (p == null || !p.startsWith(APK_PREFIX)) return false;
            String suffix = p.substring(APK_PREFIX.length());
            if (!suffix.endsWith(".apk") || suffix.length() < 5) return false;
            for (String part : suffix.split("/", -1)) {
                if (!part.matches("[A-Za-z0-9][A-Za-z0-9._-]*")
                        || ".".equals(part) || "..".equals(part)) return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String string(JSONObject json, String key, int limit, boolean nonEmpty)
            throws Exception {
        Object value = json.get(key);
        if (!(value instanceof String)) throw new UpdateException("Metadados de atualização inválidos.");
        String s = (String) value;
        if (s.length() > limit || (nonEmpty && s.trim().isEmpty()))
            throw new UpdateException("Metadados de atualização inválidos.");
        return s;
    }

    private static long positiveLong(JSONObject json, String key, long limit) throws Exception {
        Object value = json.get(key);
        if (!(value instanceof Integer) && !(value instanceof Long))
            throw new UpdateException("Metadados de atualização inválidos.");
        long n = ((Number) value).longValue();
        if (n <= 0 || n > limit) throw new UpdateException("Metadados de atualização inválidos.");
        return n;
    }

    static UpdateInfo parseFeed(JSONObject json) throws Exception {
        long code = positiveLong(json, "versionCode", Long.MAX_VALUE);
        String name = string(json, "versionName", 64, true);
        String url = string(json, "apkUrl", 1024, true);
        String sha = string(json, "sha256", 64, true);
        long size = positiveLong(json, "sizeBytes", MAX_APK);
        String notes = string(json, "notes", 6000, false);
        if (!allowedApkUrl(url) || !sha.matches("[0-9a-fA-F]{64}"))
            throw new UpdateException("Origem ou integridade da atualização inválida.");
        return new UpdateInfo(code, name, url, sha.toLowerCase(Locale.ROOT), size, notes);
    }

    private static HttpsURLConnection open(Network network, String address,
                                            int readTimeout, long maxExpected) throws Exception {
        // Defense in depth: the only feed is fixed, and APK URLs use the strict allow-list.
        if (!FEED.equals(address) && !allowedApkUrl(address))
            throw new UpdateException("Origem de atualização não autorizada.");
        HttpsURLConnection connection = (HttpsURLConnection) network.openConnection(new URL(address));
        boolean accepted = false;
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(12_000);
            connection.setReadTimeout(readTimeout);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("Cache-Control", "no-cache");
            if (connection.getResponseCode() != 200)
                throw new UpdateException("O servidor de atualização não respondeu corretamente.");
            String encoding = connection.getContentEncoding();
            if (encoding != null && !"identity".equalsIgnoreCase(encoding))
                throw new UpdateException("Codificação de download inesperada.");
            long length = connection.getContentLengthLong();
            if (length > maxExpected)
                throw new UpdateException("O arquivo excede o tamanho permitido.");
            accepted = true;
            return connection;
        } finally {
            if (!accepted) connection.disconnect();
        }
    }

    private static void checkDeadline(long deadline, AtomicBoolean cancel) throws UpdateException {
        if (cancel != null && cancel.get()) throw new CanceledException();
        if (SystemClock.elapsedRealtime() > deadline)
            throw new UpdateException("Tempo limite da atualização excedido.");
    }

    private static UpdateInfo fetch(Context context) throws Exception {
        Network network = internetNetwork(context);
        long deadline = SystemClock.elapsedRealtime() + 30_000L;
        HttpsURLConnection connection = open(network, FEED, 10_000, MAX_FEED);
        try (InputStream in = connection.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                checkDeadline(deadline, null);
                if ((long) out.size() + read > MAX_FEED)
                    throw new UpdateException("Metadados de atualização excedem o limite.");
                out.write(buffer, 0, read);
            }
            checkDeadline(deadline, null);
            String body = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(out.toByteArray())).toString();
            return parseFeed(new JSONObject(body));
        } finally {
            connection.disconnect();
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int n = b & 0xff;
            out.append("0123456789abcdef".charAt(n >>> 4));
            out.append("0123456789abcdef".charAt(n & 15));
        }
        return out.toString();
    }

    private static long version(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : (long) info.versionCode;
    }

    private static int signingFlags() {
        return Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    private static boolean pinnedSigner(PackageInfo info) throws Exception {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null || info.signingInfo.hasMultipleSigners()) return false;
            signatures = info.signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        if (signatures == null || signatures.length != 1) return false;
        String sha = hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()));
        return CERT_SHA256.equals(sha);
    }

    private static PackageInfo installed(Context context) throws Exception {
        if (!APP_ID.equals(context.getPackageName()))
            throw new UpdateException("Atualizações disponíveis somente no WiFi Config oficial.");
        PackageInfo info = context.getPackageManager().getPackageInfo(APP_ID, signingFlags());
        if (!APP_ID.equals(info.packageName) || !pinnedSigner(info))
            throw new UpdateException("A assinatura do aplicativo instalado não corresponde à versão oficial.");
        return info;
    }

    private static void verifyArchive(Context context, UpdateInfo update, File apk) throws Exception {
        long current = version(installed(context));
        if (update.versionCode <= current)
            throw new UpdateException("A atualização deve ter uma versão superior à instalada.");
        if (apk.length() != update.sizeBytes)
            throw new UpdateException("Tamanho do APK não corresponde ao informado.");
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), signingFlags());
        if (info == null || !APP_ID.equals(info.packageName) || version(info) != update.versionCode
                || !update.versionName.equals(info.versionName) || !pinnedSigner(info))
            throw new UpdateException("APK recusado: identidade, versão ou assinatura não correspondem à versão oficial.");
    }

    private static String explanation(Exception e) {
        if (e instanceof UpdateException) return e.getMessage();
        return "Não foi possível verificar ou baixar a atualização com segurança. Tente novamente.";
    }

    public static void check(Activity activity, CheckCallback callback) {
        if (!alive(activity) || callback == null) return;
        Context context = activity.getApplicationContext();
        WeakReference<Activity> owner = new WeakReference<>(activity);
        WORK.execute(() -> {
            CheckResult result;
            try {
                long current = version(installed(context));
                UpdateInfo info = fetch(context);
                if (info.versionCode > current) {
                    result = new CheckResult(State.AVAILABLE, info, "Uma nova versão está disponível.");
                } else if (info.versionCode == current) {
                    result = new CheckResult(State.UP_TO_DATE, null, "O aplicativo está atualizado.");
                } else {
                    // A stale/rolled-back feed does not authorize a downgrade.
                    result = new CheckResult(State.ERROR, null, "O servidor oferece uma versão anterior à instalada. Nenhuma instalação será realizada.");
                }
            } catch (OfflineException e) {
                result = new CheckResult(State.OFFLINE, null, e.getMessage());
            } catch (Exception e) {
                result = new CheckResult(State.ERROR, null, explanation(e));
            }
            final CheckResult done = result;
            MAIN.post(() -> { if (alive(owner.get())) callback.onResult(done); });
        });
    }

    public static void show(Activity activity) {
        MAIN.post(() -> {
            if (!alive(activity)) return;
            AlertDialog wait = new AlertDialog.Builder(activity).setTitle("Atualizações")
                    .setMessage("Consultando a versão oficial…")
                    .setNegativeButton("Cancelar", null).create();
            wait.show();
            check(activity, result -> {
                if (!alive(activity) || !wait.isShowing()) return;
                wait.dismiss();
                if (result.state == State.AVAILABLE) show(activity, result.update);
                else message(activity, "Atualizações", result.message);
            });
        });
    }

    public static void show(Activity activity, UpdateInfo update) {
        MAIN.post(() -> {
            if (!alive(activity) || update == null) return;
            String description = "Versão " + update.versionName + " • "
                    + String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB", update.sizeBytes / 1048576.0)
                    + (update.notes.trim().isEmpty() ? "" : "\n\n" + update.notes)
                    + "\n\nA instalação será confirmada pelo Android.";
            new AlertDialog.Builder(activity).setTitle("Atualização disponível")
                    .setMessage(description).setNegativeButton("Agora não", null)
                    .setPositiveButton("Baixar atualização", (d, w) -> startDownload(activity, update)).show();
        });
    }

    private static boolean permitInstall(Activity activity) {
        try {
            if (activity.getPackageManager().canRequestPackageInstalls()) return true;
        } catch (RuntimeException ignored) {}
        if (alive(activity)) new AlertDialog.Builder(activity).setTitle("Permitir atualização")
                .setMessage("O Android exige autorização para instalar atualizações deste aplicativo. "
                        + "Permita a instalação e depois volte a Atualizações para tentar novamente.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Abrir configurações", (d, w) -> {
                    try {
                        activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + APP_ID)));
                    } catch (RuntimeException e) {
                        message(activity, "Atualização", "Não foi possível abrir a autorização de instalação.");
                    }
                }).show();
        return false;
    }

    private static boolean foreground(Activity activity, AlertDialog dialog) {
        if (!alive(activity)) return false;
        Window window = dialog == null ? null : dialog.getWindow();
        return activity.hasWindowFocus() || (dialog != null && dialog.isShowing()
                && window != null && window.getDecorView().hasWindowFocus());
    }

    private static AlertDialog progress(Activity activity, String text, AtomicBoolean cancel) {
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Atualização")
                .setMessage(text).setNegativeButton("Cancelar", (d, w) -> cancel.set(true))
                .setOnCancelListener(d -> cancel.set(true)).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        return dialog;
    }

    private static File download(Context context, UpdateInfo update, AtomicBoolean cancel) throws Exception {
        if (update.versionCode <= version(installed(context)))
            throw new UpdateException("A versão instalada já é igual ou superior.");
        Network network = internetNetwork(context);
        long deadline = SystemClock.elapsedRealtime() + 5 * 60_000L;
        File apk = File.createTempFile("wifi-update-", ".apk", context.getCacheDir());
        boolean success = false;
        HttpsURLConnection connection = null;
        try {
            checkDeadline(deadline, cancel);
            connection = open(network, update.apkUrl, 15_000, update.sizeBytes);
            long length = connection.getContentLengthLong();
            if (length >= 0 && length != update.sizeBytes)
                throw new UpdateException("Tamanho do APK diferente do informado.");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long total = 0;
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    checkDeadline(deadline, cancel);
                    total += read;
                    if (total > update.sizeBytes || total > MAX_APK)
                        throw new UpdateException("O APK excede o tamanho informado.");
                    digest.update(buffer, 0, read);
                    out.write(buffer, 0, read);
                }
                out.getFD().sync();
            }
            checkDeadline(deadline, cancel);
            if (total != update.sizeBytes || !update.sha256.equals(hex(digest.digest())))
                throw new UpdateException("Falha de integridade SHA-256. O arquivo foi descartado.");
            verifyArchive(context, update, apk);
            checkDeadline(deadline, cancel);
            success = true;
            return apk;
        } finally {
            if (connection != null) connection.disconnect();
            if (!success) apk.delete();
        }
    }

    private static void startDownload(Activity activity, UpdateInfo update) {
        if (!alive(activity) || !permitInstall(activity)) return;
        if (!UPDATE_BUSY.compareAndSet(false, true)) {
            message(activity, "Atualização", "Já existe uma atualização em andamento.");
            return;
        }
        AtomicBoolean cancel = new AtomicBoolean();
        AlertDialog wait = progress(activity, "Baixando e verificando a assinatura do APK…", cancel);
        Context context = activity.getApplicationContext();
        WORK.execute(() -> {
            File result = null;
            String failure = null;
            try { result = download(context, update, cancel); }
            catch (Exception e) { failure = explanation(e); }
            final File apk = result;
            final String reason = failure;
            MAIN.post(() -> {
                boolean visible = foreground(activity, wait);
                if (alive(activity) && wait.isShowing()) wait.dismiss();
                if (cancel.get() || !visible || apk == null) {
                    if (apk != null) apk.delete();
                    UPDATE_BUSY.set(false);
                    if (visible && !cancel.get() && reason != null) message(activity, "Atualização", reason);
                    return;
                }
                // The verified file is private. Ask again before opening PackageInstaller.
                AtomicBoolean proceed = new AtomicBoolean();
                AlertDialog confirm = new AlertDialog.Builder(activity)
                        .setTitle("Atualização verificada")
                        .setMessage("A origem, o conteúdo e a assinatura do APK foram conferidos. Deseja continuar para a instalação do Android?")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Instalar", (d, w) -> {
                            if (permitInstall(activity)) {
                                proceed.set(true);
                                stage(activity, update, apk);
                            }
                        }).create();
                AtomicBoolean released = new AtomicBoolean();
                Runnable cleanup = () -> {
                    if (!proceed.get() && released.compareAndSet(false, true)) {
                        apk.delete();
                        UPDATE_BUSY.set(false);
                    }
                };
                confirm.setOnDismissListener(d -> cleanup.run());
                confirm.show();
                final long expires = SystemClock.elapsedRealtime() + 10 * 60_000L;
                MAIN.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (proceed.get() || released.get()) return;
                        if (!alive(activity) || !confirm.isShowing()
                                || SystemClock.elapsedRealtime() >= expires) {
                            if (alive(activity) && confirm.isShowing()) confirm.dismiss();
                            cleanup.run();
                        } else MAIN.postDelayed(this, 1000);
                    }
                }, 1000);
            });
        });
    }

    private static void abandon(Context context, int sessionId) {
        if (sessionId < 0) return;
        try { context.getPackageManager().getPackageInstaller().abandonSession(sessionId); }
        catch (RuntimeException ignored) {}
    }

    private static int stageApk(Context context, UpdateInfo update, File apk, AtomicBoolean cancel)
            throws Exception {
        verifyArchive(context, update, apk);
        if (!context.getPackageManager().canRequestPackageInstalls())
            throw new UpdateException("A autorização de instalação foi removida.");
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(APP_ID);
        params.setSize(update.sizeBytes);
        if (Build.VERSION.SDK_INT >= 31)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id = installer.createSession(params);
        boolean ok = false;
        try {
            long total = 0;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long deadline = SystemClock.elapsedRealtime() + 120_000L;
            try (PackageInstaller.Session session = installer.openSession(id);
                 InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, update.sizeBytes)) {
                byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    checkDeadline(deadline, cancel);
                    total += read;
                    if (total > update.sizeBytes) throw new UpdateException("APK alterado após a verificação.");
                    digest.update(buffer, 0, read);
                    out.write(buffer, 0, read);
                }
                session.fsync(out);
            }
            if (total != update.sizeBytes || !update.sha256.equals(hex(digest.digest())))
                throw new UpdateException("APK alterado após a verificação.");
            checkDeadline(deadline, cancel);
            if (update.versionCode <= version(installed(context)))
                throw new UpdateException("A versão instalada já é igual ou superior.");
            ok = true;
            return id;
        } finally {
            if (!ok) abandon(context, id);
        }
    }

    private static void stage(Activity activity, UpdateInfo update, File apk) {
        AtomicBoolean cancel = new AtomicBoolean();
        AlertDialog wait = progress(activity, "Preparando a confirmação de instalação do Android…", cancel);
        Context context = activity.getApplicationContext();
        WORK.execute(() -> {
            int id = -1;
            String failure = null;
            try { id = stageApk(context, update, apk, cancel); }
            catch (Exception e) { failure = explanation(e); }
            finally { apk.delete(); }
            final int sessionId = id;
            final String reason = failure;
            MAIN.post(() -> {
                boolean visible = foreground(activity, wait);
                if (alive(activity) && wait.isShowing()) wait.dismiss();
                if (cancel.get() || !visible || sessionId < 0) {
                    WORK.execute(() -> abandon(context, sessionId));
                    UPDATE_BUSY.set(false);
                    if (visible && !cancel.get() && reason != null) message(activity, "Atualização", reason);
                    return;
                }
                installActivity = new WeakReference<>(activity);
                WORK.execute(() -> commit(context, sessionId, update));
            });
        });
    }

    private static void commit(Context context, int sessionId, UpdateInfo update) {
        try {
            if (update.versionCode <= version(installed(context))
                    || !context.getPackageManager().canRequestPackageInstalls())
                throw new UpdateException("A instalação não é mais autorizada.");
            // Explicit non-exported receiving component and unique request code.
            Intent result = new Intent(context, InstallReceiver.class)
                    .setAction(INSTALL_RESULT).putExtra(EXPECTED_SESSION, sessionId);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent receiver = PendingIntent.getBroadcast(context, sessionId, result, flags);
            try (PackageInstaller.Session session = context.getPackageManager()
                    .getPackageInstaller().openSession(sessionId)) {
                session.commit(receiver.getIntentSender());
            }
        } catch (Exception e) {
            abandon(context, sessionId);
            UPDATE_BUSY.set(false);
            installActivity.clear();
            MAIN.post(() -> Toast.makeText(context, "Não foi possível iniciar a instalação.", Toast.LENGTH_LONG).show());
        }
    }

    /** Manifest: android:name="br.com.wificonfig.UpdateManager$InstallReceiver" android:exported="false". */
    public static final class InstallReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || !INSTALL_RESULT.equals(intent.getAction())) return;
            int expected = intent.getIntExtra(EXPECTED_SESSION, -1);
            int sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
            if (expected < 0 || expected != sessionId) return;
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            String packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME);
            if (packageName != null && !APP_ID.equals(packageName)) {
                abandon(context, sessionId);
                UPDATE_BUSY.set(false);
                installActivity.clear();
                return;
            }
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                final Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                // Allow the staging dialog's dismissal to restore dashboard focus.
                // If the user left that screen (or its process died), never prompt in the background.
                final PendingResult pending = goAsync();
                MAIN.postDelayed(() -> {
                    try {
                        Activity activity = installActivity.get();
                        if (alive(activity) && activity.hasWindowFocus() && confirm != null) {
                            try {
                                // Android's own confirmation Intent, not an APK/browser link.
                                activity.startActivity(confirm);
                                return;
                            } catch (RuntimeException ignored) {}
                        }
                        abandon(context, sessionId);
                        UPDATE_BUSY.set(false);
                        installActivity.clear();
                        Toast.makeText(context, "Instalação interrompida. Abra Atualizações para tentar novamente.", Toast.LENGTH_LONG).show();
                    } finally {
                        pending.finish();
                    }
                }, 350);
                return;
            }
            UPDATE_BUSY.set(false);
            installActivity.clear();
            String label = status == PackageInstaller.STATUS_SUCCESS
                    ? "Atualização instalada." : status == PackageInstaller.STATUS_FAILURE_ABORTED
                    ? "Instalação cancelada." : "O Android não instalou a atualização.";
            Toast.makeText(context, label, Toast.LENGTH_LONG).show();
        }
    }
}
