package br.com.wificonfig;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.BooleanSupplier;

final class InstallationHistory {
 static final String PREF="installation_history_233";
 static final String[] MODELS={"TP-Link XX530V","TP-Link XC220-G3","Huawei AX2 (WS7001)","Intelbras W6-1500"};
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
 static String displaySerial(JSONObject o){String sn=serial(o.optString("sn"));return sn.isEmpty()?"Não identificado":sn;}
 static String displayModel(JSONObject o){String model=modelName(o.optString("model"));return model.isEmpty()?"Não informado":model;}
 static String searchable(String value){return java.text.Normalizer.normalize(value==null?"":value,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);}
 static boolean matches(JSONObject o,String query){
   String q=searchable(query).trim();if(q.isEmpty())return true;
   String[] fields={searchable(o.optString("login")),searchable(displaySerial(o)),searchable(displayModel(o))};
   for(String term:q.split("\\s+")){boolean found=false;for(String f:fields)if(f.contains(term)){found=true;break;}if(!found)return false;}return true;
 }
 static String summaryField(String value){return value.replaceAll("[\\r\\n\\t]+"," ").trim();}
 static String summary(JSONObject o){return "Login: "+summaryField(o.optString("login"))+"\nSN: "+displaySerial(o)+"\nModelo: "+displayModel(o)+"\nData: "+day(o.optLong("date"));}
 static void copySummary(Activity a,JSONObject o){
   try{ClipboardManager clipboard=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);if(clipboard==null){Toast.makeText(a,"Não foi possível copiar o resumo.",Toast.LENGTH_SHORT).show();return;}
     ClipData clip=ClipData.newPlainText("Resumo da configuração",summary(o));
     // Prevent system clipboard previews of the subscriber/project identifiers on supported Android versions.
     if(Build.VERSION.SDK_INT>=33){PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}
     clipboard.setPrimaryClip(clip);if(Build.VERSION.SDK_INT<33)Toast.makeText(a,"Resumo copiado.",Toast.LENGTH_SHORT).show();
   }catch(Exception e){Toast.makeText(a,"Não foi possível copiar o resumo.",Toast.LENGTH_SHORT).show();}
 }
 static void show(Activity a){show(a,"");}
 static void show(Activity a,String initialQuery){
   JSONArray saved=read(a,"records"),pending=read(a,"pending");
   AppVisuals visual=new AppVisuals(a);LinearLayout panel=visual.column();panel.setBackground(visual.surface(visual.base,visual.edge,23));panel.setClipToOutline(true);
   panel.setFocusableInTouchMode(true);
   ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);LinearLayout layout=visual.column();layout.setPadding(dp(a,14),dp(a,14),dp(a,14),dp(a,4));scroll.addView(layout);
   AlertDialog d=new AlertDialog.Builder(a).setView(panel).create();
   panel.addView(visual.header("Histórico de configuração","history",null),new LinearLayout.LayoutParams(-1,-2));
   LinearLayout searchBox=visual.column();searchBox.setPadding(dp(a,14),dp(a,12),dp(a,14),0);
   EditText search=new EditText(a);search.setSingleLine(true);search.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);search.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);search.setSaveEnabled(false);
   search.setTextSize(14);search.setTextColor(visual.ink);search.setHintTextColor(visual.muted);search.setHint("Buscar por login, SN ou modelo");
   search.setContentDescription("Buscar por login, SN ou modelo");search.setPadding(dp(a,13),0,dp(a,13),0);search.setMinHeight(dp(a,48));search.setBackground(visual.surface(visual.paper,visual.edge,13));
   searchBox.addView(search,new LinearLayout.LayoutParams(-1,-2));panel.addView(searchBox,new LinearLayout.LayoutParams(-1,-2));
   panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
   LinearLayout footer=visual.column();footer.setPadding(dp(a,14),dp(a,5),dp(a,14),dp(a,14));footer.addView(visual.action("Fechar",()->d.dismiss(),false));panel.addView(footer,new LinearLayout.LayoutParams(-1,-2));
   search.setText(initialQuery==null?"":initialQuery);search.setSelection(search.length());
   Runnable filter=()->{populate(a,layout,saved,pending,search.getText().toString(),d);scroll.scrollTo(0,0);};
   search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}public void afterTextChanged(Editable e){}});
   filter.run();panel.requestFocus();
   d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);int width=Math.min(dp(a,440),a.getResources().getDisplayMetrics().widthPixels-dp(a,28));int height=Math.min(dp(a,650),a.getResources().getDisplayMetrics().heightPixels-dp(a,94));d.getWindow().setLayout(width,height);d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
 }
 static void populate(Activity a,LinearLayout layout,JSONArray saved,JSONArray pending,String query,AlertDialog d){
   layout.removeAllViews();int found=0;
   for(int i=0;i<saved.length();i++){JSONObject o=saved.optJSONObject(i);if(o!=null&&matches(o,query)){addCard(a,layout,o,false,i,d,query);found++;}}
   boolean pendingHeader=false;
   for(int i=0;i<pending.length();i++){JSONObject o=pending.optJSONObject(i);if(o==null||!matches(o,query))continue;
     if(!pendingHeader){TextView title=line(a,"Identificação pendente",16,true);title.setPadding(0,dp(a,16),0,dp(a,6));layout.addView(title);layout.addView(line(a,"Informe o número de série da etiqueta para completar o registro.",13,false));pendingHeader=true;}
     addCard(a,layout,o,true,i,d,query);found++;
   }
   if(found==0){layout.addView(line(a,saved.length()==0&&pending.length()==0?"Nenhuma instalação registrada.":"Nenhum registro encontrado.",15,false));}
 }
 static void addCard(Activity a,LinearLayout layout,JSONObject o,boolean pending,int i,AlertDialog d,String query){
   LinearLayout row=new LinearLayout(a);row.setOrientation(1);row.setPadding(dp(a,13),dp(a,13),dp(a,13),dp(a,13));row.setBackground(cardBg(a));
   field(a,row,"Login",o.optString("login"),true);
   field(a,row,"SN",displaySerial(o),false);
   String model=modelName(o.optString("model"));
   field(a,row,"Modelo",displayModel(o),false);
   field(a,row,"Data",day(o.optLong("date")),false);
   AppVisuals v=new AppVisuals(a);
   if(model.isEmpty())v.add(row,v.action("Informar modelo",()->chooseModel(a,o,pending,i,d,query),false),10);
   if(pending)v.add(row,v.action("Completar identificação",()->edit(a,o,i,d,query),true),10);
   v.add(row,v.action("Copiar resumo",()->copySummary(a,o),false),10);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(a,10);layout.addView(row,lp);
 }
 static void chooseModel(Activity a,JSONObject o,boolean pending,int index,AlertDialog parent,String query){
   new AlertDialog.Builder(a).setTitle("Modelo do equipamento").setItems(MODELS,(dialog,which)->{
     String k=pending?"pending":"records";JSONArray old=read(a,k),out=new JSONArray();
     for(int i=0;i<old.length();i++)out.put(i==index?make(o.optString("sn"),o.optString("login"),o.optLong("date"),MODELS[which]):old.opt(i));
     persist(a,k,out);parent.dismiss();show(a,query);
   }).setNegativeButton("Cancelar",null).show();
 }
 static void edit(Activity a,JSONObject o,int index,AlertDialog parent,String query){
   LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(a,20),0,dp(a,20),0);
   EditText s=new EditText(a);s.setSingleLine();s.setHint("Número de série");s.setText(o.optString("sn"));p.addView(s);
   AlertDialog d=new AlertDialog.Builder(a).setTitle("Identificação do equipamento").setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{String ss=serial(s.getText().toString());if(ss.isEmpty()){s.setError("Informe o número de série");return;}JSONArray records=read(a,"records");if(duplicate(records,ss)){remove(a,"pending",index);Toast.makeText(a,"Equipamento já registrado.",Toast.LENGTH_SHORT).show();}else{prepend(a,"records",make(ss,o.optString("login"),o.optLong("date"),o.optString("model")));remove(a,"pending",index);}d.dismiss();parent.dismiss();show(a,query);}));d.show();
 }
}

