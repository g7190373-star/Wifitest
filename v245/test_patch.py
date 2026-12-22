from pathlib import Path
import re,subprocess,tempfile
p=Path(__file__).parent
s=(p/'XcActivity.java').read_text()
# Execute the actual startup methods against a deterministic simulated clock/WebView.
methods=s[s.index(' static final long PANEL_TIMEOUT_MS'):s.index(' Network finalSaveNetwork')]
pre='''import java.util.*;import java.util.function.*;
public class StartupTest {
 static class SystemClock {static long now;static long elapsedRealtime(){return now;}}
 static class Handler {TreeMap<Long,List<Runnable>> q=new TreeMap<>();void postDelayed(Runnable r,long d){q.computeIfAbsent(SystemClock.now+d,k->new ArrayList<>()).add(r);}void removeCallbacks(Runnable r){for(List<Runnable> a:q.values())a.remove(r);}void run(long to){while(!q.isEmpty()&&q.firstKey()<=to){long t=q.firstKey();SystemClock.now=t;List<Runnable> a=q.pollFirstEntry().getValue();for(Runnable r:a)r.run();}SystemClock.now=to;}}
 static class Uri {java.net.URI u;Uri(String s){u=java.net.URI.create(s);}static Uri parse(String s){return new Uri(s);}String getHost(){return u.getHost();}String getScheme(){return u.getScheme();}}
 static class Network {}static class NetworkCapabilities {static final int TRANSPORT_WIFI=1;boolean hasTransport(int n){return true;}}
 static class Gateway {String getHostAddress(){return "192.168.1.1";}}
 static class RouteInfo {boolean isDefaultRoute(){return true;}Gateway getGateway(){return new Gateway();}}
 static class LinkProperties {List<RouteInfo> getRoutes(){return List.of(new RouteInfo());}}
 static class CM {Network n=new Network();boolean connected=true;Network getBoundNetworkForProcess(){return connected?n:null;}NetworkCapabilities getNetworkCapabilities(Network n){return connected?new NetworkCapabilities():null;}LinkProperties getLinkProperties(Network n){return new LinkProperties();}}
 static class WebSettings{static final int LOAD_NO_CACHE=1;void setCacheMode(int m){}}
 static class Web {String url="http://192.168.1.1/",response="\\"wait\\"";long delay=20;int loads=0,evals=0;Handler h;Web(Handler h){this.h=h;}String getUrl(){return url;}void stopLoading(){}WebSettings getSettings(){return new WebSettings();}void loadUrl(String u){url=u;loads++;}void evaluateJavascript(String js,Consumer<String> c){evals++;if(response!=null){String r=response;h.postDelayed(()->c.accept(r),delay);}}}
 static class ModelFingerprint{static final String JS="''";}
 Handler autoClock=new Handler();Web web=new Web(autoClock);CM cm=new CM();Network panelNetwork=cm.n;String host="192.168.1.1",panelIssue="",autoAdmin="known",message=""; int panelEpoch=0,panelHttp=0,advanced=0,prompts=0,paused=0;long xcLastAttempt227;boolean panelReadyLocal=true,autoRunning=true,xcProbe227=false,destroyed=false;
 boolean isFinishing(){return false;}boolean isDestroyed(){return destroyed;}boolean panelRoute(){return cm.connected;}void say(String s){message=s;}void diagLog(String a,String b){}void pauseAuto(String s){paused++;autoRunning=false;message=s;}void askCurrent2(){prompts++;autoRunning=false;}void advanceAuto(){advanced++;}
'''
post='''
 static StartupTest setup(){SystemClock.now=0;return new StartupTest();}static void ck(boolean b,String name){if(!b)throw new AssertionError(name);System.out.println("PASS "+name);}
 public static void main(String[] x){StartupTest t;
 t=setup();t.web.response="\\"ready\\"";t.preparePanel(true);t.autoClock.run(30000);ck(t.advanced==1&&t.web.loads==0&&t.paused==0,"reuse ready panel, no duplicate advancement");
 t=setup();t.web.response=null;t.preparePanel(true);t.autoClock.run(29000);ck(t.paused==1&&t.web.loads==2&&t.advanced==0,"missing JS callback: 2 retries then pause");
 t=setup();t.web.response=null;t.preparePanel(true);t.autoClock.run(9000);t.web.response="\\"ready\\"";t.autoClock.run(29000);ck(t.web.loads>=1&&t.advanced==1&&t.paused==0,"automatic retry succeeds");
 t=setup();t.web.response="\\"ready\\"";t.web.delay=4000;t.preparePanel(true);t.autoClock.run(5000);ck(t.advanced==0,"late response ignored");
 t=setup();t.web.response="\\"ready\\"";t.preparePanel(true);t.panelEpoch++;t.autoRunning=false;t.autoClock.run(30000);ck(t.advanced==0&&t.paused==0,"cancel invalidates all callbacks");
 t=setup();t.web.response="\\"other\\"";t.preparePanel(true);t.autoClock.run(30000);ck(t.paused==1&&t.advanced==0&&t.message.contains("Modelo incompatível"),"wrong model stops before write");
 t=setup();t.web.response="\\"login\\"";t.autoAdmin="";t.preparePanel(true);t.autoClock.run(30000);ck(t.prompts==1&&t.advanced==0&&t.paused==0,"prompt admin once");
 t=setup();t.preparePanel(true);t.cm.connected=false;t.autoClock.run(30000);ck(t.paused==1&&t.advanced==0,"Wi-Fi change pauses");
 t=setup();t.web.response="\\"ready\\"";t.preparePanel(false);t.autoClock.run(30000);ck(t.panelReadyLocal&&!t.xcProbe227&&t.advanced==0,"idle panel probe does not automate");
 t=setup();t.cm.connected=false;t.preparePanel(true);t.autoClock.run(30000);ck(t.paused==1&&t.advanced==0,"no gateway pauses");
 }
}
'''
with tempfile.TemporaryDirectory() as d:
 f=Path(d)/'StartupTest.java';f.write_text(pre+methods+post)
 subprocess.run(['javac',str(f)],check=True);subprocess.run(['java','-cp',d,'StartupTest'],check=True)
assert 'autoClock.postDelayed(timeout,JS_TIMEOUT_MS)' in s
assert 'settled[0]||!autoRunning||gen!=autoGeneration' in s
assert 'panelEpoch++;xcProbe227=false;finalSaveSent=false;' in s
assert 's.model===\'xc\'&&p<20&&raw' in (p/'ui.html').read_text()
e=(p/'EquipmentActivity.java').read_text(); assert 'matchCount>=3&&nowMs-lastIdentityAt>=1000' in e and 'ModelFingerprint.JS' in e
print('5 static regression checks passed')
