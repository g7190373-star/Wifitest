package br.com.wificonfig;

import android.app.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.Locale;

public final class AccessAdminActivity extends Activity {
    private static final int BG=0xff081426,PANEL=0xff10263c,BLUE=0xff40bff5,INK=0xffedfbff,MUTED=0xffa4b9ce;
    private LinearLayout root,body;private TextView status; private EditText code;private Button login;private AccessControl access;private String session="";private boolean busy=false,closed=false; private final Handler timer=new Handler(Looper.getMainLooper()); private final Runnable autoRefresh=new Runnable(){public void run(){if(!closed&&!session.isEmpty())refreshList();if(!closed)timer.postDelayed(this,15000);}};
    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable box(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(14));g.setStroke(dp(1),0xff245273);return g;}
    TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    void add(LinearLayout l,View v,int top,int height){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);l.addView(v,p);}
    Button button(String s,Runnable cb){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(15);b.setTextColor(INK);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff135e98));b.setOnClickListener(v->cb.run());return b;}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);access=AccessControl.get(this);showLogin();}
    private void base(){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);root=col();root.setPadding(dp(20),dp(18),dp(20),dp(22));scroll.addView(root);setContentView(scroll);scroll.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);}return i;});add(root,button("‹  Configurações",this::finish),0,48);body=col();add(root,body,14,-2);}
    private final class SecurityMark extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); long start=SystemClock.elapsedRealtime();
        SecurityMark(){super(AccessAdminActivity.this);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.38f;Path path=new Path();for(int i=0;i<5;i++){double a=-Math.PI/2+i*2*Math.PI/5;float px=x+(float)Math.cos(a)*r,py=y+(float)Math.sin(a)*r;if(i==0)path.moveTo(px,py);else path.lineTo(px,py);}path.close();p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(BLUE);c.drawPath(path,p);p.setAlpha((int)(115+100*Math.sin((SystemClock.elapsedRealtime()-start)/500.0)));c.drawCircle(x,y,r*.56f,p);p.setAlpha(255);p.setStyle(Paint.Style.FILL);c.drawRoundRect(x-r*.24f,y-r*.04f,x+r*.24f,y+r*.31f,dp(3),dp(3),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(3));c.drawArc(x-r*.16f,y-r*.29f,x+r*.16f,y+r*.08f,180,180,false,p);if(isShown())postInvalidateDelayed(60);}
    }
    private void showLogin(){
        session="";base();add(body,new SecurityMark(),8,136);
        TextView title=text("ACESSO RESTRITO",24,INK,true);title.setGravity(Gravity.CENTER);add(body,title,0,-2);
        TextView sub=text("WI-FI CONFIG • ADMINISTRAÇÃO",12,BLUE,true);sub.setGravity(Gravity.CENTER);add(body,sub,6,-2);
        code=new EditText(this);code.setSingleLine(true);code.setTextSize(23);code.setGravity(Gravity.CENTER);code.setTypeface(Typeface.MONOSPACE);code.setTextColor(INK);code.setHintTextColor(MUTED);code.setHint("XXXX-XXXX-XXXX");code.setPadding(dp(10),dp(13),dp(10),dp(13));code.setBackground(box(PANEL));code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);code.setTransformationMethod(PasswordTransformationMethod.getInstance());code.setSaveEnabled(false);
        code.addTextChangedListener(new TextWatcher(){boolean edit=false;public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){}public void afterTextChanged(Editable s){if(edit)return;String raw=s.toString().toUpperCase(Locale.ROOT).replaceAll("[^23456789A-HJ-NP-Z]","");if(raw.length()>12)raw=raw.substring(0,12);String f=raw.length()>8?raw.substring(0,4)+"-"+raw.substring(4,8)+"-"+raw.substring(8):raw.length()>4?raw.substring(0,4)+"-"+raw.substring(4):raw;if(!f.equals(s.toString())){edit=true;code.setText(f);code.setSelection(f.length());edit=false;}}});
        add(body,code,28,64);login=button("AUTENTICAR ACESSO",this::authenticate);add(body,login,15,54);status=text("A conexão com a internet é necessária.",14,MUTED,false);status.setGravity(Gravity.CENTER);add(body,status,14,-2);
    }
    private void authenticate(){
        if(busy)return;String value=code.getText().toString().replace("-","");if(value.length()!=12){status.setText("Informe os 12 caracteres do código.");return;}
        busy=true;login.setEnabled(false);status.setText("Validando credencial…");JSONObject a=new JSONObject();try{a.put("code",value);}catch(Exception ignored){}code.setText("");
        access.request("admin_login",a,r->{if(closed)return;busy=false;login.setEnabled(true);String s=r.optString("status");if("approved".equals(s)&&r.optString("session").length()==64){session=r.optString("session");showDashboard();}else status.setText("rate_limited".equals(s)?"Limite de tentativas. Aguarde 5 minutos.":"denied".equals(s)?"Código de acesso inválido.":"Não foi possível validar. Verifique a internet.");});
    }
    private JSONObject sessionArgs(){JSONObject j=new JSONObject();try{j.put("session",session);}catch(Exception ignored){}return j;}
    private void showDashboard(){base();add(body,text("Administração",27,INK,true),6,-2);add(body,text("Gerencie aparelhos autorizados",14,MUTED,false),6,-2);add(body,button("Atualizar usuários",this::refreshList),14,48);add(body,button("Encerrar sessão",()->{access.request("logout",sessionArgs(),null);showLogin();}),8,48);status=text("Carregando usuários…",14,MUTED,false);add(body,status,12,-2);refreshList();}
    private void refreshList(){
        if(busy||session.isEmpty())return;busy=true;status.setText("Consultando usuários…");
        access.request("list",sessionArgs(),r->{if(closed)return;busy=false;if("denied".equals(r.optString("status"))){showLogin();status.setText("Sessão encerrada. Autentique novamente.");return;}if(!"ok".equals(r.optString("status"))){status.setText("Sem conexão com o servidor.");return;}JSONArray rows=r.optJSONArray("devices");display(rows==null?new JSONArray():rows);});
    }
    private void display(JSONArray rows){
        while(body.getChildCount()>5)body.removeViewAt(body.getChildCount()-1);
        int approved=0,pending=0,blocked=0,requests=0;
        for(int i=0;i<rows.length();i++){JSONObject j=rows.optJSONObject(i);if(j==null)continue;if(!j.isNull("unlock_requested_at"))requests++;switch(j.optString("status")){case "approved":approved++;break;case "pending":pending++;break;case "blocked":blocked++;break;}}
        status.setText(rows.length()+" aparelhos  •  "+approved+" liberados  •  "+pending+" pendentes  •  "+blocked+" bloqueados  •  "+requests+" pedidos de desbloqueio");
        for(int pass=0;pass<2;pass++)for(int i=0;i<rows.length();i++){
            JSONObject j=rows.optJSONObject(i);if(j==null||(pass==0)==j.isNull("unlock_requested_at"))continue;if(j==null)continue;boolean owner=j.optBoolean("owner");String st=j.optString("status");LinearLayout card=col();card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setBackground(box(PANEL));
            add(card,text(j.optString("name")+(owner?"  ·  Admin":""),19,INK,true),0,-2);
            add(card,text(j.optString("device")+"  •  v"+j.optString("version"),13,MUTED,false),6,-2);
            if(!j.isNull("unlock_requested_at"))add(card,text("SOLICITAÇÃO DE DESBLOQUEIO",14,0xffffd270,true),8,-2);
            add(card,text("approved".equals(st)?"LIBERADO":"pending".equals(st)?"AGUARDANDO":"BLOQUEADO",13,"approved".equals(st)?0xff64dda1:"pending".equals(st)?0xffffd270:0xffff8080,true),7,-2);
            String seen=j.optString("last_seen");try{seen=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",new Locale("pt","BR")).format(java.util.Date.from(java.time.OffsetDateTime.parse(seen).toInstant()));}catch(Exception ignored){}
            add(card,text("Último acesso: "+seen+"\nAberturas online: "+j.optLong("opens"),13,MUTED,false),6,-2);
            if(!owner){String desired="approved".equals(st)?"blocked":"approved";add(card,button("blocked".equals(desired)?"Bloquear acesso":"Liberar acesso",()->new AlertDialog.Builder(this).setTitle("blocked".equals(desired)?"Bloquear aparelho?":"Liberar aparelho?").setMessage(j.optString("name")).setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,w)->change(j.optString("id"),desired)).show()),10,46);}
            add(body,card,10,-2);
        }
    }
    private void change(String id,String desired){if(busy)return;busy=true;JSONObject j=sessionArgs();try{j.put("id",id).put("status",desired);}catch(Exception ignored){}access.request("set_status",j,r->{if(closed)return;busy=false;if("ok".equals(r.optString("status")))refreshList();else status.setText("Não foi possível alterar o acesso.");});}
    @Override protected void onResume(){super.onResume();timer.removeCallbacks(autoRefresh);timer.postDelayed(autoRefresh,15000);}
    @Override protected void onPause(){timer.removeCallbacks(autoRefresh);super.onPause();}
    @Override protected void onDestroy(){closed=true;timer.removeCallbacks(autoRefresh);if(!session.isEmpty())access.request("logout",sessionArgs(),null);session="";super.onDestroy();}
}
