package br.com.wificonfig;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.WifiInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.HttpsURLConnection;

/** Read-only diagnosis. All probes use a selected direct Wi-Fi Network; no process binding. */
public final class NetworkDiagnostics {
    private NetworkDiagnostics() {}

    static final String TEST_HOST = "www.google.com";
    static final String TEST_URL = "https://www.google.com/generate_204";
    static final int TCP_TIMEOUT_MS = 1800;
    static final int DNS_TIMEOUT_MS = 5000;
    static final int HTTPS_TIMEOUT_MS = 12000;
    private static final int TOTAL = 9;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newFixedThreadPool(2);
    // Some platform DNS calls may not honor interruption: limit the number of such threads.
    private static final ExecutorService REMOTE = new ThreadPoolExecutor(0, 2, 15,
            TimeUnit.SECONDS, new SynchronousQueue<>(), new ThreadPoolExecutor.AbortPolicy());
    private static final ExecutorService CLEANUP = Executors.newSingleThreadExecutor();

    public enum State { OK, WARNING, ERROR, UNAVAILABLE, SKIPPED }

    public interface Callback {
        void onProgress(String phase, int completed, int total);
        void onComplete(Report report);
    }

    public static final class Finding {
        public final String title, detail, recommendation;
        public final State state;
        Finding(String title, String detail, State state, String recommendation) {
            this.title = title;
            this.detail = detail;
            this.state = state;
            this.recommendation = recommendation;
        }
    }

    public static final class Report {
        public final List<Finding> findings;
        public final String summary;
        public final boolean canceled, internetRequested;
        private Report(List<Finding> findings, String summary, boolean canceled, boolean internetRequested) {
            this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
            this.summary = summary;
            this.canceled = canceled;
            this.internetRequested = internetRequested;
        }
    }

    public static final class Job {
        private final Callback callback;
        private final boolean internetRequested;
        private final AtomicBoolean canceled = new AtomicBoolean();
        private final AtomicBoolean finished = new AtomicBoolean();
        private final List<Finding> results = new CopyOnWriteArrayList<>();
        private final AtomicReference<Socket> socket = new AtomicReference<>();
        private final AtomicReference<HttpsURLConnection> https = new AtomicReference<>();
        private final AtomicReference<Future<?>> remote = new AtomicReference<>();
        private volatile Future<?> task;

        private Job(boolean internetRequested, Callback callback) {
            this.internetRequested = internetRequested;
            this.callback = callback;
        }

        public boolean isFinished() { return finished.get(); }

        public void cancel() {
            if (finished.get() || !canceled.compareAndSet(false, true)) return;
            Future<?> call = remote.getAndSet(null);
            if (call != null) call.cancel(true);
            Future<?> run = task;
            if (run != null) run.cancel(true);
            Socket s = socket.getAndSet(null);
            HttpsURLConnection connection = https.getAndSet(null);
            CLEANUP.execute(() -> {
                closeSocket(s);
                if (connection != null) try { connection.disconnect(); } catch (RuntimeException ignored) {}
            });
            finish("Diagnóstico cancelado. Os resultados obtidos antes da interrupção são parciais.");
        }

        private void check() throws InterruptedException {
            if (canceled.get() || Thread.currentThread().isInterrupted())
                throw new InterruptedException("cancelado");
        }

        private void phase(String label) throws InterruptedException {
            check();
            final int count = results.size();
            MAIN.post(() -> { if (!canceled.get()) callback.onProgress(label, count, TOTAL); });
        }

        private void add(String title, String detail, State state, String recommendation) throws InterruptedException {
            check();
            results.add(new Finding(title, detail, state, recommendation));
        }

        private void finish(String summary) {
            if (!finished.compareAndSet(false, true)) return;
            Report report = new Report(results, summary, canceled.get(), internetRequested);
            MAIN.post(() -> callback.onComplete(report));
        }
    }

    /** The caller invokes this only from an explicit user gesture; internet is opt-in. */
    public static Job start(Context context, boolean testInternet, Callback callback) {
        if (context == null || callback == null) throw new IllegalArgumentException("context/callback");
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        final Context use = app;
        final Job job = new Job(testInternet, callback);
        job.task = WORK.submit(() -> diagnose(use, job));
        if (job.canceled.get()) job.task.cancel(true);
        return job;
    }

    static boolean isDirectWifi(NetworkCapabilities c) {
        return c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                && !c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN);
    }

    private static final class Selection {
        final Network network;
        final String unavailable;
        Selection(Network network, String unavailable) {
            this.network = network;
            this.unavailable = unavailable;
        }
    }

    private static Selection select(ConnectivityManager cm) {
        if (cm == null) return new Selection(null, "O serviço de conectividade não está disponível.");
        try {
            Network active = cm.getActiveNetwork();
            if (active != null && isDirectWifi(cm.getNetworkCapabilities(active)))
                return new Selection(active, "");
            // A connected Wi-Fi can lack Internet while Android's default is mobile.
            // In that case select a *unique* direct Wi-Fi, never the mobile default.
            List<Network> wifi = new ArrayList<>();
            for (Network n : cm.getAllNetworks()) {
                if (isDirectWifi(cm.getNetworkCapabilities(n)) && !wifi.contains(n)) wifi.add(n);
            }
            if (wifi.size() == 1) return new Selection(wifi.get(0), "");
            if (wifi.size() > 1) return new Selection(null,
                    "Mais de uma rede Wi-Fi direta está disponível; não foi possível escolher uma com segurança.");
            return new Selection(null, "Nenhuma rede Wi-Fi direta foi identificada. Dados móveis e VPN não serão usados.");
        } catch (RuntimeException e) {
            return new Selection(null, "O Android não disponibilizou informações da rede Wi-Fi.");
        }
    }

    static String address(InetAddress value) {
        return value == null ? "" : value.getHostAddress();
    }

    private static boolean validAddress(InetAddress a) {
        return a != null && !a.isAnyLocalAddress() && !a.isLoopbackAddress() && !a.isMulticastAddress();
    }

    static boolean usableIp(InetAddress a) {
        return validAddress(a) && !a.isLinkLocalAddress();
    }

    static List<InetAddress> gateways(LinkProperties lp) {
        Set<InetAddress> result = new LinkedHashSet<>();
        if (lp != null) for (RouteInfo r : lp.getRoutes()) {
            InetAddress a = r.getGateway();
            if (r.isDefaultRoute() && validAddress(a)) result.add(a);
        }
        return new ArrayList<>(result);
    }

    /** Prefer an unambiguous IPv4 gateway; otherwise a unique IPv6 gateway. Never scan. */
    static InetAddress chooseGateway(List<InetAddress> gateways) {
        InetAddress v4 = null, v6 = null;
        int n4 = 0, n6 = 0;
        for (InetAddress a : gateways) {
            if (a instanceof Inet4Address) { v4 = a; n4++; }
            else if (a instanceof Inet6Address) { v6 = a; n6++; }
        }
        if (n4 == 1) return v4;
        if (n4 == 0 && n6 == 1) return v6;
        return null;
    }

    private static InetAddress scopedGateway(InetAddress gateway, LinkProperties lp) {
        if (!(gateway instanceof Inet6Address) || !gateway.isLinkLocalAddress()
                || ((Inet6Address) gateway).getScopeId() != 0) return gateway;
        try {
            NetworkInterface nic = NetworkInterface.getByName(lp.getInterfaceName());
            if (nic == null) return null;
            return Inet6Address.getByAddress(null, gateway.getAddress(), nic);
        } catch (Exception e) { return null; }
    }

    private static class ChangedNetwork extends Exception {}

    private static final class Snapshot {
        final ConnectivityManager cm;
        final Network network;
        final LinkProperties links;
        Snapshot(ConnectivityManager cm, Network network, LinkProperties links) {
            this.cm = cm;
            this.network = network;
            this.links = links;
        }

        void ensure(Job job) throws InterruptedException, ChangedNetwork {
            job.check();
            try {
                if (!isDirectWifi(cm.getNetworkCapabilities(network))) throw new ChangedNetwork();
                LinkProperties now = cm.getLinkProperties(network);
                if (links == null ? now != null : now == null
                        || !Objects.equals(links.getInterfaceName(), now.getInterfaceName())
                        || !new HashSet<>(links.getLinkAddresses()).equals(new HashSet<>(now.getLinkAddresses()))
                        || !new HashSet<>(gateways(links)).equals(new HashSet<>(gateways(now)))
                        || !links.getDnsServers().equals(now.getDnsServers()))
                    throw new ChangedNetwork();
            } catch (RuntimeException e) { throw new ChangedNetwork(); }
            job.check();
        }
    }

    private static String band(int frequency) {
        if (frequency >= 2400 && frequency < 2500) return "2,4 GHz";
        if (frequency >= 4900 && frequency < 5925) return "5 GHz";
        if (frequency >= 5925 && frequency <= 7125) return "6 GHz";
        if (frequency >= 57000 && frequency <= 71000) return "60 GHz";
        return "";
    }

    private static String joinAddresses(List<InetAddress> list) {
        List<String> values = new ArrayList<>();
        for (InetAddress a : list) if (validAddress(a)) values.add(address(a));
        return String.join(" • ", values);
    }

    private static void signal(Job job, Snapshot snap) throws Exception {
        job.phase("Lendo informações do sinal Wi-Fi…");
        snap.ensure(job);
        WifiInfo info = null;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                NetworkCapabilities cap = snap.cm.getNetworkCapabilities(snap.network);
                if (cap != null && cap.getTransportInfo() instanceof WifiInfo)
                    info = (WifiInfo) cap.getTransportInfo();
            }
        } catch (RuntimeException ignored) {}
        if (info == null) {
            job.add("Sinal Wi-Fi", "O Android não forneceu dados de sinal desta rede específica.",
                    State.UNAVAILABLE, "A informação depende da versão do Android e das permissões disponíveis.");
            return;
        }
        int rssi = info.getRssi(), frequency = info.getFrequency(), speed = info.getLinkSpeed();
        String b = band(frequency);
        List<String> details = new ArrayList<>();
        boolean signalKnown = rssi > -127 && rssi < 0;
        if (signalKnown) details.add("RSSI " + rssi + " dBm");
        if (!b.isEmpty()) details.add("Banda " + b);
        if (speed > 0) details.add("Enlace negociado " + speed + " Mb/s (não é velocidade de Internet)");
        snap.ensure(job);
        if (details.isEmpty()) {
            job.add("Sinal Wi-Fi", "Dados de sinal indisponíveis nesta rede.", State.UNAVAILABLE,
                    "Não é possível avaliar a recepção sem uma leitura válida.");
        } else if (!signalKnown) {
            job.add("Sinal Wi-Fi", String.join(" • ", details) + " • RSSI indisponível.", State.UNAVAILABLE,
                    "Não é possível avaliar a intensidade sem uma leitura de RSSI válida.");
        } else {
            boolean weak = rssi <= -75;
            job.add("Sinal Wi-Fi", String.join(" • ", details)
                            + (weak ? " • Recepção fraca como referência aproximada." : ""),
                    weak ? State.WARNING : State.OK,
                    weak ? "Aproxime-se do roteador e repita o teste para comparar a recepção."
                            : "RSSI é uma leitura instantânea neste celular; não mede cobertura total nem velocidade contratada.");
        }
    }

    private static void ip(Job job, Snapshot snap) throws Exception {
        job.phase("Lendo endereços IP…");
        snap.ensure(job);
        List<String> values = new ArrayList<>();
        boolean usable = false;
        if (snap.links != null) for (LinkAddress link : snap.links.getLinkAddresses()) {
            InetAddress a = link.getAddress();
            if (!validAddress(a)) continue;
            values.add(address(a) + "/" + link.getPrefixLength());
            usable |= usableIp(a);
        }
        job.add("Endereço IP", values.isEmpty() ? "Nenhum endereço IP foi informado para a rede."
                        : String.join(" • ", values) + (usable ? "" : " • Apenas endereços de enlace local."),
                usable ? State.OK : State.WARNING,
                usable ? "Endereço atribuído não comprova acesso à Internet."
                        : "Confira se a rede forneceu endereço IP por DHCP ou IPv6; reconecte e repita.");
    }

    private static void gateway(Job job, Snapshot snap, List<InetAddress> list) throws Exception {
        job.phase("Identificando gateway…");
        snap.ensure(job);
        job.add("Gateway", list.isEmpty() ? "Nenhum gateway padrão foi informado pelo Android."
                        : joinAddresses(list) + " • Rota informada pelo Android, ainda não testada.",
                list.isEmpty() ? State.WARNING : State.OK,
                list.isEmpty() ? "Confira a atribuição de IP/rota e a conexão com o equipamento."
                        : "Uma rota configurada não comprova que o gateway responde.");
    }

    private static void configuredDns(Job job, Snapshot snap) throws Exception {
        job.phase("Lendo DNS configurado…");
        snap.ensure(job);
        String servers = snap.links == null ? "" : joinAddresses(snap.links.getDnsServers());
        job.add("DNS configurado", servers.isEmpty() ? "Nenhum servidor DNS foi informado para a rede."
                        : servers + " • Endereços informados pelo Android.",
                servers.isEmpty() ? State.WARNING : State.OK,
                servers.isEmpty() ? "Confira as configurações fornecidas para esta rede."
                        : "Ter servidores configurados não confirma a resolução de nomes.");
    }

    private static void closeSocket(Socket socket) {
        if (socket != null) try { socket.close(); } catch (Exception ignored) {}
    }

    private static final class TcpResult {
        final boolean connected;
        final long elapsedMs;
        final String result;
        TcpResult(boolean connected, long elapsedMs, String result) {
            this.connected = connected;
            this.elapsedMs = elapsedMs;
            this.result = result;
        }
    }

    private static TcpResult tcp(Job job, Snapshot snap, InetAddress host, int port) throws Exception {
        snap.ensure(job);
        Socket s = null;
        final long start = SystemClock.elapsedRealtime();
        try {
            s = snap.network.getSocketFactory().createSocket();
            job.socket.set(s);
            job.check();
            s.connect(new InetSocketAddress(host, port), TCP_TIMEOUT_MS);
            long time = Math.max(0, SystemClock.elapsedRealtime() - start);
            snap.ensure(job);
            return new TcpResult(true, time, "TCP conectado");
        } catch (SocketTimeoutException e) {
            snap.ensure(job);
            return new TcpResult(false, 0, "sem conexão TCP no tempo limite");
        } catch (InterruptedException | ChangedNetwork e) {
            throw e;
        } catch (Exception e) {
            snap.ensure(job);
            return new TcpResult(false, 0, "conexão TCP não estabelecida");
        } finally {
            if (s != null) job.socket.compareAndSet(s, null);
            closeSocket(s);
        }
    }

    private static void localTcp(Job job, Snapshot snap, List<InetAddress> gateways) throws Exception {
        job.phase("Testando acesso TCP ao gateway…");
        snap.ensure(job);
        InetAddress target = chooseGateway(gateways);
        if (target != null) target = scopedGateway(target, snap.links);
        if (target == null) {
            job.add("Acesso TCP ao gateway", "Não há um gateway único e utilizável para o teste.",
                    State.UNAVAILABLE, "Identifique a rota do equipamento antes de testar o acesso.");
            return;
        }
        List<String> lines = new ArrayList<>();
        int success = 0;
        // Only the two conventional web ports on the gateway provided by Android.
        // No HTTP payload, login, scan, ping, port discovery or device management.
        for (int port : new int[]{80, 443}) {
            TcpResult t = tcp(job, snap, target, port);
            if (t.connected) success++;
            lines.add("Porta " + port + ": " + t.result + (t.connected ? " em " + t.elapsedMs + " ms" : ""));
        }
        snap.ensure(job);
        job.add("Acesso TCP ao gateway", address(target) + " • " + String.join(" • ", lines)
                        + " • Tempo de conexão TCP, não ping.",
                success == 0 ? State.WARNING : State.OK,
                success == 0 ? "O gateway pode bloquear ou não oferecer essas portas; não conclua que está desligado."
                        : "Ao menos uma porta web aceitou TCP; isso não comprova login, modelo ou painel funcionando.");
    }

    private interface Probe<T> { T run() throws Exception; }

    private static <T> T bounded(Job job, Probe<T> probe, long timeoutMs) throws Exception {
        job.check();
        Future<T> f = REMOTE.submit(() -> { job.check(); return probe.run(); });
        job.remote.set(f);
        try {
            job.check();
            return f.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw e;
        } finally {
            job.remote.compareAndSet(f, null);
            if (!f.isDone()) f.cancel(true);
        }
    }

    private static void resolve(Job job, Snapshot snap) throws Exception {
        job.phase("Testando resolução DNS na rede Wi-Fi…");
        snap.ensure(job);
        String detail, recommendation;
        State state;
        try {
            long start = SystemClock.elapsedRealtime();
            // Resolution bound to the exact Network, not InetAddress.getAllByName.
            InetAddress[] values = bounded(job, () -> snap.network.getAllByName(TEST_HOST), DNS_TIMEOUT_MS);
            snap.ensure(job);
            if (values == null || values.length == 0) throw new java.net.UnknownHostException(TEST_HOST);
            long time = Math.max(0, SystemClock.elapsedRealtime() - start);
            detail = TEST_HOST + " resolvido em " + time + " ms (pode incluir cache).";
            state = State.OK;
            recommendation = "A resolução deste nome funcionou; isso não confirma acesso HTTPS nem Internet em geral.";
        } catch (InterruptedException | ChangedNetwork e) { throw e; }
        catch (Exception e) {
            snap.ensure(job);
            state = e instanceof RejectedExecutionException ? State.UNAVAILABLE : State.WARNING;
            detail = e instanceof TimeoutException ? "A resolução não foi confirmada no tempo limite."
                    : e instanceof RejectedExecutionException ? "O resolvedor anterior ainda está encerrando."
                    : "Não foi possível confirmar a resolução de " + TEST_HOST + ".";
            recommendation = "Confira DNS e conectividade desta rede; uma falha isolada não identifica a causa.";
        }
        job.add("Teste DNS", detail, state, recommendation);
    }

    private static int httpsCode(Job job, Snapshot snap) throws Exception {
        snap.ensure(job);
        HttpsURLConnection c = null;
        try {
            // No proxy, no redirect, no credentials, no application or network diagnostic payload.
            c = (HttpsURLConnection) snap.network.openConnection(new URL(TEST_URL), Proxy.NO_PROXY);
            job.https.set(c);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setUseCaches(false);
            c.setRequestMethod("GET");
            c.setRequestProperty("User-Agent", "ConnectivityCheck");
            c.setRequestProperty("Accept-Encoding", "identity");
            job.check();
            return c.getResponseCode();
        } finally {
            if (c != null) {
                job.https.compareAndSet(c, null);
                c.disconnect();
            }
        }
    }

    private static boolean internet(Job job, Snapshot snap) throws Exception {
        job.phase("Testando acesso HTTPS pela rede Wi-Fi…");
        snap.ensure(job);
        try {
            int code = bounded(job, () -> httpsCode(job, snap), HTTPS_TIMEOUT_MS);
            snap.ensure(job);
            if (code == 204) {
                job.add("Acesso à Internet (HTTPS)", TEST_HOST + " respondeu HTTP 204 sobre HTTPS nesta rede Wi-Fi.",
                        State.OK, "Este serviço foi alcançado. Isso não comprova velocidade, estabilidade ou sessão PPPoE.");
                return true;
            }
            job.add("Acesso à Internet (HTTPS)", TEST_HOST + " retornou HTTP " + code
                            + ", diferente do 204 esperado. Redirecionamentos não são seguidos.",
                    State.WARNING, "Verifique se há portal de acesso ou restrições da rede; não é possível determinar a causa.");
        } catch (InterruptedException | ChangedNetwork e) { throw e; }
        catch (Exception e) {
            // End a lingering request after a timeout, without waiting on the diagnostic/UI thread.
            HttpsURLConnection c = job.https.getAndSet(null);
            if (c != null) CLEANUP.execute(() -> { try { c.disconnect(); } catch (RuntimeException ignored) {} });
            snap.ensure(job);
            job.add("Acesso à Internet (HTTPS)", e instanceof TimeoutException
                            ? "O serviço HTTPS não respondeu dentro do tempo limite."
                            : e instanceof RejectedExecutionException ? "Um teste externo anterior ainda está encerrando."
                            : "Não foi possível confirmar acesso HTTPS ao serviço escolhido.",
                    e instanceof RejectedExecutionException ? State.UNAVAILABLE : State.WARNING,
                    "Confira a conexão Wi-Fi, DNS e acesso à Internet. Este teste isolado não identifica a origem da falha.");
        }
        return false;
    }

    private static void pppoe(Job job) throws InterruptedException {
        job.phase("Finalizando diagnóstico…");
        job.add("PPPoE", "Não confirmado por este diagnóstico. Nenhum status WAN ou sessão autenticada foi consultado.",
                State.UNAVAILABLE, "Consulte o estado PPPoE no painel autorizado do equipamento ou com o provedor; IP e testes de rede não comprovam autenticação.");
    }

    private static void omitted(Job job, String reason) throws InterruptedException {
        for (String title : new String[]{"Sinal Wi-Fi", "Endereço IP", "Gateway", "DNS configurado",
                "Acesso TCP ao gateway", "Teste DNS", "Acesso à Internet (HTTPS)"})
            job.add(title, reason, State.SKIPPED, "");
    }

    private static void diagnose(Context context, Job job) {
        try {
            job.phase("Identificando rede Wi-Fi…");
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Selection selection = select(cm);
            if (selection.network == null) {
                job.add("Conexão Wi-Fi", selection.unavailable, State.UNAVAILABLE,
                        "Conecte-se à rede Wi-Fi do equipamento e repita. Dados móveis e VPN não são usados.");
                omitted(job, "Teste não executado sem uma rede Wi-Fi direta identificada.");
                pppoe(job);
                job.finish("Não foi possível iniciar os testes de rede Wi-Fi. Nenhuma outra rede foi usada.");
                return;
            }
            NetworkCapabilities cap = cm.getNetworkCapabilities(selection.network);
            Snapshot snap = new Snapshot(cm, selection.network, cm.getLinkProperties(selection.network));
            snap.ensure(job);
            boolean portal = cap != null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL);
            boolean validated = cap != null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            job.add("Conexão Wi-Fi", portal
                            ? "Rede Wi-Fi direta identificada; o Android sinaliza possível portal de acesso."
                            : validated ? "Rede Wi-Fi direta identificada; Android a marcou como validada."
                            : "Rede Wi-Fi direta identificada; Android não indica validação de Internet.",
                    portal ? State.WARNING : State.OK,
                    portal ? "Se houver portal de acesso, conclua-o manualmente."
                            : "Todos os testes usam esta rede. A ausência de validação não comprova indisponibilidade de Internet.");
            signal(job, snap);
            ip(job, snap);
            List<InetAddress> gatewayList = gateways(snap.links);
            gateway(job, snap, gatewayList);
            configuredDns(job, snap);
            localTcp(job, snap, gatewayList);
            boolean internetOk = false;
            if (job.internetRequested) {
                resolve(job, snap);
                internetOk = internet(job, snap);
            } else {
                job.add("Teste DNS", "Não executado: teste externo não solicitado.", State.SKIPPED, "");
                job.add("Acesso à Internet (HTTPS)", "Não executado: teste externo não solicitado.", State.SKIPPED, "");
            }
            snap.ensure(job);
            pppoe(job);
            job.finish(summary(job.internetRequested, internetOk));
        } catch (ChangedNetwork e) {
            try {
                job.add("Rede alterada", "A rede Wi-Fi ou seus parâmetros mudaram durante o diagnóstico.",
                        State.WARNING, "Repita o teste na rede atual; os resultados anteriores são parciais e não representam a nova conexão.");
            } catch (InterruptedException ignored) {}
            job.finish("Rede alterada durante o diagnóstico. Repita para obter resultados consistentes.");
        } catch (InterruptedException e) {
            job.canceled.set(true);
            job.finish("Diagnóstico cancelado. Resultados parciais.");
        } catch (Exception e) {
            try { job.add("Diagnóstico", "O Android não disponibilizou todas as informações necessárias.", State.UNAVAILABLE,
                    "Repita o teste quando estiver conectado ao Wi-Fi do equipamento."); } catch (InterruptedException ignored) {}
            job.finish("Diagnóstico não concluído. Nenhuma conclusão sobre a Internet ou PPPoE foi feita.");
        }
    }

    static String summary(boolean external, boolean httpsConfirmed) {
        if (!external) return "Diagnóstico local concluído. O acesso à Internet não foi testado.";
        if (httpsConfirmed) return "O serviço HTTPS escolhido respondeu nesta rede Wi-Fi. Internet em geral e sessão PPPoE não são garantidas por este teste.";
        return "O teste não confirmou acesso HTTPS ao serviço escolhido. A causa e o estado PPPoE não podem ser determinados apenas por este diagnóstico.";
    }
}
