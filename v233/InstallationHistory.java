package br.com.wificonfig;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.BooleanSupplier;

final class InstallationHistory {
 static final String PREF="installation_history_233";
 static final String IDENTITY="(function(){\nconst norm=s=>String(s||'').normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]/g,'');\nconst mregex=/^(?:[0-9a-f]{12}|(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2})$/i;\nconst sr=s=>/^[a-z0-9][a-z0-9._-]{3,63}$/i.test(s)&&!/^(undefined|null|unknown|na|none)$/i.test(s);\nconst vals={serial:[],base:[],lan:[],generic:[]};\nconst put=(k,v)=>{v=String(v??'').trim();if(k==='serial'?sr(v):mregex.test(v)){if(k!=='serial')v=v.replace(/[:-]/g,'').toUpperCase();if(!vals[k].includes(v))vals[k].push(v);}};\nconst bucket=k=>/^(serialnumber|serialno|serialnum|snnumber|deviceserialnumber|sn|numerodeserie|numerodeserial|serial|numeroserie|numerodeserieont|ontserialnumber)$/.test(k)?'serial':/^(basemac|basemacaddress|devicemac|devicemacaddress|macbase|enderecomacbase|macdoequipamento|enderecomacdoequipamento)$/.test(k)?'base':/^(lanmac|lanmacaddr|lanmacaddress|maclan|enderecomaclan|macaddresslan)$/.test(k)?'lan':/^(macaddress|macaddr|enderecomac|mac)$/.test(k)?'generic':'';\nconst take=(k,v,api=false)=>{let b=bucket(norm(k));if(b&&(b!=='generic'||api))put(b,v)};\nconst scan=o=>{if(!o||typeof o!=='object'||Array.isArray(o))return;for(const [k,v] of Object.entries(o)){if(typeof v==='string')take(k,v,true);else if(v&&typeof v==='object'&&!Array.isArray(v)&&/^(deviceinfo|device|systeminfo|data|result|lan)$/i.test(k))scan(v)}};\nconst vis=e=>e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden';\nfor(const e of document.querySelectorAll('[id]')){if(!vis(e))continue;let key=norm(e.id);if(bucket(key)&&!['INPUT','TEXTAREA','SELECT'].includes(e.tagName))take(key,e.textContent)}\nfor(const e of document.querySelectorAll('label,dt,th,td,span,div,p')){\n if(!vis(e)||e.children.length>1)continue;\n const t=(e.innerText||'').trim(),parts=t.split(/\\s*[:：]\\s+/);if(parts.length===2&&bucket(norm(parts[0])))take(parts[0],parts[1]);\n const key=norm(t);if(!bucket(key))continue;\n const p=e.parentElement;let kind=key;\n if(bucket(key)==='generic'){let group=p;for(let depth=0;group&&depth<4;depth++,group=group.parentElement){let heading=[...group.children].find(x=>/^(lan|rede local|local network)$/i.test((x.innerText||'').trim()));if(heading){kind='lanmac';break;}}}\n if(e.nextElementSibling&&vis(e.nextElementSibling))take(kind,e.nextElementSibling.innerText);\n if(p&&p.children.length===2){let other=[...p.children].find(x=>x!==e);if(vis(other))take(kind,other.innerText)}\n}\nif(window.__history233Api)scan(window.__history233Api);\nconst best=vals.base.length?vals.base:vals.lan.length?vals.lan:vals.generic;\nreturn JSON.stringify({sn:vals.serial.length===1?vals.serial[0]:'',mac:best.length===1?best[0]:''});\n})()";
 static String mac(String raw){if(raw==null)return "";String v=raw.trim();if(!v.matches("(?i)([0-9a-f]{12}|([0-9a-f]{2}[:-]){5}[0-9a-f]{2})"))return "";v=v.replace(":","").replace("-","").toUpperCase(Locale.ROOT);if(v.equals("000000000000")||v.equals("FFFFFFFFFFFF")||v.equals("020000000000")||(Integer.parseInt(v.substring(0,2),16)&1)!=0)return "";return v;}
 static String serial(String s){s=s==null?"":s.trim();return s.matches("(?i)[a-z0-9][a-z0-9._-]{3,63}")&&!s.matches("(?i)(undefined|null|unknown|none|na)")?s:"";}
 static String fmt(String m){return m.length()==12?m.replaceAll("(..)(?!$)","$1:"):m;}
 static JSONArray read(Activity a,String k){try{return new JSONArray(a.getSharedPreferences(PREF,0).getString(k,"[]"));}catch(Exception ex){return new JSONArray();}}
 static void persist(Activity a,String k,JSONArray arr){a.getSharedPreferences(PREF,0).edit().putString(k,arr.toString()).apply();}
 static boolean duplicate(JSONArray a,String m){if(m.isEmpty())return false;for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&m.equals(o.optString("mac")))return true;}return false;}
 static JSONObject make(String mac,String sn,String login,long date){try{return new JSONObject().put("mac",mac).put("sn",sn).put("login",login).put("date",date);}catch(Exception e){return new JSONObject();}}
 static void prepend(Activity a,String k,JSONObject item){JSONArray old=read(a,k),out=new JSONArray();out.put(item);for(int i=0;i<old.length();i++)out.put(old.opt(i));persist(a,k,out);}
 static void remove(Activity a,String k,int index){JSONArray old=read(a,k),out=new JSONArray();for(int i=0;i<old.length();i++)if(i!=index)out.put(old.opt(i));persist(a,k,out);}
 static final class Session {
  final Activity a;String mac="",sn="",login="";boolean done=false,taken=false;
  Session(Activity a){this.a=a;}
  void reset(String login){this.login=login;mac=sn="";done=taken=false;}
  void capture(WebView web,Handler clock,String host,boolean hw,BooleanSupplier current,Runnable finished){
   if(taken){finished.run();return;}taken=true;
   ConnectivityManager cm=(ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
   final Network network=cm==null?null:cm.getBoundNetworkForProcess();
   BooleanSupplier valid=()->{if(!current.getAsBoolean()||a.isDestroyed()||a.isFinishing())return false;try{return network!=null&&network.equals(cm.getBoundNetworkForProcess())&&host.equals(Uri.parse(web.getUrl()).getHost());}catch(Exception e){return false;}};
   final boolean[] ended={false};Runnable end=()->{if(!ended[0]){ended[0]=true;if(current.getAsBoolean())finished.run();}};
   clock.postDelayed(end,4600);
   if(!valid.getAsBoolean()){end.run();return;}
   if(hw)web.evaluateJavascript("(function(){window.__history233Api=null;fetch('/api/system/deviceinfo',{credentials:'same-origin',cache:'no-store',redirect:'error'}).then(r=>r.ok?r.json():null).then(j=>{if(j){let out={};for(let k of Object.keys(j))if(/^(serialnumber|serialno|deviceserialnumber|sn|macaddress|devicemac|devicemacaddress|baseMac|basemacaddress|lanmac|lanmacaddress)$/i.test(k)&&typeof j[k]==='string')out[k]=j[k];window.__history233Api=out;}}).catch(()=>{});})()",null);
   else web.evaluateJavascript("(function(){if(document.querySelectorAll('#advanced').length===1){let a=document.getElementById('advanced');if(a.getClientRects().length&&!a.classList.contains('selected'))a.click();}})()",null);
   final int[] attempts={0};final boolean[] clicked={false};Runnable poll=new Runnable(){public void run(){
    if(ended[0])return;if(!valid.getAsBoolean()){end.run();return;}if(attempts[0]++>=12){end.run();return;}
    if(!hw&&!clicked[0])web.evaluateJavascript("(function(){const a=[...document.querySelectorAll('a[id^=ml1-status-]')].filter(e=>e.getClientRects().length);if(a.length!==1)return false;a[0].click();return true;})()",r->{if("true".equals(r))clicked[0]=true;});
    web.evaluateJavascript(IDENTITY,r->{if(ended[0]||!valid.getAsBoolean())return;try{JSONObject o=new JSONObject(new JSONArray("["+r+"]").getString(0));String m=InstallationHistory.mac(o.optString("mac")),s=serial(o.optString("sn"));if(!m.isEmpty())mac=m;if(!s.isEmpty())sn=s;}catch(Exception ex){}if(!mac.isEmpty()&&!sn.isEmpty())end.run();else clock.postDelayed(this,320);});
   }};clock.postDelayed(poll,hw?300:550);
  }
  void save(){if(done||login.isEmpty())return;done=true;JSONArray saved=read(a,"records");if(duplicate(saved,mac))return;
   JSONObject item=make(mac,sn,login,System.currentTimeMillis());
   if(!mac.isEmpty()&&!sn.isEmpty()){prepend(a,"records",item);JSONArray p=read(a,"pending"),out=new JSONArray();for(int i=0;i<p.length();i++){JSONObject j=p.optJSONObject(i);if(j!=null&&!mac.equals(j.optString("mac")))out.put(j);}persist(a,"pending",out);}
   else if(!duplicate(read(a,"pending"),mac)){prepend(a,"pending",item);}
   login="";
  }
 }
 static int dp(Activity a,int n){return (int)(n*a.getResources().getDisplayMetrics().density+.5f);}
 static TextView line(Activity a,String s,int size,boolean strong){TextView v=new TextView(a);v.setText(s);v.setTextSize(size);if(strong)v.setTypeface(null,android.graphics.Typeface.BOLD);v.setTextIsSelectable(true);return v;}
 static String day(long d){return new SimpleDateFormat("dd/MM/yyyy",new Locale("pt","BR")).format(new Date(d));}
 static void show(Activity a){
   JSONArray saved=read(a,"records"),pending=read(a,"pending");
   ScrollView scroll=new ScrollView(a);LinearLayout layout=new LinearLayout(a);layout.setPadding(dp(a,18),dp(a,8),dp(a,18),dp(a,8));layout.setOrientation(1);scroll.addView(layout);
   AlertDialog d=new AlertDialog.Builder(a).setTitle("Histórico de configuração").setView(scroll).setPositiveButton("Fechar",null).create();
   if(saved.length()==0&&pending.length()==0)layout.addView(line(a,"Nenhuma instalação registrada.",15,false));
   for(int i=0;i<saved.length();i++){JSONObject o=saved.optJSONObject(i);if(o!=null)addCard(a,layout,o,false,i,d);}
   if(pending.length()>0){TextView title=line(a,"Identificação pendente",16,true);title.setPadding(0,dp(a,16),0,dp(a,6));layout.addView(title);layout.addView(line(a,"Complete os dados da etiqueta para registrar sem duplicar o MAC.",13,false));for(int i=0;i<pending.length();i++){JSONObject o=pending.optJSONObject(i);if(o!=null)addCard(a,layout,o,true,i,d);}}
   d.show();
 }
 static void addCard(Activity a,LinearLayout layout,JSONObject o,boolean pending,int i,AlertDialog d){
   LinearLayout row=new LinearLayout(a);row.setOrientation(1);row.setPadding(0,dp(a,12),0,dp(a,12));
   row.addView(line(a,o.optString("login"),17,true));row.addView(line(a,"Número de série: "+(o.optString("sn").isEmpty()?"Não identificado":o.optString("sn")),14,false));row.addView(line(a,"Data: "+day(o.optLong("date")),14,false));if(pending){Button b=new Button(a);b.setText("Completar identificação");row.addView(b);b.setOnClickListener(v->edit(a,o,i,d));}layout.addView(row);View sep=new View(a);sep.setBackgroundColor(0x33808a99);layout.addView(sep,new LinearLayout.LayoutParams(-1,dp(a,1)));
 }
 static void edit(Activity a,JSONObject o,int index,AlertDialog parent){
   LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(a,20),0,dp(a,20),0);
   EditText m=new EditText(a),s=new EditText(a);m.setSingleLine();s.setSingleLine();m.setHint("MAC da etiqueta");s.setHint("Número de série");m.setText(fmt(o.optString("mac")));s.setText(o.optString("sn"));p.addView(m);p.addView(s);
   AlertDialog d=new AlertDialog.Builder(a).setTitle("Identificação do equipamento").setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{String mm=mac(m.getText().toString()),ss=serial(s.getText().toString());if(mm.isEmpty()){m.setError("MAC inválido");return;}JSONArray records=read(a,"records");if(duplicate(records,mm)){remove(a,"pending",index);Toast.makeText(a,"Equipamento já registrado.",Toast.LENGTH_SHORT).show();}else{if(ss.isEmpty()){s.setError("Informe o número de série");return;}prepend(a,"records",make(mm,ss,o.optString("login"),o.optLong("date")));remove(a,"pending",index);}d.dismiss();parent.dismiss();show(a);}));d.show();
 }
}
