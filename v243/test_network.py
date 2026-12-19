"""Safety/behavior source checks for the diagnostic engine; not Android device tests."""
from pathlib import Path
s=Path(__file__).with_name('NetworkDiagnostics.java').read_text()
def section(a,b): return s.split(a,1)[1].split(b,1)[0]
sel=section('private static Selection select(', 'static String address(')
diag=section('private static void diagnose(', 'static String summary(')
tcp=section('private static TcpResult tcp(', 'private static void localTcp(')
dns=section('private static void resolve(', 'private static int httpsCode(')
https=section('private static int httpsCode(', 'private static boolean internet(')
checks={
 'only direct Wi-Fi':all(x in s for x in ['TRANSPORT_WIFI','!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)','!c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)','NET_CAPABILITY_NOT_VPN']),
 'no ambiguous fallbacks': 'wifi.size() == 1' in sel and 'wifi.size() > 1' in sel and 'new Selection(null' in sel,
 'local tests bound to selected network': 'snap.network.getSocketFactory().createSocket()' in tcp,
 'DNS bound to selected network': 'snap.network.getAllByName(TEST_HOST)' in dns,
 'HTTPS bound and no redirects': 'snap.network.openConnection' in https and 'Proxy.NO_PROXY' in https and 'setInstanceFollowRedirects(false)' in https,
 'external test opt-in': 'if (job.internetRequested)' in diag and 'resolve(job, snap)' in diag and 'internet(job, snap)' in diag and 'State.SKIPPED' in diag,
 'no probes when Wi-Fi unavailable': 'omitted(job,' in diag and diag.index('return;') < diag.index('signal(job, snap)'),
 'no network reconfiguration': all(x not in s for x in ['bindProcessToNetwork(', 'setWifiEnabled(', 'setWifiConfiguration(', 'setPassword(', 'setDefaultSSLSocketFactory(']),
 'bounded probes': all(x in s for x in ['TCP_TIMEOUT_MS','DNS_TIMEOUT_MS','HTTPS_TIMEOUT_MS','f.get(timeoutMs, TimeUnit.MILLISECONDS)','setConnectTimeout','setReadTimeout']),
 'network changes detected': 'snap.ensure(job)' in diag and 'catch (ChangedNetwork e)' in diag and 'getLinkProperties(network)' in s,
 'PPPoE not falsely confirmed': 'Nenhum status WAN ou sessão autenticada foi consultado' in s and 'State.UNAVAILABLE' in section('private static void pppoe(', 'private static void omitted('),
 'cancellation': 'run.cancel(true)' in s and 'call.cancel(true)' in s and 'closeSocket(s)' in s and 'compareAndSet(false, true)' in s,
}
for label, passed in checks.items(): print(('PASS: ' if passed else 'FAIL: ')+label)
assert all(checks.values())
print(f'{len(checks)}/{len(checks)} verificações estáticas do motor')
