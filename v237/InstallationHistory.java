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
 static final String[] MODELS={"TP-Link XX530V","TP-Link XC220-G3","Huawei AX2 (WS7001)"};
 static String modelName(String s){for(String m:MODELS)if(m.equals(s))return m;return "";}
 static final String IDENTITY="(function(){\nconst key=s=>String(s||'').normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]/g,'');\nconst isKey=k=>/^(serialnumber|serialno|serialnum|snnumber|deviceserialnumber|devicesn|sn|numerodeserie|numerodeserial|serial|numeroserie|numerodeserieont|ontserialnumber|gponserialnumber|gponsn|serienumber)$/.test(key(k));\nconst values=new Map();\nfunction add(v){v=String(v??'').trim();if(/^[a-z0-9][a-z0-9._-]{3,63}$/i.test(v)&&!/^(undefined|null|unknown|na|none|0000+)$/i.test(v))values.set(v.toUpperCase(),v);}\nconst vis=e=>e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden';\nfor(const e of document.querySelectorAll('[id]'))if(vis(e)&&isKey(e.id)&&!['INPUT','TEXTAREA','SELECT'].includes(e.tagName))add(e.textContent);\nfor(const e of document.querySelectorAll('label,dt,th,td,span,div,p')){\n if(!vis(e)||e.children.length>1)continue;\n const t=(e.innerText||'').trim(),parts=t.match(/^([^:：]+)[:：]\\s*(\\S+)$/);if(parts&&isKey(parts[1]))add(parts[2]);\n if(!isKey(t))continue;\n if(e.nextElementSibling&&vis(e.nextElementSibling))add(e.nextElementSibling.innerText);\n const p=e.parentElement;if(p&&p.children.length===2){let other=[...p.children].find(x=>x!==e);if(vis(other))add(other.innerText);}\n}\nif(Array.isArray(window.__history234Serials))for(const s of window.__history234Serials)add(s);\nreturn JSON.stringify({sn:values.size===1?[...values.values()][0]:''});\n})()";
 static String serial(String s){s=s==null?"":s.trim();return s.matches("(?i)[a-z0-9][a-z0-9._-]{3,63}")&&!s.matches("(?i)(undefined|null|unknown|none|na|0000+)")?s:"";}
 static JSONArray raw(Activity a,String k){try{return new JSONArray(a.getSharedPreferences(PREF,0).getString(k,"[]"));}catch(Exception ex){return new JSONArray();}}
 static void migrate(Activity a){
   SharedPreferences pref=a.getSharedPreferences(PREF,0);if(pref.getBoolean("serial_only_234",false))return;
   JSONArray saved=raw(a,"records"),pending=raw(a,"pending"),out=new JSONArray(),missing=new JSONArray();
   ArrayList<JSONObject> entries=new ArrayList<>();for(JSONArray arr:new JSONArray[]{saved,pending})for(int i=0;i<arr.length();i++){JSONObject o=arr.optJSONObject(i);if(o!=null)entries.add(o);}
   entries.sort((x,y)->Long.compare(x.optLong("date"),y.optLong("date")));
   Set<String> seen=new HashSet<>();ArrayList<JSONObject> unique=new ArrayList<>();
   for(JSONObject o:entries){String s=serial(o.optString("sn"));JSONObject clean=make(s,o.optString("login"),o.optLong("date"),o.optString("model"));if(s.isEmpty())missing.put(clean);else if(seen.add(s.toUpperCase(Locale.ROOT)))unique.add(clean);}
   for(int i=unique.size()-1;i>=0;i--)out.put(unique.get(i));
   pref.edit().putString("records",out.toString()).putString("pending",missing.toString()).putBoolean("serial_only_234",true).apply();
 }
 static JSONArray read(Activity a,String k){migrate(a);return raw(a,k);}
 static void persist(Activity a,String k,JSONArray arr){a.getSharedPreferences(PREF,0).edit().putString(k,arr.toString()).apply();}
 static boolean duplicate(JSONArray a,String sn){String s=serial(sn);if(s.isEmpty())return false;for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&s.equalsIgnoreCase(serial(o.optString("sn"))))return true;}return false;}
 static JSONObject make(String sn,String login,long date,String model){try{return new JSONObject().put("sn",sn).put("login",login).put("date",date).put("model",modelName(model));}catch(Exception e){return new JSONObject();}}
 static void prepend(Activity a,String k,JSONObject item){JSONArray old=read(a,k),out=new JSONArray();out.put(item);for(int i=0;i<old.length();i++)out.put(old.opt(i));persist(a,k,out);}
 static void remove(Activity a,String k,int index){JSONArray old=read(a,k),out=new JSONArray();for(int i=0;i<old.length();i++)if(i!=index)out.put(old.opt(i));persist(a,k,out);}
 static final class Session {
  final Activity a;final String model;String sn="",login="";boolean done=false,taken=false;
  Session(Activity a,String model){this.a=a;this.model=modelName(model);}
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
   JSONObject item=make(sn,login,System.currentTimeMillis(),model);
   if(!sn.isEmpty())prepend(a,"records",item);else prepend(a,"pending",item);
   }
   login="";
  }
 }
 static int dp(Activity a,int n){return (int)(n*a.getResources().getDisplayMetrics().density+.5f);}
 static boolean dark(Activity a){return a.getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);}
 static android.graphics.drawable.GradientDrawable cardBg(Activity a){android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setColor(dark(a)?0xff15243a:0xffffffff);g.setCornerRadius(dp(a,13));g.setStroke(dp(a,1),dark(a)?0xff30445f:0xffdce6f2);return g;}
 static TextView line(Activity a,String s,int size,boolean strong){TextView v=new TextView(a);v.setText(s);v.setTextSize(size);v.setTextColor(dark(a)?0xffedf5ff:0xff102441);v.setTypeface(android.graphics.Typeface.create(strong?"sans-serif-medium":"sans-serif",android.graphics.Typeface.NORMAL));v.setTextIsSelectable(true);return v;}
 static void field(Activity a,LinearLayout card,String label,String value,boolean first){
   LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.TOP);
   TextView name=line(a,label,13,true);name.setTextColor(dark(a)?0xffa9bad0:0xff536981);name.setTextIsSelectable(false);
   row.addView(name,new LinearLayout.LayoutParams(dp(a,58),-2));
   TextView val=line(a,value,first?15:14,first);val.setPadding(dp(a,10),0,0,0);row.addView(val,new LinearLayout.LayoutParams(0,-2,1));
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(a,first?0:9);card.addView(row,lp);
 }
 static String day(long d){return new SimpleDateFormat("dd/MM/yyyy",new Locale("pt","BR")).format(new Date(d));}
 static void show(Activity a){
   JSONArray saved=read(a,"records"),pending=read(a,"pending");
   AppVisuals visual=new AppVisuals(a);LinearLayout panel=visual.column();panel.setBackground(visual.surface(visual.base,visual.edge,23));panel.setClipToOutline(true);
   ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);LinearLayout layout=visual.column();layout.setPadding(dp(a,14),dp(a,14),dp(a,14),dp(a,4));scroll.addView(layout);
   AlertDialog d=new AlertDialog.Builder(a).setView(panel).create();
   panel.addView(visual.header("Histórico de configuração","history",null),new LinearLayout.LayoutParams(-1,-2));
   panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
   LinearLayout footer=visual.column();footer.setPadding(dp(a,14),dp(a,5),dp(a,14),dp(a,14));footer.addView(visual.action("Fechar",()->d.dismiss(),false));panel.addView(footer,new LinearLayout.LayoutParams(-1,-2));
   if(saved.length()==0&&pending.length()==0)layout.addView(line(a,"Nenhuma instalação registrada.",15,false));
   for(int i=0;i<saved.length();i++){JSONObject o=saved.optJSONObject(i);if(o!=null)addCard(a,layout,o,false,i,d);}
   if(pending.length()>0){TextView title=line(a,"Identificação pendente",16,true);title.setPadding(0,dp(a,16),0,dp(a,6));layout.addView(title);layout.addView(line(a,"Informe o número de série da etiqueta para completar o registro.",13,false));for(int i=0;i<pending.length();i++){JSONObject o=pending.optJSONObject(i);if(o!=null)addCard(a,layout,o,true,i,d);}}
   d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);int width=Math.min(dp(a,440),a.getResources().getDisplayMetrics().widthPixels-dp(a,28));int height=Math.min(dp(a,650),a.getResources().getDisplayMetrics().heightPixels-dp(a,94));d.getWindow().setLayout(width,height);}
 }
 static void addCard(Activity a,LinearLayout layout,JSONObject o,boolean pending,int i,AlertDialog d){
   LinearLayout row=new LinearLayout(a);row.setOrientation(1);row.setPadding(dp(a,13),dp(a,13),dp(a,13),dp(a,13));row.setBackground(cardBg(a));
   field(a,row,"Login",o.optString("login"),true);
   field(a,row,"SN",o.optString("sn").isEmpty()?"Não identificado":o.optString("sn"),false);
   String model=modelName(o.optString("model"));
   field(a,row,"Modelo",model.isEmpty()?"Não informado":model,false);
   field(a,row,"Data",day(o.optLong("date")),false);
   if(model.isEmpty()){AppVisuals v=new AppVisuals(a);v.add(row,v.action("Informar modelo",()->chooseModel(a,o,pending,i,d),false),10);}
   if(pending){AppVisuals v=new AppVisuals(a);v.add(row,v.action("Completar identificação",()->edit(a,o,i,d),true),10);}
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(a,10);layout.addView(row,lp);
 }
 static void chooseModel(Activity a,JSONObject o,boolean pending,int index,AlertDialog parent){
   new AlertDialog.Builder(a).setTitle("Modelo do equipamento").setItems(MODELS,(dialog,which)->{
     String k=pending?"pending":"records";JSONArray old=read(a,k),out=new JSONArray();
     for(int i=0;i<old.length();i++)out.put(i==index?make(o.optString("sn"),o.optString("login"),o.optLong("date"),MODELS[which]):old.opt(i));
     persist(a,k,out);parent.dismiss();show(a);
   }).setNegativeButton("Cancelar",null).show();
 }
 static void edit(Activity a,JSONObject o,int index,AlertDialog parent){
   LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(a,20),0,dp(a,20),0);
   EditText s=new EditText(a);s.setSingleLine();s.setHint("Número de série");s.setText(o.optString("sn"));p.addView(s);
   AlertDialog d=new AlertDialog.Builder(a).setTitle("Identificação do equipamento").setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{String ss=serial(s.getText().toString());if(ss.isEmpty()){s.setError("Informe o número de série");return;}JSONArray records=read(a,"records");if(duplicate(records,ss)){remove(a,"pending",index);Toast.makeText(a,"Equipamento já registrado.",Toast.LENGTH_SHORT).show();}else{prepend(a,"records",make(ss,o.optString("login"),o.optLong("date"),o.optString("model")));remove(a,"pending",index);}d.dismiss();parent.dismiss();show(a);}));d.show();
 }
}
