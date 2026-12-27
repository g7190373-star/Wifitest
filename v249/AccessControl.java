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
    private static AccessControl singleton;
    static synchronized AccessControl get(Context c){if(singleton==null)singleton=new AccessControl(c.getApplicationContext());return singleton;}
    private final Context app; private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile String state="offline", binding=""; private String adminSession=""; private long cooldownElapsed=-1; private long checkedAt=-1; private boolean checking=false; private Network checkedNetwork; private final java.util.ArrayList<Runnable> callbacks=new java.util.ArrayList<>();
    private final ConnectivityManager cm;
    private AccessControl(Context c){app=c;prefs=c.getSharedPreferences("wifi_access_247",Context.MODE_PRIVATE);cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);state=prefs.getString("status","unregistered");try{binding=hashToken(token());adminSession=readAdminSession();}catch(Exception ignored){}}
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
    private String hashToken(String token) throws Exception {
        byte[] h=java.security.MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:h)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
    }
    synchronized boolean allowed(){return "approved".equals(prefs.getString("status",""))&&!binding.isEmpty()&&binding.equals(prefs.getString("binding",""));}
    String status(){return allowed()?"approved":"approved".equals(state)?"verify":state;}
    boolean unlockRequested(){return "blocked".equals(status())&&prefs.getBoolean("unlock_requested",false);}
    boolean pendingRequested(){return "pending".equals(status())&&prefs.getBoolean("access_requested",true);}
    int cooldownSeconds(){long remaining=cooldownElapsed>=0?cooldownElapsed-SystemClock.elapsedRealtime():prefs.getLong("cooldown_wall",0)-System.currentTimeMillis();return (int)Math.max(0,Math.min(1800,(remaining+999)/1000));}
    private javax.crypto.SecretKey sessionKey(boolean create) throws Exception{
        String alias="wifi_config_admin_session_v249";KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(alias)){if(!create)return null;KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());kg.generateKey();}
        return (javax.crypto.SecretKey)ks.getKey(alias,null);
    }
    private String readAdminSession(){
        try{String encoded=prefs.getString("admin_session_enc","");if(encoded.isEmpty())return "";String[] parts=encoded.split(":");if(parts.length!=2)return "";javax.crypto.SecretKey key=sessionKey(false);if(key==null)return "";Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,android.util.Base64.decode(parts[0],android.util.Base64.NO_WRAP)));c.updateAAD(binding.getBytes(StandardCharsets.UTF_8));String session=new String(c.doFinal(android.util.Base64.decode(parts[1],android.util.Base64.NO_WRAP)),StandardCharsets.UTF_8);return session.matches("[a-f0-9]{64}")?session:"";}catch(Exception e){return "";}
    }
    synchronized String adminSession(){return adminSession;}
    synchronized boolean saveAdminSession(String token){
        try{if(!token.matches("[a-f0-9]{64}")||binding.isEmpty())return false;Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,sessionKey(true));c.updateAAD(binding.getBytes(StandardCharsets.UTF_8));String enc=android.util.Base64.encodeToString(c.getIV(),android.util.Base64.NO_WRAP)+":"+android.util.Base64.encodeToString(c.doFinal(token.getBytes(StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP);if(!prefs.edit().putString("admin_session_enc",enc).commit())return false;adminSession=token;return true;}catch(Exception e){return false;}
    }
    synchronized void clearAdminSession(){adminSession="";prefs.edit().remove("admin_session_enc").commit();}
    JSONObject adminArgs(){JSONObject j=new JSONObject();try{j.put("session",adminSession());}catch(Exception ignored){}return j;}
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
                    body.put("action",action);String currentToken=token();binding=hashToken(currentToken);body.put("token",currentToken);body.put("device",(Build.MANUFACTURER+" "+Build.MODEL).substring(0,Math.min(100,(Build.MANUFACTURER+" "+Build.MODEL).length())));body.put("version",version());
                    HttpsURLConnection h=(HttpsURLConnection)n.openConnection(new URL(URL_API));
                    try{
                        h.setInstanceFollowRedirects(false);h.setConnectTimeout(4000);h.setReadTimeout(6500);h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");h.setRequestProperty("Cache-Control","no-store");
                        byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);h.setFixedLengthStreamingMode(data.length);try(OutputStream out=h.getOutputStream()){out.write(data);}
                        if(h.getResponseCode()==200){try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int k;while((k=in.read(buf))!=-1){if(out.size()+k>600000)throw new IOException("response limit");out.write(buf,0,k);}r=new JSONObject(out.toString("UTF-8"));}}else r=statusJson("unavailable");
                    }finally{h.disconnect();}
                }
            }catch(Exception ignored){if(internet()!=null)r=statusJson("unavailable");}
            final JSONObject result=r;
            main.post(()->{if("check".equals(action)||"register".equals(action)||"open".equals(action)||"admin_login".equals(action)||"request_unlock".equals(action)||"request_access".equals(action))apply(result);if(cb!=null)cb.result(result);});
        });
    }
    private synchronized void apply(JSONObject r){
        String s=r.optString("status");
        // An approval is tied to this installation's non-exportable Android Keystore key.
        // No time or reboot expiry: only an explicit server decision can change it.
        if("approved".equals(s)&&!binding.isEmpty()){
            state=s;cooldownElapsed=-1;prefs.edit().putString("status",s).putString("binding",binding).putBoolean("unlock_requested",false).putBoolean("access_requested",false).remove("cooldown_wall").remove("elapsed").remove("wall").remove("boot").commit();
        }else if("blocked".equals(s)||"pending".equals(s)||"unregistered".equals(s)){
            state=s;int secs=Math.max(0,Math.min(1800,r.optInt("retry_after_seconds",0)));cooldownElapsed=SystemClock.elapsedRealtime()+secs*1000L;prefs.edit().putString("status",s).remove("binding").putBoolean("unlock_requested",r.optBoolean("unlock_requested",false)).putBoolean("access_requested",r.optBoolean("access_requested",false)).putLong("cooldown_wall",System.currentTimeMillis()+secs*1000L).remove("elapsed").remove("wall").remove("boot").commit();
        }
    }
    void refresh(boolean force,Runnable callback){
        Network net=internet();
        if(net==null){checkedNetwork=null;checkedAt=-1;if(callback!=null)callback.run();return;}
        long now=SystemClock.elapsedRealtime();
        if(net.equals(checkedNetwork)&&!force&&checkedAt>=0&&now-checkedAt<15000){if(callback!=null)callback.run();return;}
        if(callback!=null)callbacks.add(callback);
        if(checking)return;
        checking=true;request("check",new JSONObject(),r->{
            checking=false;checkedNetwork=net;checkedAt=SystemClock.elapsedRealtime();
            java.util.ArrayList<Runnable> pending=new java.util.ArrayList<>(callbacks);callbacks.clear();
            for(Runnable cb:pending)cb.run();
        });
    }
    void requestUnlock(Reply cb){request("request_unlock",new JSONObject(),cb);}
    void resendAccess(Reply cb){request("request_access",new JSONObject(),cb);}
    void verify(Reply cb){request("check",new JSONObject(),r->{checkedNetwork=internet();checkedAt=SystemClock.elapsedRealtime();cb.result(r);});}
    void unread(Reply cb){if(adminSession().isEmpty()){cb.result(statusJson("denied"));return;}request("unread",adminArgs(),r->{if("denied".equals(r.optString("status")))clearAdminSession();cb.result(r);});}
    void markRead(String watermark){if(watermark==null||watermark.isEmpty()||"null".equals(watermark)||adminSession().isEmpty())return;JSONObject j=adminArgs();try{j.put("id",watermark);}catch(Exception ignored){}request("mark_read",j,null);}

    void recordOpen(){request("open",new JSONObject(),null);}
    void showRegistration(Activity a,Runnable changed){
        String current=status();
        if("blocked".equals(current)||"pending".equals(current)||"verify".equals(current)){
            String title="blocked".equals(current)?"Acesso bloqueado":"pending".equals(current)?"Aguardando liberação":"Confirme a autorização";
            String msg="blocked".equals(current)?"Seu acesso foi suspenso. Fale com o administrador.":"pending".equals(current)?"O administrador precisa liberar este aparelho.":"Conecte-se à internet uma vez para validar a autorização deste aparelho.";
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
