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
 static final String IDENTITY="(function(){\nconst key=s=>String(s||'').normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]/g,'');\nconst isKey=k=>/^(serialnumber|serialno|serialnum|snnumber|deviceserialnumber|devicesn|sn|numerodeserie|numerodeserial|serial|numeroserie|numerodeserieont|ontserialnumber|gponserialnumber|gponsn|serienumber)$/.test(key(k));\nconst values=new Map();\nfunction add(v){v=String(v??'').trim();if(/^[a-z0-9][a-z0-9._-]{3,63}$/i.test(v)&&!/^(undefined|null|unknown|na|none|0000+)$/i.test(v))values.set(v.toUpperCase(),v);}\nconst vis=e=>e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden';\nfor(const e of document.querySelectorAll('[id]'))if(vis(e)&&isKey(e.id)&&!['INPUT','TEXTAREA','SELECT'].includes(e.tagName))add(e.textContent);\nfor(const e of document.querySelectorAll('label,dt,th,td,span,div,p')){\n if(!vis(e)||e.children.length>1)continue;\n const t=(e.innerText||'').trim(),parts=t.match(/^([^:：]+)[:：]\\s*(\\S+)$/);if(parts&&isKey(parts[1]))add(parts[2]);\n if(!isKey(t))continue;\n if(e.nextElementSibling&&vis(e.nextElementSibling))add(e.nextElementSibling.innerText);\n const p=e.parentElement;if(p&&p.children.length===2){let other=[...p.children].find(x=>x!==e);if(vis(other))add(other.innerText);}\n}\nif(Array.isArray(window.__history234Serials))for(const s of window.__history234Serials)add(s);\nreturn JSON.stringify({sn:values.size===1?[...values.values()][0]:''});\n})()";
 static String serial(String s){s=s==null?"":s.trim();return s.matches("(?i)[a-z0-9][a-z0-9._-]{3,63}")&&!s.matches("(?i)(undefined|null|unknown|none|na|0000+)")?s:"";}
 static JSONArray raw(Activity a,String k){try{return new JSONArray(a.getSharedPreferences(PREF,0).getString(k,"[]"));}catch(Exception ex){return new JSONArray();}}
 static void migrate(Activity a){
   SharedPreferences pref=a.getSharedPreferences(PREF,0);if(pref.getBoolean("serial_only_234",false))return;
   JSONArray saved=raw(a,"records"),pending=raw(a,"pending"),out=new JSONArray(),missing=new JSONArray();
   ArrayList<JSONObject> entries=new ArrayList<>();for(JSONArray arr:new JSONArray[]{saved,pending})for(int i=0;i<arr.length();i++){JSONObject o=arr.optJSONObject(i);if(o!=null)entries.add(o);}
   entries.sort((x,y)->Long.compare(x.optLong("date"),y.optLong("date")));
   Set<String> seen=new HashSet<>();ArrayList<JSONObject> unique=new ArrayList<>();
   for(JSONObject o:entries){String s=serial(o.optString("sn"));JSONObject clean=make(s,o.optString("login"),o.optLong("date"));if(s.isEmpty())missing.put(clean);else if(seen.add(s.toUpperCase(Locale.ROOT)))unique.add(clean);}
   for(int i=unique.size()-1;i>=0;i--)out.put(unique.get(i));
   pref.edit().putString("records",out.toString()).putString("pending",missing.toString()).putBoolean("serial_only_234",true).apply();
 }
 static JSONArray read(Activity a,String k){migrate(a);return raw(a,k);}
 static void persist(Activity a,String k,JSONArray arr){a.getSharedPreferences(PREF,0).edit().putString(k,arr.toString()).apply();}
 static boolean duplicate(JSONArray a,String sn){String s=serial(sn);if(s.isEmpty())return false;for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&s.equalsIgnoreCase(serial(o.optString("sn"))))return true;}return false;}
 static JSONObject make(String sn,String login,long date){try{return new JSONObject().put("sn",sn).put("login",login).put("date",date);}catch(Exception e){return new JSONObject();}}
 static void prepend(Activity a,String k,JSONObject item){JSONArray old=read(a,k),out=new JSONArray();out.put(item);for(int i=0;i<old.length();i++)out.put(old.opt(i));persist(a,k,out);}
 static void remove(Activity a,String k,int index){JSONArray old=read(a,k),out=new JSONArray();for(int i=0;i<old.length();i++)if(i!=index)out.put(old.opt(i));persist(a,k,out);}
 static final class Session {
  final Activity a;String sn="",login="";boolean done=false,taken=false;
  Session(Activity a){this.a=a;}
  void reset(String login){this.login=login;sn="";done=taken=false;}
  void capture(WebView web,Handler clock,String host,boolean hw,BooleanSupplier current,Runnable finished){
   if(taken){finished.run();return;}taken=true;
   ConnectivityManager cm=(ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
   final Network network=cm==null?null:cm.getBoundNetworkForProcess();
   BooleanSupplier valid=()->{if(!current.getAsBoolean()||a.isDestroyed()||a.isFinishing())return false;try{return network!=null&&network.equals(cm.getBoundNetworkForProcess())&&host.equals(Uri.parse(web.getUrl()).getHost());}catch(Exception e){return false;}};
   final boolean[] ended={false};Runnable end=()->{if(!ended[0]){ended[0]=true;if(current.getAsBoolean())finished.run();}};
   clock.postDelayed(end,4600);
   if(!valid.getAsBoolean()){end.run();return;}
   if(hw)web.evaluateJavascript("(function(){window.__history234Serials=[];fetch('/api/system/deviceinfo',{credentials:'same-origin',cache:'no-store',redirect:'error'}).then(r=>r.ok?r.json():null).then(j=>{const a=[];function scan(o,d){if(!o||typeof o!=='object'||Array.isArray(o)||d>3)return;for(let k of Object.keys(o)){const key=k.replace(/[^a-z0-9]/gi,'');if(/^(serialnumber|serialno|serialnum|deviceserialnumber|devicesn|sn|gponserialnumber|gponsn)$/i.test(key)&&typeof o[k]==='string')a.push(o[k]);else if(/^(deviceinfo|device|systeminfo|data|result)$/i.test(key))scan(o[k],d+1);}}scan(j,0);window.__history234Serials=a;}).catch(()=>{});})()",null);
   else web.evaluateJavascript("(function(){if(document.querySelectorAll('#advanced').length===1){let a=document.getElementById('advanced');if(a.getClientRects().length&&!a.classList.contains('selected'))a.click();}})()",null);
   final int[] attempts={0};final boolean[] clicked={false};Runnable poll=new Runnable(){public void run(){
    if(ended[0])return;if(!valid.getAsBoolean()){end.run();return;}if(attempts[0]++>=12){end.run();return;}
    if(!hw&&!clicked[0])web.evaluateJavascript("(function(){const a=[...document.querySelectorAll('a[id^=ml1-status-]')].filter(e=>e.getClientRects().length);if(a.length!==1)return false;a[0].click();return true;})()",r->{if("true".equals(r))clicked[0]=true;});
    web.evaluateJavascript(IDENTITY,r->{if(ended[0]||!valid.getAsBoolean())return;try{JSONObject o=new JSONObject(new JSONArray("["+r+"]").getString(0));String s=serial(o.optString("sn"));if(!s.isEmpty())sn=s;}catch(Exception ex){}if(!sn.isEmpty())end.run();else clock.postDelayed(this,320);});
   }};clock.postDelayed(poll,hw?300:550);
  }
  void save(){if(done||login.isEmpty())return;done=true;JSONArray saved=read(a,"records");if(!duplicate(saved,sn)){
   JSONObject item=make(sn,login,System.currentTimeMillis());
   if(!sn.isEmpty())prepend(a,"records",item);else prepend(a,"pending",item);
   }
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
   if(pending.length()>0){TextView title=line(a,"Identificação pendente",16,true);title.setPadding(0,dp(a,16),0,dp(a,6));layout.addView(title);layout.addView(line(a,"Informe o número de série da etiqueta para completar o registro.",13,false));for(int i=0;i<pending.length();i++){JSONObject o=pending.optJSONObject(i);if(o!=null)addCard(a,layout,o,true,i,d);}}
   d.show();
 }
 static void addCard(Activity a,LinearLayout layout,JSONObject o,boolean pending,int i,AlertDialog d){
   LinearLayout row=new LinearLayout(a);row.setOrientation(1);row.setPadding(0,dp(a,12),0,dp(a,12));
   row.addView(line(a,o.optString("login"),17,true));row.addView(line(a,"Número de série: "+(o.optString("sn").isEmpty()?"Não identificado":o.optString("sn")),14,false));row.addView(line(a,"Data: "+day(o.optLong("date")),14,false));if(pending){Button b=new Button(a);b.setText("Completar identificação");row.addView(b);b.setOnClickListener(v->edit(a,o,i,d));}layout.addView(row);View sep=new View(a);sep.setBackgroundColor(0x33808a99);layout.addView(sep,new LinearLayout.LayoutParams(-1,dp(a,1)));
 }
 static void edit(Activity a,JSONObject o,int index,AlertDialog parent){
   LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(a,20),0,dp(a,20),0);
   EditText s=new EditText(a);s.setSingleLine();s.setHint("Número de série");s.setText(o.optString("sn"));p.addView(s);
   AlertDialog d=new AlertDialog.Builder(a).setTitle("Identificação do equipamento").setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{String ss=serial(s.getText().toString());if(ss.isEmpty()){s.setError("Informe o número de série");return;}JSONArray records=read(a,"records");if(duplicate(records,ss)){remove(a,"pending",index);Toast.makeText(a,"Equipamento já registrado.",Toast.LENGTH_SHORT).show();}else{prepend(a,"records",make(ss,o.optString("login"),o.optLong("date")));remove(a,"pending",index);}d.dismiss();parent.dismiss();show(a);}));d.show();
 }
}
