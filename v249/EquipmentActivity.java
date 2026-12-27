package br.com.wificonfig;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import android.net.*;
import android.os.Handler;
import android.os.Looper;
import android.webkit.*;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.io.ByteArrayInputStream;

public class EquipmentActivity extends Activity {
    private boolean opening=false, themeDark=false;
    private int base, ink, muted, accent, paper, edge, wellColor;
    private FrameLayout dashboardFrame;
    private final Handler detectClock=new Handler(Looper.getMainLooper());
    private ConnectivityManager cm;
    private WebView probe;
    private Network seenNetwork,probeNetwork,priorNetwork;
    private String seenGateway="",probeGateway="",lastMatch="";
    private boolean foreground=false, scanning=false;
    private boolean w6ApiTried=false,w6ApiConfirmed=false;
    private int detectEpoch=0, attempts=0, matchCount=0;
    private long deadline=0, lastIdentityAt=0;
    private final Runnable monitor=()->monitorWifi();
    private static final long UPDATE_RECHECK_MS=30*60*1000L;
    private static final long UPDATE_RETRY_MS=60*1000L;
    private long lastUpdateCheck=-1;
    private boolean updateChecking=false;
    private UpdateManager.CheckResult updateResult;
    private LinearLayout updateBanner;
    private TextView updateVersion, selectionHeading, accessTitle, accessMessage;
    private LinearLayout accessPanel, equipmentRows; private TextView accessAction, accessCheck, accessState, accessCountdown, accessFeedback, adminBadge; private ProgressBar accessProgress; private boolean unlockSending=false, verifyingAccess=false, badgeChecking=false; private long badgeAt=-1; private String accessFeedbackText="";
    private AccessControl access; private boolean checkingLaunch=false;
    private AppVisuals.UpdatesPanel updatesPanel;
    private int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}
    private GradientDrawable surface(int color,int line,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(line!=0)d.setStroke(dp(1),line);return d;
    }
    private TextView label(String value,float size,int color,String font){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(font,Typeface.NORMAL));t.setIncludeFontPadding(false);
        return t;
    }
    private ImageView image(String file){
        ImageView v=new ImageView(this);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try(java.io.InputStream in=getAssets().open(file)){v.setImageBitmap(BitmapFactory.decodeStream(in));}
        catch(Exception ignored){}
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    // Original generic router illustration; does not reproduce a manufacturer's product photograph.
    private final class W6Icon extends View {
        private final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        W6Icon(){super(EquipmentActivity.this);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(android.graphics.Canvas c){
            super.onDraw(c);float scale=Math.min(getWidth(),getHeight())/100f;
            c.save();c.translate((getWidth()-100f*scale)/2f,(getHeight()-100f*scale)/2f);c.scale(scale,scale);
            p.setColor(themeDark?0xff98afc9:0xff60758a);p.setStrokeWidth(4);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            for(int x:new int[]{14,35,65,86})c.drawLine(x,57,x,19,p);
            p.setColor(themeDark?0xff536a85:0xff4b6179);c.drawRoundRect(5,52,95,77,8,8,p);
            p.setColor(themeDark?0xff7790ac:0xff6f8498);c.drawRoundRect(7,52,93,68,7,7,p);
            p.setColor(themeDark?0xff243951:0xff334b63);c.drawRoundRect(10,69,90,75,3,3,p);
            p.setColor(0xff58d999);for(int x:new int[]{32,44,56,68})c.drawCircle(x,71.5f,1.7f,p);
            p.setColor(themeDark?0xffc6d6e9:0xff304b65);p.setTextAlign(android.graphics.Paint.Align.CENTER);p.setTextSize(11);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));c.drawText("Wi-Fi 6",50,91,p);
            c.restore();
        }
    }
    private void add(LinearLayout parent,View v,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(v,p);
    }
    private void choice(LinearLayout parent,String file,String brand,String model,String spec,String device,Class<?> target){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(11),dp(11),dp(13),dp(11));
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(themeDark?0x3367bcff:0x223879e9),surface(paper,edge,19),null));
        card.setElevation(dp(themeDark?0:1.5f));card.setMinimumHeight(dp(128));add(parent,card,11);

        int screen=getResources().getConfiguration().screenWidthDp;
        int width=screen<340?87:screen<380?102:115;
        FrameLayout photoWell=new FrameLayout(this);photoWell.setBackground(surface(wellColor,0,14));
        card.addView(photoWell,new LinearLayout.LayoutParams(dp(width),dp(106)));
        View photo=file==null?new W6Icon():image(file);FrameLayout.LayoutParams photoSize=new FrameLayout.LayoutParams(-1,-1);
        photoSize.setMargins(dp(5),dp(5),dp(5),dp(5));photoWell.addView(photo,photoSize);

        LinearLayout details=new LinearLayout(this);details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(12),dp(3),0,dp(3));card.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        TextView brandLabel=label(brand+"  ·  "+device,12,muted,"sans-serif-medium");add(details,brandLabel,0);
        TextView modelLabel=label(model,22,ink,"sans-serif-medium");modelLabel.setSingleLine(true);
        if(Build.VERSION.SDK_INT>=26)modelLabel.setAutoSizeTextTypeUniformWithConfiguration(17,22,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        add(details,modelLabel,4);
        TextView specLabel=label(spec,13,muted,"sans-serif");add(details,specLabel,5);
        LinearLayout cta=new LinearLayout(this);cta.setOrientation(LinearLayout.HORIZONTAL);cta.setGravity(Gravity.CENTER_VERTICAL);
        TextView action=label("Configurar",13,accent,"sans-serif-medium");cta.addView(action,new LinearLayout.LayoutParams(-2,-2));
        TextView arrow=label("›",24,accent,"sans-serif-medium");arrow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams arrowLp=new LinearLayout.LayoutParams(dp(22),dp(25));arrowLp.leftMargin=dp(3);cta.addView(arrow,arrowLp);add(details,cta,6);

        card.setContentDescription("Configurar "+brand+" "+model+", "+spec);
        card.setFocusable(true);card.setClickable(true);
        card.setOnClickListener(v->openModel(target,true));
    }
    @Override protected void onCreate(Bundle b){super.onCreate(b);cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);access=AccessControl.get(this);render();}
    private void render(){
        themeDark=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);
        base=themeDark?0xff0c1525:0xffeff4fa;ink=themeDark?0xffedf5ff:0xff102441;
        muted=themeDark?0xffa9bad0:0xff536981;accent=themeDark?0xff79c5ff:0xff125dcc;
        paper=themeDark?0xff15243a:0xffffffff;edge=themeDark?0xff30445f:0xffdce6f2;
        wellColor=themeDark?0xff203653:0xffeef4fc;
        final int navy=0xff081b40;
        getWindow().setStatusBarColor(navy);getWindow().setNavigationBarColor(base);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|(themeDark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(base);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));dashboardFrame=new FrameLayout(this);dashboardFrame.addView(scroll,new FrameLayout.LayoutParams(-1,-1));setContentView(dashboardFrame);
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setPadding(dp(20),dp(15),dp(20),dp(23));
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{navy,0xff123962});
        gradient.setCornerRadii(new float[]{0,0,0,0,dp(25),dp(25),dp(25),dp(25)});hero.setBackground(gradient);root.addView(hero,new LinearLayout.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            int l,t,r,bt;
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());l=bars.left;t=bars.top;r=bars.right;bt=bars.bottom;}
            else{l=insets.getSystemWindowInsetLeft();t=insets.getSystemWindowInsetTop();r=insets.getSystemWindowInsetRight();bt=insets.getSystemWindowInsetBottom();}
            hero.setPadding(dp(20),dp(15)+t,dp(20),dp(23));v.setPadding(l,0,r,bt);
            return Build.VERSION.SDK_INT>=30?WindowInsets.CONSUMED:insets.consumeSystemWindowInsets();
        });scroll.requestApplyInsets();

        LinearLayout identity=new LinearLayout(this);identity.setOrientation(LinearLayout.HORIZONTAL);identity.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(identity,new LinearLayout.LayoutParams(-1,-2));
        identity.addView(image("logo.png"),new LinearLayout.LayoutParams(dp(49),dp(49)));
        LinearLayout words=new LinearLayout(this);words.setOrientation(1);words.setPadding(dp(13),0,0,0);
        identity.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        add(words,label("Wi-Fi Config",25,Color.WHITE,"sans-serif-medium"),0);
        add(words,label("Configuração de equipamentos",12,0xffb6cbea,"sans-serif"),4);
        FrameLayout gearFrame=new FrameLayout(this);identity.addView(gearFrame,new LinearLayout.LayoutParams(dp(53),dp(53)));
        View gear=AppVisuals.gear(this);gearFrame.addView(gear,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.CENTER));gear.setOnClickListener(v->showSettings());
        adminBadge=label("",11,Color.WHITE,"sans-serif-medium");adminBadge.setGravity(Gravity.CENTER);adminBadge.setMinWidth(dp(22));adminBadge.setPadding(dp(4),0,dp(4),0);adminBadge.setBackground(surface(0xffe84055,0xffe84055,12));FrameLayout.LayoutParams badgeLp=new FrameLayout.LayoutParams(-2,dp(22),Gravity.TOP|Gravity.RIGHT);gearFrame.addView(adminBadge,badgeLp);adminBadge.setVisibility(View.GONE);adminBadge.setOnClickListener(v->{if(!access.adminSession().isEmpty())startActivity(new Intent(this,AccessAdminActivity.class));});

        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(20),dp(16),dp(14));
        root.addView(content,new LinearLayout.LayoutParams(-1,-2,1));
        addUpdateBanner(content);
        selectionHeading=label("Selecione o equipamento",22,ink,"sans-serif-medium");add(content,selectionHeading,0);
        accessPanel=new LinearLayout(this);accessPanel.setOrientation(1);accessPanel.setGravity(Gravity.CENTER_HORIZONTAL);accessPanel.setPadding(dp(18),dp(35),dp(18),dp(28));accessPanel.setBackground(surface(paper,edge,22));
        add(content,accessPanel,8);
        LockMark lock=new LockMark();accessPanel.addView(lock,new LinearLayout.LayoutParams(dp(144),dp(144)));
        accessState=label("",12,accent,"sans-serif-medium");accessState.setGravity(Gravity.CENTER);accessState.setPadding(dp(14),dp(7),dp(14),dp(7));accessState.setBackground(surface(wellColor,edge,22));accessPanel.addView(accessState,new LinearLayout.LayoutParams(-2,-2));
        accessTitle=label("Acesso bloqueado",25,ink,"sans-serif-medium");accessTitle.setGravity(Gravity.CENTER);add(accessPanel,accessTitle,15);
        accessMessage=label("",15,muted,"sans-serif");accessMessage.setGravity(Gravity.CENTER);accessMessage.setLineSpacing(dp(3),1f);add(accessPanel,accessMessage,10);
        accessCountdown=label("",19,accent,"sans-serif-medium");accessCountdown.setGravity(Gravity.CENTER);add(accessPanel,accessCountdown,16);
        accessProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);accessProgress.setMax(1800);accessProgress.setProgressTintList(ColorStateList.valueOf(accent));add(accessPanel,accessProgress,5);
        AppVisuals av=new AppVisuals(this);
        accessAction=av.action("Solicitar desbloqueio",this::accessActionClick,true);add(accessPanel,accessAction,22);
        accessCheck=av.action("Verificar acesso",this::verifyAccessNow,false);add(accessPanel,accessCheck,10);
        accessFeedback=label("",13,muted,"sans-serif-medium");accessFeedback.setGravity(Gravity.CENTER);accessFeedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(accessPanel,accessFeedback,13);
        equipmentRows=new LinearLayout(this);equipmentRows.setOrientation(1);add(content,equipmentRows,0);
        refreshUpdateBanner();
        choice(equipmentRows,"ont.png","TP-Link","XX530V","AX3000  ·  Wi-Fi 6","ONT",MainActivity.class);
        choice(equipmentRows,"xc.png","TP-Link","XC220-G3","AC1200  ·  Wi-Fi 5","ONT",XcActivity.class);
        choice(equipmentRows,"ax2.webp","Huawei","AX2","WS7001  ·  Wi-Fi 6","Roteador",HuaweiActivity.class);
        choice(equipmentRows,null,"Intelbras","W6-1500","AX1500  ·  Wi-Fi 6","Roteador",W6Activity.class);
        paintAccess();
        content.addView(new View(this),new LinearLayout.LayoutParams(-1,0,1));
        TextView footer=label("Desenvolvido por Gabriel Vinícius  ·  "+installedVersion(),11.5f,muted,"sans-serif");
        footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(15),0,dp(5));add(content,footer,0);
    }

    private String installedVersion(){
        try {
            String version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
            return version==null||version.isEmpty()?"Não identificada":"V"+version;
        }catch(Exception ignored){return "Não identificada";}
    }

    private void addUpdateBanner(LinearLayout content){
        AppVisuals v=new AppVisuals(this);
        updateBanner=v.column();updateBanner.setPadding(dp(12),dp(11),dp(12),dp(11));
        updateBanner.setBackground(v.surface(v.iconBg,themeDark?0xff42678d:0xffb4cef0,15));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        updateBanner.addView(row,new LinearLayout.LayoutParams(-1,-2));
        AppVisuals.Icon icon=new AppVisuals.Icon(this,"update",accent);
        icon.setBackground(v.surface(paper,0,11));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon,new LinearLayout.LayoutParams(dp(38),dp(38)));
        LinearLayout words=v.column();words.setPadding(dp(10),0,dp(6),0);
        row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        add(words,label("Atualização disponível",14,ink,"sans-serif-medium"),0);
        updateVersion=label("",12,muted,"sans-serif");add(words,updateVersion,3);
        TextView action=v.action("Atualizar",()->confirmUpdate(),true);
        // Keep text and controls readable on compact displays and with large system fonts.
        if(getResources().getConfiguration().screenWidthDp<380||getResources().getConfiguration().fontScale>1.2f){
            add(updateBanner,action,9);
        }else{
            action.setMinWidth(dp(90));action.setTextSize(13);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=dp(5);row.addView(action,lp);
        }
        updateBanner.setVisibility(View.GONE);
        add(content,updateBanner,0);
    }

    private boolean updateAvailable(){
        return updateResult!=null&&updateResult.state==UpdateManager.State.AVAILABLE&&updateResult.update!=null;
    }
    private void refreshUpdateBanner(){
        if(updateBanner==null)return;
        boolean available=updateAvailable();
        updateBanner.setVisibility(available?View.VISIBLE:View.GONE);
        if(available)updateVersion.setText("Versão "+updateResult.update.versionName);
        if(selectionHeading!=null && selectionHeading.getLayoutParams() instanceof LinearLayout.LayoutParams){
            LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)selectionHeading.getLayoutParams();
            int margin=available?dp(13):0;
            if(lp.topMargin!=margin){lp.topMargin=margin;selectionHeading.setLayoutParams(lp);}
        }
    }

    private void checkForUpdate(boolean manual){
        if(updateChecking||isFinishing()||isDestroyed())return;
        long now=android.os.SystemClock.elapsedRealtime();
        boolean retry=updateResult==null||updateResult.state==UpdateManager.State.OFFLINE||updateResult.state==UpdateManager.State.ERROR;
        if(!manual&&lastUpdateCheck>=0&&now-lastUpdateCheck<(retry?UPDATE_RETRY_MS:UPDATE_RECHECK_MS))return;
        lastUpdateCheck=now;updateChecking=true;refreshUpdatesPanel();
        UpdateManager.check(this,result->{
            if(isFinishing()||isDestroyed())return;
            updateChecking=false;updateResult=result;
            refreshUpdateBanner();refreshUpdatesPanel();
        });
    }

    private void refreshUpdatesPanel(){
        if(updatesPanel==null||!updatesPanel.isShowing())return;
        if(updateChecking){
            updatesPanel.paint("Consultando atualizações","Aguarde a consulta. Você pode fechar esta tela e continuar usando o aplicativo.",true,false,true);
            return;
        }
        if(updateResult==null){
            updatesPanel.paint("Consultar atualizações","Verifique se há uma nova versão do aplicativo.",false,false,false);
            return;
        }
        switch(updateResult.state){
            case AVAILABLE:
                if(updateResult.update==null){
                    updatesPanel.paint("Consulta indisponível","Não foi possível consultar a nova versão. Tente novamente.",false,false,true);break;
                }
                UpdateManager.UpdateInfo info=updateResult.update;
                String size=info.sizeBytes>0?String.format(java.util.Locale.getDefault()," · %.1f MB",info.sizeBytes/1000000d):"";
                updatesPanel.paint("Nova versão disponível","Versão "+info.versionName+size+"\nVocê pode baixar a atualização ou continuar configurando os equipamentos.",false,true,true);
                break;
            case UP_TO_DATE:
                updatesPanel.paint("Aplicativo atualizado","Você está usando a versão mais recente disponível.",false,false,true);
                break;
            case OFFLINE:
                updatesPanel.paint("Não foi possível verificar","Conecte-se à internet e tente novamente. Você pode continuar configurando os equipamentos normalmente.",false,false,true);
                break;
            default:
                updatesPanel.paint("Consulta indisponível","Não foi possível verificar agora. Tente novamente mais tarde.",false,false,true);
        }
    }

    private void showUpdates(){
        if(opening||!foreground||isFinishing()||isDestroyed())return;
        if(updatesPanel!=null&&updatesPanel.isShowing())return;
        updatesPanel=new AppVisuals.UpdatesPanel(this,installedVersion(),()->checkForUpdate(true),()->confirmUpdate(),()->updatesPanel=null);
        updatesPanel.show();refreshUpdatesPanel();
    }
    private void confirmUpdate(){
        if(opening||!foreground||isFinishing()||isDestroyed()||!updateAvailable())return;
        if(UpdateManager.isBusy()){Toast.makeText(this,"Aguarde a finalização da atualização.",Toast.LENGTH_SHORT).show();return;}
        UpdateManager.UpdateInfo info=updateResult.update;
        // Pause only the dashboard's model-detection probe, as in showSettings().
        // Otherwise a previously scheduled probe could open a device over the confirmation dialog.
        if(scanning){stopProbe();seenNetwork=null;seenGateway="";}
        if(updatesPanel!=null)updatesPanel.dismiss();
        // Explicit user action only. The manager verifies and requests Android confirmation.
        UpdateManager.show(this,info);
    }

    private void showSettings(){
        if(opening)return;
        if(scanning){stopProbe();seenNetwork=null;seenGateway="";}
        AppVisuals.showSettings(this,()->render(),()->showUpdates());
    }
    public static void showAbout(Activity a){AppVisuals.showAbout(a);}
    private static final String FINGERPRINT=ModelFingerprint.JS;
    private static class WifiRoute {
        final Network network; final String gateway;
        WifiRoute(Network n,String g){network=n;gateway=g;}
    }
    private WifiRoute wifiRoute(){
        if(cm==null)return null;
        try{
            Network active=cm.getActiveNetwork();WifiRoute fallback=null;
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities cap=cm.getNetworkCapabilities(n);LinkProperties lp=cm.getLinkProperties(n);
                if(cap==null||lp==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
                for(RouteInfo r:lp.getRoutes()){
                    InetAddress g=r.getGateway();
                    if(!r.isDefaultRoute()||!(g instanceof Inet4Address)||!g.isSiteLocalAddress())continue;
                    WifiRoute route=new WifiRoute(n,g.getHostAddress());
                    if(n.equals(active))return route;
                    if(fallback==null)fallback=route;
                    break;
                }
            }
            return fallback;
        }catch(Exception ignored){return null;}
    }
    private final class LockMark extends View{
        private final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        LockMark(){super(EquipmentActivity.this);setContentDescription("Cadeado");}
        @Override protected void onDraw(android.graphics.Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.91f;
            p.setColor(wellColor);p.setStyle(android.graphics.Paint.Style.FILL);c.drawCircle(x,y,r*.91f,p);p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(edge);c.drawCircle(x,y,r,p);c.drawCircle(x,y,r*.72f,p);
            p.setColor(accent);p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(dp(5));p.setStrokeCap(android.graphics.Paint.Cap.ROUND);c.drawArc(x-r*.27f,y-r*.52f,x+r*.27f,y+r*.12f,180,180,false,p);c.drawRoundRect(x-r*.39f,y-r*.08f,x+r*.39f,y+r*.53f,dp(8),dp(8),p);
            p.setStyle(android.graphics.Paint.Style.FILL);c.drawCircle(x,y+r*.15f,dp(4),p);c.drawRoundRect(x-dp(2),y+r*.15f,x+dp(2),y+r*.33f,dp(2),dp(2),p);
        }
    }
    private String countdown(int seconds){return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);}
    private void paintAccess(){
        if(accessPanel==null||access==null||equipmentRows==null)return;
        boolean permitted=access.allowed();String s=access.status();boolean requested=access.unlockRequested()||access.pendingRequested();int remaining=access.cooldownSeconds();
        accessPanel.setVisibility(permitted?View.GONE:View.VISIBLE);equipmentRows.setVisibility(permitted?View.VISIBLE:View.GONE);
        if(selectionHeading!=null)selectionHeading.setVisibility(permitted?View.VISIBLE:View.GONE);if(permitted)return;
        boolean pending="pending".equals(s),blocked="blocked".equals(s);
        accessState.setText(blocked?"BLOQUEADO":pending?"EM ANÁLISE":"verify".equals(s)?"VALIDAÇÃO":"ACESSO NECESSÁRIO");
        accessState.setTextColor(blocked?(themeDark?0xffff9b9b:0xffb42331):pending?(themeDark?0xffffd47f:0xff986000):accent);
        if(blocked||pending){
            accessTitle.setText(blocked?"Acesso bloqueado":"Aguardando liberação");
            accessMessage.setText(requested?"Sua solicitação está no painel do administrador. A liberação depende da aprovação.":blocked?"Seu acesso foi suspenso. Solicite o desbloqueio ao administrador.":"Solicite a liberação deste aparelho.");
            accessAction.setText(unlockSending?"Enviando…":remaining>0?"Solicitação enviada":requested?"Reenviar solicitação":blocked?"Solicitar desbloqueio":"Solicitar acesso");
            accessAction.setEnabled(!unlockSending&&remaining==0);
        }else if("verify".equals(s)){accessTitle.setText("Validar autorização");accessMessage.setText("Conecte-se à internet uma vez para confirmar a autorização deste aparelho.");accessAction.setText("Verificar autorização");accessAction.setEnabled(!verifyingAccess);}
        else{accessTitle.setText("Acesso restrito");accessMessage.setText("Solicite ao administrador a liberação deste aparelho para configurar equipamentos.");accessAction.setText("Solicitar acesso");accessAction.setEnabled(!unlockSending);}
        boolean timing=(blocked||pending)&&remaining>0;accessCountdown.setVisibility(timing?View.VISIBLE:View.GONE);accessProgress.setVisibility(timing?View.VISIBLE:View.GONE);
        if(timing){accessCountdown.setText("Reenviar em "+countdown(remaining));accessProgress.setProgress(1800-remaining);}
        accessCheck.setEnabled(!verifyingAccess);accessCheck.setText(verifyingAccess?"Verificando acesso…":"Verificar acesso");
        accessFeedback.setText(!accessFeedbackText.isEmpty()?accessFeedbackText:access.online()?"Conectado • verificação automática ativa":"Sem internet • conecte-se para enviar ou verificar");
        if(scanning){stopProbe();seenNetwork=null;seenGateway="";}
    }
    private void verifyAccessNow(){
        if(verifyingAccess)return;
        if(!access.online()){accessFeedbackText="Sem internet. Conecte-se e tente novamente.";paintAccess();Toast.makeText(this,accessFeedbackText,Toast.LENGTH_LONG).show();return;}
        verifyingAccess=true;accessFeedbackText="Consultando o servidor…";paintAccess();
        access.verify(r->{verifyingAccess=false;if(isFinishing()||isDestroyed())return;String st=r.optString("status");
            if("approved".equals(st)&&access.allowed())accessFeedbackText="Acesso liberado.";
            else if("blocked".equals(st))accessFeedbackText="Consulta concluída. Seu acesso continua bloqueado.";
            else if("pending".equals(st))accessFeedbackText="Consulta concluída. Aguarde a aprovação.";
            else if("unregistered".equals(st))accessFeedbackText="Nenhum cadastro encontrado. Solicite acesso.";
            else accessFeedbackText="Não foi possível consultar o servidor. Tente novamente.";
            paintAccess();Toast.makeText(this,accessFeedbackText,Toast.LENGTH_LONG).show();
        });
    }
    private void accessActionClick(){
        if(access.allowed()||unlockSending)return;String s=access.status();
        if("blocked".equals(s)||"pending".equals(s)){
            if(access.cooldownSeconds()>0)return;
            if(!access.online()){accessFeedbackText="Conecte-se à internet para enviar a solicitação.";paintAccess();return;}
            unlockSending=true;accessFeedbackText="Enviando solicitação…";paintAccess();
            AccessControl.Reply cb=r->{unlockSending=false;if(isFinishing()||isDestroyed())return;
                if(r.optBoolean("request_sent"))accessFeedbackText="Solicitação enviada ao administrador.";
                else if(r.optInt("retry_after_seconds",0)>0)accessFeedbackText="Solicitação já registrada. Aguarde o contador.";
                else if(access.allowed())accessFeedbackText="Acesso liberado.";
                else accessFeedbackText="Não foi possível enviar. Tente novamente.";
                paintAccess();Toast.makeText(this,accessFeedbackText,Toast.LENGTH_LONG).show();
            };if("blocked".equals(s))access.requestUnlock(cb);else access.resendAccess(cb);return;
        }
        if("verify".equals(s)){verifyAccessNow();return;}
        access.showRegistration(this,this::paintAccess);
    }
    private void refreshAdminBadge(boolean force){
        if(adminBadge==null)return;
        if(access.adminSession().isEmpty()){adminBadge.setVisibility(View.GONE);return;}
        long now=android.os.SystemClock.elapsedRealtime();
        if(badgeChecking||!access.online()||(!force&&badgeAt>=0&&now-badgeAt<15000))return;
        badgeChecking=true;access.unread(r->{badgeChecking=false;badgeAt=android.os.SystemClock.elapsedRealtime();if(isFinishing()||isDestroyed()||adminBadge==null)return;
            if("ok".equals(r.optString("status"))){int n=r.optInt("unread",0);adminBadge.setVisibility(n>0?View.VISIBLE:View.GONE);adminBadge.setText(n>99?"99+":String.valueOf(n));adminBadge.setContentDescription(n+" solicitações não vistas");}
            else if("denied".equals(r.optString("status")))adminBadge.setVisibility(View.GONE);
        });
    }
    private void monitorWifi(){
        detectClock.removeCallbacks(monitor);
        if(!foreground||opening||isFinishing()||isDestroyed())return;
        if(checkingLaunch){detectClock.postDelayed(monitor,1200);return;}
        access.refresh(false,null);paintAccess();refreshAdminBadge(false);
        if(!access.allowed()){detectClock.postDelayed(monitor,1200);return;}
        if(UpdateManager.isBusy()||!hasWindowFocus()){detectClock.postDelayed(monitor,1200);return;}
        WifiRoute route=wifiRoute();
        if(scanning&&android.os.SystemClock.elapsedRealtime()>=deadline){stopProbe();showManualSelection();}
        if(route==null){
            if(scanning)stopProbe();
            seenNetwork=null;seenGateway="";
            
        }else if(!route.network.equals(seenNetwork)||!route.gateway.equals(seenGateway)){
            stopProbe();seenNetwork=route.network;seenGateway=route.gateway;startProbe(route);
        }
        detectClock.postDelayed(monitor,1200);
    }
    private static boolean sameLocal(Uri u,String host){
        if(u==null||host.isEmpty())return false;
        String scheme=u.getScheme();int port=u.getPort();
        return host.equals(u.getHost())&&("http".equals(scheme)||"https".equals(scheme))&&(port==-1||port==80||port==443)&&u.getUserInfo()==null;
    }
    private void startProbe(WifiRoute route){
        if(!foreground||opening)return;
        try{
            priorNetwork=cm.getBoundNetworkForProcess();
            if(!cm.bindProcessToNetwork(route.network)){return;}
            probeNetwork=route.network;probeGateway=route.gateway;
            final int epoch=++detectEpoch;final String host=probeGateway;
            scanning=true;attempts=0;matchCount=0;lastMatch="";w6ApiTried=false;w6ApiConfirmed=false;lastIdentityAt=0;deadline=android.os.SystemClock.elapsedRealtime()+23000;
            
            probe=new WebView(this);probe.setAlpha(0f);probe.setFocusable(false);probe.setClickable(false);
            probe.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            dashboardFrame.addView(probe,0,new FrameLayout.LayoutParams(dp(400),dp(650)));
            WebSettings settings=probe.getSettings();
            settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setSaveFormData(false);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36");
            probe.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return !sameLocal(req.getUrl(),host);}
                @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return !sameLocal(Uri.parse(url),host);}
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                    String m=req.getMethod();
                    if(!sameLocal(req.getUrl(),host)||!("GET".equalsIgnoreCase(m)||"HEAD".equalsIgnoreCase(m)))return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                    return null;
                }
            });
            probe.loadUrl("http://"+host+("192.168.3.1".equals(host)?"/html/index.html":"/"));
            detectClock.postDelayed(()->checkProbe(epoch),550);
        }catch(Exception ignored){stopProbe();}
    }
    private void checkProbe(int epoch){
        if(epoch!=detectEpoch||!scanning||probe==null||!foreground||opening)return;
        if(android.os.SystemClock.elapsedRealtime()>=deadline){stopProbe();showManualSelection();return;}
        attempts++;
        if(attempts==23&&"192.168.3.1".equals(probeGateway)&&lastMatch.isEmpty())probe.loadUrl("http://"+probeGateway+"/");
        String current=probe.getUrl();
        if(current==null||!sameLocal(Uri.parse(current),probeGateway)){detectClock.postDelayed(()->checkProbe(epoch),450);return;}
        probe.evaluateJavascript(FINGERPRINT,result->{
            if(epoch!=detectEpoch||!scanning||!foreground||opening)return;
            WifiRoute now=wifiRoute();
            if(!hasWindowFocus()||now==null||!now.network.equals(probeNetwork)||!now.gateway.equals(probeGateway)||probe==null||probe.getUrl()==null||!sameLocal(Uri.parse(probe.getUrl()),probeGateway)){stopProbe();seenNetwork=null;seenGateway="";return;}
            String match="\"xx\"".equals(result)?"xx":"\"xc\"".equals(result)?"xc":"\"hw\"".equals(result)?"hw":"";
            if(("xx".equals(match)&&!"192.168.1.1".equals(probeGateway))||("hw".equals(match)&&!"192.168.3.1".equals(probeGateway)))match="";
            if("\"w6\"".equals(result))match="w6"; 
            // A shared Bifrost bundle is never sufficient evidence of the model.
            if("\"w6_candidate\"".equals(result)){
                if(w6ApiConfirmed)match="w6";
                else if(!w6ApiTried){w6ApiTried=true;confirmW6Candidate(epoch,probeNetwork,probeGateway,Uri.parse(current));}
            }
            long nowMs=android.os.SystemClock.elapsedRealtime();
            if(!match.isEmpty()&&match.equals(lastMatch))matchCount++;
            else{lastMatch=match;matchCount=match.isEmpty()?0:1;lastIdentityAt=nowMs;}
            if(matchCount>=3&&nowMs-lastIdentityAt>=1000){
                Class<?> target="xx".equals(match)?MainActivity.class:"xc".equals(match)?XcActivity.class:"hw".equals(match)?HuaweiActivity.class:W6Activity.class;
                openModel(target);return;
            }
            detectClock.postDelayed(()->checkProbe(epoch),450);
        });
    }
    private void confirmW6Candidate(int epoch,Network network,String gateway,Uri page){
        // Read-only check on the selected Wi-Fi, never following redirects or reusing credentials.
        new Thread(()->{
            boolean verified=false;java.net.HttpURLConnection h=null;
            try{
                if(network==null||!sameLocal(page,gateway)||java.net.CookieHandler.getDefault()!=null)return;
                int port=page.getPort();
                java.net.URL url=new java.net.URL(page.getScheme(),gateway,port,"/api/v1/device");
                h=(java.net.HttpURLConnection)network.openConnection(url,java.net.Proxy.NO_PROXY);
                h.setRequestMethod("GET");h.setInstanceFollowRedirects(false);h.setUseCaches(false);
                h.setConnectTimeout(1500);h.setReadTimeout(1500);h.setRequestProperty("Accept","application/json");
                if(h.getResponseCode()==200){
                    try(java.io.InputStream in=h.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                        byte[] b=new byte[2048];int n;
                        while((n=in.read(b))!=-1){if(out.size()+n>24576)return;out.write(b,0,n);}
                        verified=exactW6Device(out.toString("UTF-8"));
                    }
                }
            }catch(Exception ignored){}finally{if(h!=null)h.disconnect();}
            final boolean result=verified;
            detectClock.post(()->{if(epoch==detectEpoch&&scanning&&foreground&&network.equals(probeNetwork)&&gateway.equals(probeGateway))w6ApiConfirmed=result;});
        },"w6-readonly-detect").start();
    }
    static boolean exactW6Device(String value){
        try{
            org.json.JSONTokener parser=new org.json.JSONTokener(value);
            Object parsed=parser.nextValue();if(parser.nextClean()!=0)return false;
            org.json.JSONObject device=null;
            if(parsed instanceof org.json.JSONArray){org.json.JSONArray rows=(org.json.JSONArray)parsed;if(rows.length()==1)device=rows.optJSONObject(0);}
            else if(parsed instanceof org.json.JSONObject)device=(org.json.JSONObject)parsed;
            return device!=null&&"W6-1500".equalsIgnoreCase(device.optString("model","").trim());
        }catch(Exception ignored){return false;}
    }
    private void showManualSelection(){
        if(foreground&&!opening&&selectionHeading!=null)selectionHeading.setText("Modelo não confirmado. Selecione abaixo.");
    }
    private void stopProbe(){
        ++detectEpoch;scanning=false;lastMatch="";matchCount=0;w6ApiTried=false;w6ApiConfirmed=false;
        if(probe!=null){
            probe.stopLoading();if(probe.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)probe.getParent()).removeView(probe);
            probe.destroy();probe=null;
        }
        try{if(cm!=null&&probeNetwork!=null&&probeNetwork.equals(cm.getBoundNetworkForProcess()))cm.bindProcessToNetwork(priorNetwork);}catch(Exception ignored){}
        probeNetwork=null;priorNetwork=null;probeGateway="";
    }
    private void openModel(Class<?> target){openModel(target,false);}
    private void openModel(Class<?> target,boolean manual){
        if(opening||checkingLaunch)return;
        if(!access.allowed()){if(manual){stopProbe();access.showRegistration(this,this::paintAccess);}return;}
        checkingLaunch=true;stopProbe();
        access.refresh(true,()->{checkingLaunch=false;paintAccess();if(!foreground||opening||isFinishing()||!hasWindowFocus())return;if(!access.allowed()){if(manual)access.showRegistration(this,this::paintAccess);return;}launchAuthorized(target,manual);});
    }
    private void launchAuthorized(Class<?> target,boolean manual){
        if(opening||!access.allowed())return;
        access.recordOpen();
        if(UpdateManager.isBusy()){
            if(manual)Toast.makeText(this,"Aguarde a finalização da atualização.",Toast.LENGTH_SHORT).show();
            return;
        }
        opening=true;stopProbe();detectClock.removeCallbacks(monitor);
        WifiRoute route=wifiRoute();if(route!=null){seenNetwork=route.network;seenGateway=route.gateway;}
        Intent intent=new Intent(this,target);
        if(target==W6Activity.class)intent.putExtra("manual_selection",manual).putExtra("expected_model","W6-1500");
        startActivity(intent);
    }
    @Override protected void onResume(){super.onResume();opening=false;foreground=true;
        if(themeDark!=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false))render();
        access.refresh(true,this::paintAccess);paintAccess();refreshAdminBadge(true);detectClock.post(monitor);
        checkForUpdate(false);
    }
    @Override protected void onPause(){foreground=false;detectClock.removeCallbacks(monitor);boolean retry=scanning;stopProbe();if(retry){seenNetwork=null;seenGateway="";}super.onPause();}
    @Override protected void onDestroy(){foreground=false;detectClock.removeCallbacksAndMessages(null);stopProbe();if(updatesPanel!=null)updatesPanel.dismiss();super.onDestroy();}
}

