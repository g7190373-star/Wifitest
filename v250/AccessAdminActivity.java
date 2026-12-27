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
    private static final int BG=0xff091322,PANEL=0xff132236,BLUE=0xff62b8ff,INK=0xfff2f6fc,MUTED=0xff9aadc4;
    private LinearLayout root,body;private TextView status; private EditText code;private Button login;private AccessControl access;private String session="";private boolean busy=false,closed=false,foreground=false; private LinearLayout stats,cards,filters;private TextView totalTile,approvedTile,pendingTile,blockedTile,requestBanner;private Button refreshButton;private JSONArray currentRows=new JSONArray(); private String filter="Todos",lastWatermark="",searchText=""; private final Handler timer=new Handler(Looper.getMainLooper()); private final Runnable autoRefresh=new Runnable(){public void run(){if(!closed&&!session.isEmpty())refreshList();if(!closed)timer.postDelayed(this,15000);}};
    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable box(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(14));g.setStroke(dp(1),0xff2a3d55);return g;}
    TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    void add(LinearLayout l,View v,int top,int height){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);l.addView(v,p);}
    Button button(String s,Runnable cb){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(14);b.setTextColor(INK);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setStateListAnimator(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),box(0xff195a99),null));b.setPadding(dp(12),0,dp(12),0);b.setOnClickListener(v->cb.run());return b;}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);access=AccessControl.get(this);session=access.adminSession();if(session.isEmpty())showLogin();else showDashboard();}
    private void base(){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);root=col();root.setPadding(dp(18),dp(14),dp(18),dp(22));scroll.addView(root);setContentView(scroll);scroll.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);}return i;});LinearLayout nav=horizontal();add(root,nav,0,44);
        TextView back=text("‹  Configurações",15,BLUE,true);back.setGravity(Gravity.CENTER_VERTICAL);nav.addView(back,new LinearLayout.LayoutParams(0,-1,1));back.setOnClickListener(v->finish());
        TextView brand=text("Wi-Fi Config",12,MUTED,true);nav.addView(brand,new LinearLayout.LayoutParams(-2,-2));
        body=col();add(root,body,14,-2);}
    private final class SecurityMark extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); long start=SystemClock.elapsedRealtime();
        SecurityMark(){super(AccessAdminActivity.this);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.38f;Path path=new Path();for(int i=0;i<5;i++){double a=-Math.PI/2+i*2*Math.PI/5;float px=x+(float)Math.cos(a)*r,py=y+(float)Math.sin(a)*r;if(i==0)path.moveTo(px,py);else path.lineTo(px,py);}path.close();p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(BLUE);c.drawPath(path,p);p.setAlpha((int)(115+100*Math.sin((SystemClock.elapsedRealtime()-start)/500.0)));c.drawCircle(x,y,r*.56f,p);p.setAlpha(255);p.setStyle(Paint.Style.FILL);c.drawRoundRect(x-r*.24f,y-r*.04f,x+r*.24f,y+r*.31f,dp(3),dp(3),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(3));c.drawArc(x-r*.16f,y-r*.29f,x+r*.16f,y+r*.08f,180,180,false,p);if(isShown())postInvalidateDelayed(60);}
    }
    private void showLogin(){
        session="";base();add(body,new SecurityMark(),8,154);
        TextView title=text("Acesso administrativo",26,INK,true);title.setGravity(Gravity.CENTER);add(body,title,0,-2);
        TextView sub=text("AUTENTICAÇÃO SEGURA",12,BLUE,true);sub.setGravity(Gravity.CENTER);add(body,sub,6,-2);
        code=new EditText(this);code.setSingleLine(true);code.setTextSize(23);code.setGravity(Gravity.CENTER);code.setTypeface(Typeface.MONOSPACE);code.setTextColor(INK);code.setHintTextColor(MUTED);code.setHint("XXXX-XXXX-XXXX");code.setPadding(dp(10),dp(13),dp(10),dp(13));code.setBackground(box(PANEL));code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);code.setTransformationMethod(PasswordTransformationMethod.getInstance());code.setSaveEnabled(false);
        code.addTextChangedListener(new TextWatcher(){boolean edit=false;public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){}public void afterTextChanged(Editable s){if(edit)return;String raw=s.toString().toUpperCase(Locale.ROOT).replaceAll("[^23456789A-HJ-NP-Z]","");if(raw.length()>12)raw=raw.substring(0,12);String f=raw.length()>8?raw.substring(0,4)+"-"+raw.substring(4,8)+"-"+raw.substring(8):raw.length()>4?raw.substring(0,4)+"-"+raw.substring(4):raw;if(!f.equals(s.toString())){edit=true;code.setText(f);code.setSelection(f.length());edit=false;}}});
        add(body,code,28,64);login=button("Entrar no painel",this::authenticate);add(body,login,15,54);status=text("A conexão com a internet é necessária.",14,MUTED,false);status.setGravity(Gravity.CENTER);add(body,status,14,-2);
    }
    private void authenticate(){
        if(busy)return;String value=code.getText().toString().replace("-","");if(value.length()!=12){status.setText("Informe os 12 caracteres do código.");return;}
        busy=true;login.setEnabled(false);status.setText("Validando credencial…");JSONObject a=new JSONObject();try{a.put("code",value).put("status","persist");}catch(Exception ignored){}code.setText("");
        access.request("admin_login",a,r->{if(closed)return;busy=false;login.setEnabled(true);String s=r.optString("status");if("approved".equals(s)&&r.optString("session").length()==64){session=r.optString("session");if(!access.saveAdminSession(session)){status.setText("Não foi possível proteger a sessão neste aparelho.");access.request("logout",sessionArgs(),null);session="";return;}showDashboard();}else status.setText("rate_limited".equals(s)?"Limite de tentativas. Aguarde 5 minutos.":"denied".equals(s)?"Código de acesso inválido.":"Não foi possível validar. Verifique a internet.");});
    }
    private JSONObject sessionArgs(){JSONObject j=new JSONObject();try{j.put("session",session);}catch(Exception ignored){}return j;}
    private TextView tile(LinearLayout row,String name,int color){
        LinearLayout t=col();t.setPadding(dp(12),dp(11),dp(12),dp(11));t.setBackground(box(PANEL));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);row.addView(t,lp);
        LinearLayout marker=horizontal();add(t,marker,0,-2);View dot=new View(this);GradientDrawable d=new GradientDrawable();d.setColor(color);d.setShape(GradientDrawable.OVAL);dot.setBackground(d);marker.addView(dot,new LinearLayout.LayoutParams(dp(7),dp(7)));TextView cap=text(name,12,MUTED,true);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.leftMargin=dp(7);marker.addView(cap,cp);
        TextView number=text("—",30,INK,true);add(t,number,9,-2);return number;
    }
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void showDashboard(){
        base();currentRows=new JSONArray();filter="Todos";searchText="";
        LinearLayout head=col();head.setPadding(dp(17),dp(16),dp(17),dp(16));GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff132d4c,0xff214e79});g.setCornerRadius(dp(18));head.setBackground(g);
        add(head,text("Painel administrativo",25,INK,true),0,-2);
        TextView active=text("●  Sessão ativa",12,0xffa3f0cf,true);add(head,active,10,-2);add(body,head,3,-2);
        stats=col();add(body,stats,16,-2);LinearLayout top=horizontal();add(stats,top,0,-2);totalTile=tile(top,"Aparelhos",INK);approvedTile=tile(top,"Liberados",0xff69dfa8);LinearLayout bottom=horizontal();add(stats,bottom,7,-2);pendingTile=tile(bottom,"Pendentes",0xffffd270);blockedTile=tile(bottom,"Bloqueados",0xffff939c);
        requestBanner=text("Solicitações pendentes",14,0xffffd270,true);requestBanner.setPadding(dp(13),dp(11),dp(13),dp(11));requestBanner.setBackground(box(0xff30291f));add(body,requestBanner,12,-2);
        LinearLayout tools=horizontal();add(body,tools,14,-2);refreshButton=button("Atualizar",this::refreshList);tools.addView(refreshButton,new LinearLayout.LayoutParams(0,dp(48),1));Button exit=button("Sair da conta",this::logoutConfirm);exit.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff27445f));LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(0,dp(48),1);ep.leftMargin=dp(8);tools.addView(exit,ep);
        status=text("Consultando servidor…",12,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(body,status,10,-2);
        add(body,text("Dispositivos",20,INK,true),22,-2);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setHint("Buscar por nome ou aparelho");search.setPadding(dp(13),0,dp(13),0);search.setBackground(box(PANEL));search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);add(body,search,12,48);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){} public void onTextChanged(CharSequence s,int a,int b,int c){searchText=s.toString().trim().toLowerCase(Locale.ROOT);renderCards();}public void afterTextChanged(Editable e){}});
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);filters=horizontal();hs.addView(filters);add(body,hs,10,-2);buildFilters();
        cards=col();add(body,cards,6,-2);refreshList();
    }
    private void buildFilters(){
        filters.removeAllViews();for(String f:new String[]{"Todos","Solicitações","Liberados","Bloqueados"}){TextView chip=text(f,13,filter.equals(f)?INK:MUTED,true);chip.setGravity(Gravity.CENTER);chip.setPadding(dp(12),0,dp(12),0);chip.setBackground(box(filter.equals(f)?0xff17649b:PANEL));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(39));lp.rightMargin=dp(7);filters.addView(chip,lp);chip.setOnClickListener(v->{filter=f;buildFilters();renderCards();});}
    }
    private void logoutConfirm(){if(busy)return;new AlertDialog.Builder(this).setTitle("Encerrar sessão administrativa?").setMessage("Você precisará digitar seu código novamente para entrar.").setNegativeButton("Cancelar",null).setPositiveButton("Sair",(d,w)->logout()).show();}
    private void logout(){if(!access.online()){status.setText("Conecte-se à internet para encerrar a sessão com segurança.");return;}busy=true;status.setText("Encerrando sessão…");access.request("logout",sessionArgs(),r->{if(closed)return;busy=false;if("ok".equals(r.optString("status"))||"denied".equals(r.optString("status"))){access.clearAdminSession();showLogin();}else status.setText("Não foi possível encerrar. Tente novamente.");});}
    private void refreshList(){
        if(busy||session.isEmpty())return;busy=true;refreshButton.setEnabled(false);refreshButton.setText("Atualizando…");
        access.request("list",sessionArgs(),r->{if(closed)return;busy=false;refreshButton.setEnabled(true);refreshButton.setText("Atualizar");
            if("denied".equals(r.optString("status"))){access.clearAdminSession();showLogin();status.setText("Sessão não autorizada. Autentique novamente.");return;}
            if(!"ok".equals(r.optString("status"))){status.setText("Sem conexão com o servidor. Seus dados anteriores foram mantidos.");return;}
            JSONArray rows=r.optJSONArray("devices");currentRows=rows==null?new JSONArray():rows;lastWatermark=r.optString("seen_through","");
            status.setText("Atualizado às "+new java.text.SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new java.util.Date()));
            renderCards();if(foreground)access.markRead(lastWatermark);
        });
    }
    private boolean hasRequest(JSONObject j){return "pending".equals(j.optString("status"))||!j.isNull("unlock_requested_at");}
    private String displayTime(String raw){
        try{return new java.text.SimpleDateFormat("dd/MM HH:mm",new Locale("pt","BR")).format(java.util.Date.from(java.time.OffsetDateTime.parse(raw).toInstant()));}catch(Exception e){return "—";}
    }
    private void renderCards(){
        if(cards==null)return;cards.removeAllViews();
        int approved=0,pending=0,blocked=0,requests=0;
        for(int i=0;i<currentRows.length();i++){JSONObject j=currentRows.optJSONObject(i);if(j==null)continue;if(hasRequest(j))requests++;switch(j.optString("status")){case "approved":approved++;break;case "pending":pending++;break;case "blocked":blocked++;break;}}
        totalTile.setText(String.valueOf(currentRows.length()));approvedTile.setText(String.valueOf(approved));pendingTile.setText(String.valueOf(pending));blockedTile.setText(String.valueOf(blocked));requestBanner.setText(requests==0?"Nenhuma solicitação pendente":requests+" "+(requests==1?"solicitação aguardando ação":"solicitações aguardando ação"));requestBanner.setTextColor(requests==0?MUTED:0xffffd270);requestBanner.setOnClickListener(v->{filter="Solicitações";buildFilters();renderCards();});
        int count=0;
        for(int pass=0;pass<2;pass++)for(int i=0;i<currentRows.length();i++){
            JSONObject j=currentRows.optJSONObject(i);if(j==null||(pass==0)!=hasRequest(j))continue;
            boolean owner=j.optBoolean("owner");String st=j.optString("status");boolean request=hasRequest(j);
            if(!searchText.isEmpty()&&!(j.optString("name")+" "+j.optString("device")).toLowerCase(Locale.ROOT).contains(searchText))continue;
            if("Solicitações".equals(filter)&&!request||"Liberados".equals(filter)&&!"approved".equals(st)||"Bloqueados".equals(filter)&&!"blocked".equals(st))continue;
            count++;LinearLayout card=col();card.setPadding(dp(14),dp(13),dp(14),dp(13));card.setBackground(box(PANEL));
            LinearLayout line=horizontal();add(card,line,0,-2);TextView avatar=text(j.optString("name","?").isEmpty()?"?":j.optString("name","?").substring(0,1).toUpperCase(Locale.ROOT),19,BLUE,true);avatar.setGravity(Gravity.CENTER);avatar.setBackground(box(0xff173e59));line.addView(avatar,new LinearLayout.LayoutParams(dp(44),dp(44)));
            LinearLayout details=col();LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(0,-2,1);dl.leftMargin=dp(10);line.addView(details,dl);add(details,text(j.optString("name")+(owner?"  ·  Admin":""),17,INK,true),0,-2);add(details,text(j.optString("device")+"  •  v"+j.optString("version"),12,MUTED,false),4,-2);
            TextView badge=text("approved".equals(st)?"LIBERADO":"pending".equals(st)?"AGUARDANDO":"BLOQUEADO",11,"approved".equals(st)?0xff69dfa8:"pending".equals(st)?0xffffd270:0xffff939c,true);badge.setPadding(dp(7),dp(6),dp(7),dp(6));badge.setBackground(box(0xff152f43));badge.setTextSize(11);LinearLayout.LayoutParams badgeLp=new LinearLayout.LayoutParams(-2,-2);badgeLp.topMargin=dp(8);details.addView(badge,badgeLp);
            if(request){String stamp=j.optString("blocked".equals(st)?"unlock_requested_at":"access_requested_at","");TextView note=text(("blocked".equals(st)?"Pedido de desbloqueio":"Pedido de acesso")+"  ·  "+displayTime(stamp),12,0xffffd270,true);note.setPadding(dp(10),dp(10),dp(10),dp(10));note.setBackground(box(0xff30291f));add(card,note,13,-2);}
            add(card,text("Último acesso: "+displayTime(j.optString("last_seen"))+"  •  Aberturas online: "+j.optLong("opens"),12,MUTED,false),9,-2);
            if(!owner){String desired="approved".equals(st)?"blocked":"approved";Button action=button("blocked".equals(desired)?"Bloquear acesso":"Liberar acesso",()->new AlertDialog.Builder(this).setTitle("blocked".equals(desired)?"Bloquear aparelho?":"Liberar aparelho?").setMessage(j.optString("name")).setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,w)->change(j.optString("id"),desired)).show());action.setBackgroundTintList(android.content.res.ColorStateList.valueOf("blocked".equals(desired)?0xff673744:0xff126b5c));add(card,action,11,45);}
            add(cards,card,10,-2);
        }
        if(count==0){TextView empty=text("Nenhum dispositivo encontrado.",14,MUTED,false);empty.setGravity(Gravity.CENTER);add(cards,empty,22,-2);}
    }
    private void change(String id,String desired){if(busy)return;busy=true;status.setText("Aplicando alteração…");JSONObject j=sessionArgs();try{j.put("id",id).put("status",desired);}catch(Exception ignored){}access.request("set_status",j,r->{if(closed)return;busy=false;if("ok".equals(r.optString("status")))refreshList();else status.setText("Não foi possível alterar o acesso.");});}
    @Override protected void onResume(){super.onResume();foreground=true;if(!lastWatermark.isEmpty()&&!session.isEmpty())access.markRead(lastWatermark);timer.removeCallbacks(autoRefresh);timer.postDelayed(autoRefresh,15000);}
    @Override protected void onPause(){foreground=false;timer.removeCallbacks(autoRefresh);super.onPause();}
    @Override protected void onDestroy(){closed=true;timer.removeCallbacks(autoRefresh);session="";super.onDestroy();}
}
