package br.com.wificonfig.bifrost;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.net.HttpURLConnection;
import java.net.CookieHandler;
import java.net.URL;
import java.util.LinkedHashSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Separate, local-only workflow for auditing the owner-authorized Bifrost panel. */
public final class MainActivity extends Activity implements ExtractorUi.Actions {
    static final int EXPORT = 42, EXPORT_SCRIPTS=43;
    private static final int MAX_SCRIPTS=24, MAX_SCRIPT_BYTES=4*1024*1024, MAX_SCRIPTS_BYTES=8*1024*1024;
    private static final java.util.regex.Pattern STATIC_SCRIPT=java.util.regex.Pattern.compile(
        "^/(?:www/)?static/js/(?:(?:main|runtime-main)\\.[a-fA-F0-9]{8,32}(?:\\.chunk)?|[0-9]{1,6}\\.[a-fA-F0-9]{8,32}\\.chunk)\\.js$");
    private final Set<String> staticAssets=new LinkedHashSet<>();
    private volatile boolean scriptsBusy=false;
    private File scriptArchive;
    private WebView web;
    private ExtractorUi ui;
    private ConnectivityManager connectivity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final RecordStore records = new RecordStore();
    private AtomicFile checkpoint;
    private boolean checkpointFailed=false;
    private static final int MAX_CHECKPOINT_BYTES=5_200_000;
    private volatile Network selected;
    private volatile String host = "";
    private volatile boolean browsing = false;
    private volatile boolean destroyed = false;
    private Network previous;
    private ScriptHandler earlyScript;
    private boolean listenerInstalled=false, earlyAvailable=false, ready=false, documentLimited=false;
    private String collector="";
    private String exportData;
    private volatile int connectEpoch=0;
    private final Runnable poll = new Runnable(){@Override public void run(){
        if(destroyed)return;
        if(browsing&&!routeStillValid()){
            disconnect("Rede alterada. Reconecte ao Wi-Fi do W6-1500 e toque em Conectar.");
        }else if(!browsing){showAvailable();}
        main.postDelayed(this,1300);
    }};

    private static final class Route {
        final Network network;
        final String gateway;
        Route(Network n,String g){network=n;gateway=g;}
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        // Application-private, excluded from device backup. Only rebuilt sanitized records.
        checkpoint=new AtomicFile(new File(getNoBackupFilesDir(),"bifrost-structural-checkpoint.json"));
        // An interrupted previous export must not leave a reusable raw archive.
        new File(getCacheDir(),"bifrost-script-export.tmp").delete();
        restoreCheckpoint();
        web = new WebView(this);
        web.setSaveEnabled(false);
        web.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings ws=web.getSettings();
        ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setBlockNetworkLoads(true);
        ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);
        ws.setAllowFileAccessFromFileURLs(false);ws.setAllowUniversalAccessFromFileURLs(false);
        ws.setSaveFormData(false);ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        ws.setJavaScriptCanOpenWindowsAutomatically(false);ws.setSupportMultipleWindows(false);
        ws.setGeolocationEnabled(false);ws.setMediaPlaybackRequiresUserGesture(true);
        ws.setSafeBrowsingEnabled(true);
        CookieManager cookies=CookieManager.getInstance();
        cookies.setAcceptCookie(true);cookies.setAcceptThirdPartyCookies(web,false);
        cookies.removeAllCookies(null);cookies.flush();
        WebStorage.getInstance().deleteAllData();
        web.clearCache(true);web.clearHistory();web.clearFormData();
        try(InputStream in=getAssets().open("collector.js"); java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[8192]; int n; while((n=in.read(b))!=-1)out.write(b,0,n);collector=new String(out.toByteArray(),StandardCharsets.UTF_8);}catch(Exception e){collector="";}
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,android.os.Message result){return false;}
            @Override public void onPermissionRequest(android.webkit.PermissionRequest r){r.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,android.webkit.GeolocationPermissions.Callback cb){cb.invoke(origin,false,false);}
            @Override public boolean onShowFileChooser(WebView v,android.webkit.ValueCallback<Uri[]> cb,FileChooserParams p){cb.onReceiveValue(null);return true;}
        });
        web.setDownloadListener((u,a,d,m,l)->notice("Download externo bloqueado. Este extrator não instala firmware."));
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return !permit(req.getUrl());}
            @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return !permit(Uri.parse(url));}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                if(!permit(req.getUrl()))return blocked();
                if("GET".equals(req.getMethod()))rememberStaticAsset(req.getUrl());
                return null;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,String u){return permit(Uri.parse(u))?null:blocked();}
            @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap b){
                if(!permit(Uri.parse(u))){if(browsing){v.stopLoading();disconnect("Página fora do endereço autorizado foi bloqueada.");}return;}
                ready=false; ui.setPanelStatus("Carregando painel…",false);updateActions();
            }
            @Override public void onPageFinished(WebView v,String u){
                if(!permit(Uri.parse(u)))return;
                ui.setPanelStatus("Painel local aberto",true);
                if(!earlyAvailable && listenerInstalled && !collector.isEmpty()){
                    v.evaluateJavascript(script("late"),ignored->{});
                }
                if(earlyAvailable&&ready)updateActions();
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError error){
                if(req.isForMainFrame()&&browsing){ready=false;ui.setPanelStatus("Painel não respondeu. Confira a rede e reconecte.",false);updateActions();}
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler h,SslError e){
                h.cancel();ready=false;ui.setPanelStatus("Certificado HTTPS não confiável. Acesso bloqueado.",false);updateActions();
            }
        });
        try{
            ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setAllowContentAccess(false);
            ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setAllowFileAccess(false);
            ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient(){
                @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest req){return permit(req.getUrl())?null:blocked();}
            });
        }catch(RuntimeException ignored){}
        ui=new ExtractorUi(this,web,this);
        showAvailable();updateCapture();
        if(records.size()>0)notice("Coleta anterior restaurada. Conecte para continuar ou exporte.");
        else if(checkpointFailed)notice("Não foi possível restaurar a coleta anterior.");
        main.post(poll);
        if(collector.isEmpty()){ui.setPanelStatus("Coletor ausente. Instalação inválida.",false);updateActions();}
    }
    private void restoreCheckpoint(){
        if(checkpoint==null)return;
        try(InputStream in=checkpoint.openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] block=new byte[8192];int n;
            while((n=in.read(block))!=-1){if(out.size()+n>MAX_CHECKPOINT_BYTES)throw new IllegalStateException();out.write(block,0,n);}
            JSONObject saved=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            records.restore(saved.optJSONArray("events"));
        }catch(java.io.FileNotFoundException noCheckpoint){
            // Expected at first launch.
        }catch(Exception damaged){
            // Do not print contents or paths. Never load raw saved values.
            checkpoint.delete();records.clear();checkpointFailed=true;
        }
    }
    private void saveCheckpoint(){
        if(checkpoint==null)return;
        if(records.size()==0){checkpoint.delete();return;}
        FileOutputStream file=null;
        try {
            byte[] data=new JSONObject().put("events",records.snapshot()).toString().getBytes(StandardCharsets.UTF_8);
            if(data.length>MAX_CHECKPOINT_BYTES)throw new IllegalStateException();
            file=checkpoint.startWrite();file.write(data);checkpoint.finishWrite(file);checkpointFailed=false;
        }catch(Exception error){
            if(file!=null)checkpoint.failWrite(file);
            checkpointFailed=true;notice("Não foi possível manter a coleta local. Exporte antes de sair.");
        }
    }
    private void notice(String s){main.post(()->{if(!isFinishing()&&!destroyed)Toast.makeText(this,s,Toast.LENGTH_LONG).show();});}
    private static WebResourceResponse blocked(){return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
    private static boolean directWifi(NetworkCapabilities c){
        return c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)&&!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN);
    }
    private static boolean privateV4(InetAddress a){
        if(!(a instanceof Inet4Address)||a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isMulticastAddress())return false;
        byte[] v=a.getAddress();int x=v[0]&255,y=v[1]&255;
        return x==10||(x==172&&y>=16&&y<=31)||(x==192&&y==168);
    }
    private String gateway(Network n){
        try{
            if(connectivity==null||n==null||!directWifi(connectivity.getNetworkCapabilities(n)))return "";
            LinkProperties lp=connectivity.getLinkProperties(n);
            if(lp==null)return "";
            Set<String> ips=new HashSet<>();
            for(RouteInfo r:lp.getRoutes())if(r.isDefaultRoute()&&privateV4(r.getGateway()))ips.add(r.getGateway().getHostAddress());
            return ips.size()==1?ips.iterator().next():"";
        }catch(RuntimeException e){return "";}
    }
    private Route findRoute(){
        try{
            if(connectivity==null)return null;
            Network active=connectivity.getActiveNetwork();
            String actual=gateway(active);if(!actual.isEmpty())return new Route(active,actual);
            ArrayList<Route> routes=new ArrayList<>();
            for(Network n:connectivity.getAllNetworks()){String g=gateway(n);if(!g.isEmpty())routes.add(new Route(n,g));}
            return routes.size()==1?routes.get(0):null;
        }catch(RuntimeException e){return null;}
    }
    private boolean routeStillValid(){
        Network n=selected;String h=host;
        try{return browsing&&n!=null&&!h.isEmpty()&&n.equals(connectivity.getBoundNetworkForProcess())&&h.equals(gateway(n));}
        catch(RuntimeException e){return false;}
    }
    private boolean permit(Uri u){
        if(u==null||!routeStillValid())return false;
        String scheme=u.getScheme();int port=u.getPort();
        return host.equals(u.getHost())&&u.getUserInfo()==null
            &&(("http".equals(scheme)&&(port==-1||port==80))||("https".equals(scheme)&&(port==-1||port==443)));
    }
    private boolean sourceAllowed(Uri u){return permit(u)&& (u.getPath()==null||u.getPath().isEmpty()||"/".equals(u.getPath()));}
    private void showAvailable(){
        Route r=findRoute();
        if(ui==null)return;
        ui.setWifiStatus(r==null?"Conecte ao Wi-Fi do equipamento":"Wi-Fi disponível • gateway "+r.gateway,r!=null);
        updateActions();
    }
    private void updateActions(){
        if(ui==null)return;
        ui.setActionsEnabled(!collector.isEmpty()&&!scriptsBusy,browsing&&ready&&!documentLimited&&!records.isFull()&&!scriptsBusy,records.size()>0&&!scriptsBusy,records.size()>0&&!scriptsBusy);
        synchronized(staticAssets){ui.setScriptsEnabled(browsing&&!scriptsBusy&&scriptArchive==null&&!staticAssets.isEmpty());}
    }
    private void updateCapture(){
        ui.setCaptureStatus((records.isFull()||documentLimited)?"Limite alcançado; exporte antes de limpar ou reconecte.":!browsing?(records.size()>0?"Coleta guardada no aparelho":"Captura aguardando conexão"):ready?(earlyAvailable?"Captura passiva ativa":"Captura tardia — início pode faltar"):"Aguardando confirmação do coletor",records.size());
        updateActions();
    }
    private void rememberStaticAsset(Uri u){
        int epoch=connectEpoch;
        if(u==null||!permit(u)||u.getEncodedQuery()!=null||u.getEncodedFragment()!=null)return;
        String path=u.getEncodedPath();
        if(path==null||!STATIC_SCRIPT.matcher(path).matches())return;
        // Store only exact, validated bundle URLs in volatile memory for the confirmed action.
        // Never include them in the persistent report or exported JSON.
        boolean added=false;
        synchronized(staticAssets){
            if(browsing&&epoch==connectEpoch&&host.equals(u.getHost())&&staticAssets.size()<MAX_SCRIPTS)
                added=staticAssets.add(u.getScheme()+"://"+u.getHost()+path);
        }
        if(added)main.post(()->{if(!destroyed)updateActions();});
    }
    private void clearStaticAssets(){synchronized(staticAssets){staticAssets.clear();}}
    @Override public void onExportScripts(){
        if(!browsing||scriptsBusy||!routeStillValid()){notice("Conecte ao painel antes de exportar scripts.");return;}
        final ArrayList<String> urls;
        synchronized(staticAssets){urls=new ArrayList<>(staticAssets);}
        if(urls.isEmpty()){notice("Nenhum pacote JavaScript estático reconhecido nesta sessão.");return;}
        new AlertDialog.Builder(this).setTitle("Exportar scripts estáticos?")
            .setMessage("Baixar até "+urls.size()+" arquivos JavaScript reconhecidos do painel local, sem login, cookies ou redirecionamentos. O ZIP é separado do relatório. Arquivos do fabricante podem conter dados: revise antes de compartilhar. Use somente equipamento autorizado, sem WAN.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Baixar e salvar ZIP",(d,w)->downloadScripts(urls)).show();
    }
    private void discardScriptArchive(){
        File file=scriptArchive;scriptArchive=null;if(file!=null)file.delete();
    }
    private void downloadScripts(ArrayList<String> urls){
        if(scriptsBusy||!routeStillValid()||scriptArchive!=null)return;
        final Network network=selected;final String gateway=host;final int epoch=connectEpoch;
        final File temporary=new File(getCacheDir(),"bifrost-script-export.tmp");
        scriptsBusy=true;updateActions();
        new Thread(()->{
            int exported=0,skipped=0,total=0;
            boolean cancelled=false,completed=false;
            final long deadline=android.os.SystemClock.elapsedRealtime()+45_000L;
            try{
                // Do not use any global browser cookie store. No application HTTP authenticator
                // is installed; no credentials are provided to this independent transport.
                if(CookieHandler.getDefault()!=null)throw new IllegalStateException("CookieHandler installed");
                try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(temporary))){
                    Set<String> exportedPaths=new HashSet<>();
                    for(String value:urls){
                        if(!sameScriptSession(network,gateway,epoch)||android.os.SystemClock.elapsedRealtime()>=deadline){cancelled=true;break;}
                        if(total>=MAX_SCRIPTS_BYTES){skipped++;continue;}
                        Uri uri=Uri.parse(value);String path=uri.getEncodedPath();
                        if(path==null||!STATIC_SCRIPT.matcher(path).matches()||!permit(uri)||!gateway.equals(uri.getHost())||uri.getEncodedQuery()!=null||uri.getEncodedFragment()!=null){skipped++;continue;}
                        if(exportedPaths.contains(path))continue;
                        HttpURLConnection connection=null;
                        try{
                            connection=(HttpURLConnection)network.openConnection(new URL(value),java.net.Proxy.NO_PROXY);
                            connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
                            connection.setConnectTimeout(3500);connection.setReadTimeout(3500);
                            connection.setRequestMethod("GET");connection.setRequestProperty("Accept","application/javascript, text/javascript, application/x-javascript, application/ecmascript");
                            connection.setRequestProperty("Accept-Encoding","identity");
                            if(connection.getResponseCode()!=200)throw new IllegalStateException("Not HTTP 200");
                            String mime=connection.getContentType();
                            if(mime==null||!mime.split(";",2)[0].trim().toLowerCase(java.util.Locale.ROOT).matches("(?:application|text)/(?:x-)?(?:javascript|ecmascript)"))throw new IllegalStateException("Not JavaScript");
                            String encoding=connection.getContentEncoding();
                            if(encoding!=null&&!"identity".equalsIgnoreCase(encoding))throw new IllegalStateException("Unexpected encoding");
                            int allowed=Math.min(MAX_SCRIPT_BYTES,MAX_SCRIPTS_BYTES-total);
                            if(connection.getContentLengthLong()>allowed)throw new IllegalStateException("Size limit");
                            byte[] bytes;
                            try(InputStream input=connection.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
                                byte[] chunk=new byte[8192];int n;
                                while((n=input.read(chunk))!=-1){
                                    if(!sameScriptSession(network,gateway,epoch)||android.os.SystemClock.elapsedRealtime()>=deadline)throw new IllegalStateException("Network changed or timeout");
                                    if(buffer.size()+n>allowed)throw new IllegalStateException("Size limit");
                                    buffer.write(chunk,0,n);
                                }
                                bytes=buffer.toByteArray();
                            }
                            if(bytes.length==0)throw new IllegalStateException("Empty asset");
                            // URI regex accepts only safe static bundle filenames, no traversal.
                            zip.putNextEntry(new ZipEntry(path.substring(1)));zip.write(bytes);zip.closeEntry();
                            total+=bytes.length;exported++;exportedPaths.add(path);
                        }catch(Exception inaccessible){skipped++;}
                        finally{if(connection!=null)connection.disconnect();}
                    }
                }
                completed=exported>0&&!cancelled&&sameScriptSession(network,gateway,epoch);
            }catch(Exception error){completed=false;}
            final boolean ok=completed;final int count=exported, omissions=skipped;
            main.post(()->{
                scriptsBusy=false;
                if(!ok||destroyed||isFinishing()){
                    temporary.delete();if(!destroyed){notice("ZIP não gerado: nenhum script acessível sem autenticação, limite atingido, rede mudou ou tempo esgotado.");updateActions();}return;
                }
                scriptArchive=temporary;
                if(omissions>0)notice(count+" script(s) pronto(s); "+omissions+" inacessível(is) ou fora dos limites.");
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/zip");
                i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);i.putExtra(Intent.EXTRA_TITLE,"Intelbras-W6-1500-scripts-estaticos.zip");
                try{startActivityForResult(i,EXPORT_SCRIPTS);}
                catch(Exception error){discardScriptArchive();notice("Não foi possível abrir o seletor de arquivos.");}
                updateActions();
            });
        },"bifrost-static-js-export").start();
    }
    private boolean sameScriptSession(Network network,String gateway,int epoch){
        return !destroyed&&epoch==connectEpoch&&network!=null&&network.equals(selected)&&gateway.equals(host)&&routeStillValid();
    }
    private String script(String mode){
        return "(function(){if(window.top!==window)return;window.__BIFROST_DOCUMENT_START="+("document-start".equals(mode)?"true":"false")+";window.BifrostBridge={record:function(s){window.BifrostNative.postMessage(s);}};})();\n"+collector;
    }
    @Override public void onConnect(){
        if(destroyed)return;
        Route r=findRoute();
        if(r==null){notice("Conecte-se a uma única rede Wi-Fi do equipamento. Não usaremos dados móveis.");showAvailable();return;}
        new AlertDialog.Builder(this).setTitle("Confirmar equipamento de teste")
            .setMessage("Endereço encontrado: "+r.gateway+".\n\nUse apenas o Intelbras W6-1500 autorizado, isolado em bancada, sem cabo WAN. Use credenciais fictícias para a configuração de teste sempre que possível. O extrator não grava comandos por conta própria.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Abrir painel",(d,w)->connect(r)).show();
    }
    private void removeBridge(){
        if(earlyScript!=null){try{earlyScript.remove();}catch(RuntimeException ignored){}earlyScript=null;}
        if(listenerInstalled){try{WebViewCompat.removeWebMessageListener(web,"BifrostNative");}catch(RuntimeException ignored){}listenerInstalled=false;}
        earlyAvailable=false;
    }
    private void connect(Route r){
        disconnect(null);
        final int epoch=connectEpoch;
        // Wait for asynchronous cookie deletion before allowing a new panel session.
        CookieManager.getInstance().removeAllCookies(ignored->{
            if(destroyed||epoch!=connectEpoch||isFinishing())return;
            try{CookieManager.getInstance().flush();WebStorage.getInstance().deleteAllData();}catch(RuntimeException e){notice("Não foi possível limpar a sessão anterior.");return;}
            connectClean(r);
        });
    }
    private void connectClean(Route r){
        if(!r.gateway.equals(gateway(r.network))){notice("Rede mudou; toque em Conectar novamente.");return;}
        try{
            previous=connectivity.getBoundNetworkForProcess();
            if(!connectivity.bindProcessToNetwork(r.network)){previous=null;throw new IllegalStateException();}
            clearStaticAssets();selected=r.network;host=r.gateway;browsing=true;ready=false;records.newSession();
            Set<String> origins=new HashSet<>(Arrays.asList("http://"+host,"https://"+host));
            if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){
                disconnect("Atualize o Android System WebView. Captura protegida indisponível.");return;
            }
            WebViewCompat.addWebMessageListener(web,"BifrostNative",origins,(view,message,source,isMainFrame,proxy)->{
                if(!isMainFrame||!sourceAllowed(source)||destroyed)return;
                String data;
                try{data=message.getData();}catch(RuntimeException e){return;}
                JSONObject accepted=records.accept(data);
                if(accepted!=null){String type=accepted.optString("type");if("ready".equals(type)){ready=true;documentLimited=false;}else if("limit".equals(type))documentLimited=true;}
                updateCapture();
            });
            listenerInstalled=true;
            if(WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)){
                earlyScript=WebViewCompat.addDocumentStartJavaScript(web,script("document-start"),origins);
                earlyAvailable=true;
            }
            ui.setWifiStatus("Conectado ao Wi-Fi • "+host,true);ui.setPanelStatus("Abrindo painel…",false);
            updateCapture();
            web.getSettings().setBlockNetworkLoads(false);
            try{ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setBlockNetworkLoads(false);}catch(RuntimeException ignored){}
            web.loadUrl("http://"+host+"/");
        }catch(Exception e){disconnect("Não foi possível abrir com segurança. Verifique a rede e o Android System WebView.");}
    }
    private void disconnect(String reason){
        ++connectEpoch;
        boolean wasBrowsing=browsing;Network n=selected;Network restore=previous;
        browsing=false;ready=false;documentLimited=false;selected=null;host="";previous=null;clearStaticAssets();
        if(web!=null){
            web.getSettings().setBlockNetworkLoads(true);
            try{ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setBlockNetworkLoads(true);}catch(RuntimeException ignored){}
            if(wasBrowsing){web.stopLoading();web.loadUrl("about:blank");}
            removeBridge();
            try{if(wasBrowsing){CookieManager.getInstance().removeAllCookies(null);CookieManager.getInstance().flush();WebStorage.getInstance().deleteAllData();web.clearCache(true);web.clearHistory();web.clearFormData();}}catch(RuntimeException ignored){}
        }
        try{if(n!=null&&n.equals(connectivity.getBoundNetworkForProcess()))connectivity.bindProcessToNetwork(restore);}catch(RuntimeException ignored){}
        if(ui!=null){if(reason!=null)ui.setPanelStatus(reason,false);else ui.setPanelStatus("Painel desconectado",false);showAvailable();updateCapture();}
    }
    @Override public void onMapScreen(){
        if(!browsing||!ready||documentLimited||records.isFull()||!permit(Uri.parse(web.getUrl()==null?"":web.getUrl()))) {notice("Aguarde o painel e a captura ficarem prontos.");return;}
        int before=records.size();
        web.evaluateJavascript("(function(){try{return !!(window.__bifrostCollector&&window.__bifrostCollector.snapshot&&window.__bifrostCollector.snapshot())}catch(e){return false}})()",ignored->{
            main.postDelayed(()->{if(!destroyed)notice(records.size()>before?"Estrutura registrada no relatório.":"Nenhuma nova estrutura confirmada. Verifique o limite e tente novamente.");},350);
        });
    }
    @Override public void onExport(){
        if(records.size()==0){notice("Ainda não há dados coletados.");return;}
        try{
            JSONObject doc=new JSONObject();
            doc.put("extractor","Bifrost Extractor 2.0");
            doc.put("expectedModel","W6-1500");
            doc.put("capture","Metadados passivos, opções técnicas e indicadores de configuração limitados; não inclui credenciais, texto livre, cookies, tokens ou conteúdo bruto.");
            doc.put("limitReached",records.isFull());
            doc.put("eventCount",records.size());
            doc.put("events",records.snapshot());
            exportData=doc.toString(2);
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);i.putExtra(Intent.EXTRA_TITLE,"Intelbras-W6-1500-analise.json");startActivityForResult(i,EXPORT);
        }catch(Exception e){notice("Não foi possível preparar o relatório.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==EXPORT_SCRIPTS){
            final File archive=scriptArchive;scriptArchive=null;
            if(archive==null){notice("ZIP temporário indisponível. Reconecte e tente novamente.");return;}
            if(result!=RESULT_OK||data==null||data.getData()==null){archive.delete();updateActions();return;}
            final Uri destination=data.getData();scriptsBusy=true;updateActions();
            new Thread(()->{
                try(InputStream in=new FileInputStream(archive);OutputStream out=getContentResolver().openOutputStream(destination,"w")){
                    if(out==null)throw new IllegalStateException();
                    byte[] block=new byte[8192];int n;while((n=in.read(block))!=-1)out.write(block,0,n);out.flush();
                    notice("ZIP salvo. Revise os scripts antes de compartilhar.");
                }catch(Exception error){notice("Não foi possível salvar o ZIP.");}
                finally{archive.delete();main.post(()->{scriptsBusy=false;if(!destroyed)updateActions();});}
            },"bifrost-copy-scripts").start();return;
        }
        if(request!=EXPORT)return;
        String pending=exportData;exportData=null;
        final String report=pending;
        if(result!=RESULT_OK||data==null||data.getData()==null||report==null)return;
        Uri destination=data.getData();
        new Thread(()->{
            try(OutputStream out=getContentResolver().openOutputStream(destination,"w")){
                if(out==null)throw new IllegalStateException();
                out.write(report.getBytes(StandardCharsets.UTF_8));out.flush();notice("Relatório salvo. Envie o JSON para análise.");
            }catch(Exception e){notice("Falha ao salvar. Tente exportar novamente.");}
        },"bifrost-export").start();
    }
    @Override public void onClear(){
        new AlertDialog.Builder(this).setTitle("Limpar coleta?")
            .setMessage("Apaga os metadados da sessão e a coleta local guardada. Para reiniciar os limites de captura do painel, reconecte. Não altera o roteador.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Limpar",(d,w)->{records.clear();if(checkpoint!=null)checkpoint.delete();updateCapture();}).show();
    }
    @Override public void onBack(){
        if(browsing&&ready&&routeStillValid()&&web.canGoBack()){web.goBack();return;}
        if(records.size()>0){new AlertDialog.Builder(this).setTitle("Sair do extrator?")
            .setMessage("A coleta sanitizada será mantida neste aparelho até você limpar. Exporte o relatório quando terminar.")
            .setNegativeButton("Continuar",null).setPositiveButton("Sair",(d,w)->finish()).show();}
        else finish();
    }
    @Override public void onBackPressed(){onBack();}
    @Override protected void onStop(){
        if(browsing)disconnect("Painel pausado ao sair da tela. Exporte a coleta ou reconecte.");
        else ++connectEpoch;
        // Save the bounded compact report while the activity is still alive, including when
        // opening Android Wi-Fi settings or the document chooser. Never persist session cookies.
        saveCheckpoint();
        super.onStop();
    }
    @Override protected void onDestroy(){
        destroyed=true; main.removeCallbacksAndMessages(null);disconnect(null);
        if(web!=null){web.destroy();web=null;}
        discardScriptArchive();records.clear();super.onDestroy();
    }
}

