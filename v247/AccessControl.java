package br.com.wificonfig;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.security.keystore.*;
import android.text.InputType;
import android.widget.*;
import org.json.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.KeyStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

final class AccessControl {
    static final String URL_API="https://mtimmpzuvndhrdqnmlog.supabase.co/functions/v1/wifi-access";
    static final long LEASE=86400000L;
    private static AccessControl singleton;
    static synchronized AccessControl get(Context c){if(singleton==null)singleton=new AccessControl(c.getApplicationContext());return singleton;}
    private final Context app; private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile String state="offline"; private long checkedAt=-1, memoryLease=-1; private boolean checking=false;
    private final ConnectivityManager cm;
    private AccessControl(Context c){app=c;prefs=c.getSharedPreferences("wifi_access_247",Context.MODE_PRIVATE);cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);state=prefs.getString("status","unregistered");}
    interface Reply {void result(JSONObject response);}
    private String token() throws Exception {
        String alias="wifi_config_installation_v247";
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(alias)){
            KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,"AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY).setDigests(KeyProperties.DIGEST_SHA256).setKeySize(256).build());kg.generateKey();
        }
        Mac mac=Mac.getInstance("HmacSHA256");mac.init((SecretKey)ks.getKey(alias,null));
        byte[] v=mac.doFinal("wifi-config-installation-v1".getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte x:v)b.append(String.format(java.util.Locale.ROOT,"%02x",x&255));return b.toString();
    }
    private int boot(){try{return Settings.Global.getInt(app.getContentResolver(),Settings.Global.BOOT_COUNT);}catch(Exception e){return -1;}}
    synchronized boolean allowed(){
        if(!"approved".equals(prefs.getString("status","")))return false;
        long e=SystemClock.elapsedRealtime(),start=prefs.getLong("elapsed",-1),wall=System.currentTimeMillis(),startWall=prefs.getLong("wall",-1);
        int b=boot();
        return (b>=0 && b==prefs.getInt("boot",-2)||b<0&&memoryLease==start)&&start>=0&&startWall>=0&&e>=start&&wall>=startWall&&e-start<LEASE&&wall-startWall<LEASE;
    }
    String status(){return allowed()?"approved":"approved".equals(state)?"expired":state;}
    boolean online(){return internet()!=null;}
    private Network internet(){
        try{for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))return n;}}catch(Exception ignored){}return null;
    }
    private String version(){try{return app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionName;}catch(Exception e){return "";}}
    static JSONObject statusJson(String s){try{return new JSONObject().put("status",s);}catch(Exception e){return new JSONObject();}}
    void request(String action,JSONObject args,Reply cb){
        worker.execute(()->{
            JSONObject r=statusJson("offline");
            try{
                Network n=internet();
                if(n!=null){
                    JSONObject body=new JSONObject(args.toString());
                    body.put("action",action);body.put("token",token());body.put("device",(Build.MANUFACTURER+" "+Build.MODEL).substring(0,Math.min(100,(Build.MANUFACTURER+" "+Build.MODEL).length())));body.put("version",version());
                    HttpsURLConnection h=(HttpsURLConnection)n.openConnection(new URL(URL_API));
                    try{
                        h.setInstanceFollowRedirects(false);h.setConnectTimeout(4000);h.setReadTimeout(6500);h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");h.setRequestProperty("Cache-Control","no-store");
                        byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);h.setFixedLengthStreamingMode(data.length);try(OutputStream out=h.getOutputStream()){out.write(data);}
                        if(h.getResponseCode()==200){try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int k;while((k=in.read(buf))!=-1){if(out.size()+k>600000)throw new IOException("response limit");out.write(buf,0,k);}r=new JSONObject(out.toString("UTF-8"));}}
                    }finally{h.disconnect();}
                }
            }catch(Exception ignored){}
            final JSONObject result=r;
            main.post(()->{if("check".equals(action)||"register".equals(action)||"open".equals(action)||"admin_login".equals(action))apply(result);if(cb!=null)cb.result(result);});
        });
    }
    private synchronized void apply(JSONObject r){
        String s=r.optString("status");
        if("approved".equals(s)&&r.optInt("lease_seconds")>=86400){
            int b=boot();state=s;memoryLease=SystemClock.elapsedRealtime();prefs.edit().putString("status",s).putLong("elapsed",memoryLease).putLong("wall",System.currentTimeMillis()).putInt("boot",b).commit();
        }else if("blocked".equals(s)||"pending".equals(s)||"unregistered".equals(s)){
            state=s;prefs.edit().putString("status",s).remove("elapsed").remove("wall").remove("boot").commit();
        }else if(!allowed())state=prefs.getString("status","unregistered").equals("approved")?"expired":prefs.getString("status","unregistered");
    }
    void refresh(boolean force,Runnable callback){
        long now=SystemClock.elapsedRealtime();
        if(checking){if(callback!=null)main.postDelayed(()->refresh(force,callback),300);return;}
        if(!force && checkedAt>=0 && now-checkedAt<20000){if(callback!=null)callback.run();return;}
        if(internet()==null){if(callback!=null)callback.run();return;}
        checking=true;request("check",new JSONObject(),r->{checking=false;checkedAt=SystemClock.elapsedRealtime();if(callback!=null)callback.run();});
    }
    void recordOpen(){request("open",new JSONObject(),null);}
    void showRegistration(Activity a,Runnable changed){
        String current=status();
        if("blocked".equals(current)||"pending".equals(current)||"expired".equals(current)){
            String title="blocked".equals(current)?"Acesso bloqueado":"pending".equals(current)?"Aguardando liberação":"Autorização offline expirada";
            String msg="blocked".equals(current)?"Seu acesso foi suspenso. Fale com o administrador.":"pending".equals(current)?"O administrador precisa liberar este aparelho.":"Conecte-se à internet para renovar sua autorização.";
            new AlertDialog.Builder(a).setTitle(title).setMessage(msg).setNegativeButton("Fechar",null).setPositiveButton("Verificar acesso",(d,w)->refresh(true,changed)).show();return;
        }
        EditText name=new EditText(a);name.setSingleLine();name.setHint("Seu nome");name.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Solicitar acesso").setMessage("Seu nome, modelo do celular, versão do app e último acesso serão enviados ao administrador. Nenhuma senha de roteador será enviada.").setView(name).setNegativeButton("Cancelar",null).setPositiveButton("Solicitar",null).create();
        d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String n=name.getText().toString().trim();if(n.length()<2||n.length()>80){name.setError("Informe seu nome");return;}
            if(!online()){name.setError("Conecte-se à internet");return;}
            JSONObject body=new JSONObject();try{body.put("name",n);}catch(Exception ignored){}
            d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            request("register",body,r->{if(a.isFinishing())return;d.dismiss();String s=r.optString("status");Toast.makeText(a,"pending".equals(s)?"Solicitação enviada. Aguarde liberação.":"approved".equals(s)?"Acesso liberado":"Não foi possível solicitar agora.",Toast.LENGTH_LONG).show();changed.run();});
        });
    }
}
