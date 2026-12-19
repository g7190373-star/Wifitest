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
    private int detectEpoch=0, attempts=0, matchCount=0;
    private long deadline=0;
    private final Runnable monitor=()->monitorWifi();
    private static final long UPDATE_RECHECK_MS=30*60*1000L;
    private static final long UPDATE_RETRY_MS=60*1000L;
    private long lastUpdateCheck=-1;
    private boolean updateChecking=false;
    private UpdateManager.CheckResult updateResult;
    private LinearLayout updateBanner;
    private TextView updateVersion, selectionHeading;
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
        ImageView photo=image(file);FrameLayout.LayoutParams photoSize=new FrameLayout.LayoutParams(-1,-1);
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
    @Override protected void onCreate(Bundle b){super.onCreate(b);cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);render();}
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
        View gear=AppVisuals.gear(this);identity.addView(gear,new LinearLayout.LayoutParams(dp(48),dp(48)));gear.setOnClickListener(v->showSettings());

        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(20),dp(16),dp(14));
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        addUpdateBanner(content);
        selectionHeading=label("Selecione o equipamento",22,ink,"sans-serif-medium");add(content,selectionHeading,0);
        refreshUpdateBanner();
        choice(content,"ont.png","TP-Link","XX530V","AX3000  ·  Wi-Fi 6","ONT",MainActivity.class);
        choice(content,"xc.png","TP-Link","XC220-G3","AC1200  ·  Wi-Fi 5","ONT",XcActivity.class);
        choice(content,"ax2.webp","Huawei","AX2","WS7001  ·  Wi-Fi 6","Roteador",HuaweiActivity.class);
        AppVisuals visual=new AppVisuals(this);
        add(content,visual.row("Diagnóstico inteligente","Testar a conexão Wi-Fi","diagnostic",()->openDiagnostic()),14);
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
        AppVisuals.showSettings(this,()->render(),()->showUpdates(),()->openDiagnostic());
    }
    private void openDiagnostic(){
        // Reuse the existing navigation guard, probe teardown and route bookkeeping.
        // The diagnostic Activity does not run until the user explicitly requests a test.
        if(!foreground||isFinishing()||isDestroyed())return;
        openModel(DiagnosticActivity.class,true);
    }
    public static void showAbout(Activity a){AppVisuals.showAbout(a);}
    private static final String FINGERPRINT="(function(){\nconst g=(x)=>document.getElementById(x);\nconst scripts=[...document.scripts].map(e=>{try{return new URL(e.src,location.href).pathname.toLowerCase()}catch(_){return ''}});\nconst meta=[...document.querySelectorAll('meta[name=\"description\"],meta[name=\"application-name\"],meta[name=\"product\"]')].map(e=>e.content||'').join(' ');\nconst s=(document.title+' '+meta+' '+(document.body?.innerText||'').slice(0,16000)+' '+scripts.join(' ')).toLowerCase();\nconst xxName=/\\bxx530v\\b/.test(s),xcName=/\\bxc220(?:[-_ ]?g3)?\\b/.test(s),hwName=/\\bws7001\\b|\\bhuawei\\s+ax2\\b/.test(s);\nconst xx=!!document.querySelector('a[id^=\"ml1-wanBasic-\"]')||!!(g('usrPPPoEPon')&&g('pwdPPPoEPon')&&g('saveBtnPon'));\nconst xc=!!(g('pc-login-password')&&g('pc-login-btn'))||!!(g('pc-setPwd-new')&&g('pc-setPwd-confirm'));\nconst hwShell=scripts.includes('/views/login/login.js')||scripts.includes('/views/home/home.js');\nconst hw=hwShell&&(!!g('userpassword_ctrl')||!!g('content_wifi_name2G_ctrl')||!!g('wlan_setting_form')||/\\bhuawei\\b/.test(s));\nconst results=[];\nif(xxName||xx)results.push('xx');\nif(xcName||xc&&!xx)results.push('xc');\nif(hwName||hw||(scripts.includes('/pages/guide/guide.js')&&g('guide_user_agree_ctrl_checkbox_option')&&g('privacylink')))results.push('hw');\nreturn results.length===1?results[0]:'';\n})()";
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
    private void monitorWifi(){
        detectClock.removeCallbacks(monitor);
        if(!foreground||opening||isFinishing()||isDestroyed())return;
        if(UpdateManager.isBusy()||!hasWindowFocus()){detectClock.postDelayed(monitor,1200);return;}
        WifiRoute route=wifiRoute();
        if(scanning&&android.os.SystemClock.elapsedRealtime()>=deadline){stopProbe();}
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
            scanning=true;attempts=0;matchCount=0;lastMatch="";deadline=android.os.SystemClock.elapsedRealtime()+23000;
            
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
        if(android.os.SystemClock.elapsedRealtime()>=deadline){stopProbe();return;}
        attempts++;
        if(attempts==23&&"192.168.3.1".equals(probeGateway)&&lastMatch.isEmpty())probe.loadUrl("http://"+probeGateway+"/");
        String current=probe.getUrl();
        if(current==null||!sameLocal(Uri.parse(current),probeGateway)){detectClock.postDelayed(()->checkProbe(epoch),450);return;}
        probe.evaluateJavascript(FINGERPRINT,result->{
            if(epoch!=detectEpoch||!scanning||!foreground||opening)return;
            String match="\"xx\"".equals(result)?"xx":"\"xc\"".equals(result)?"xc":"\"hw\"".equals(result)?"hw":"";
            if(("xx".equals(match)&&!"192.168.1.1".equals(probeGateway))||("hw".equals(match)&&!"192.168.3.1".equals(probeGateway)))match="";
            if(!match.isEmpty()&&match.equals(lastMatch))matchCount++;
            else{lastMatch=match;matchCount=match.isEmpty()?0:1;}
            if(matchCount>=2){
                Class<?> target="xx".equals(match)?MainActivity.class:"xc".equals(match)?XcActivity.class:HuaweiActivity.class;
                openModel(target);return;
            }
            detectClock.postDelayed(()->checkProbe(epoch),450);
        });
    }
    private void stopProbe(){
        ++detectEpoch;scanning=false;lastMatch="";matchCount=0;
        if(probe!=null){
            probe.stopLoading();if(probe.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)probe.getParent()).removeView(probe);
            probe.destroy();probe=null;
        }
        try{if(cm!=null&&probeNetwork!=null&&probeNetwork.equals(cm.getBoundNetworkForProcess()))cm.bindProcessToNetwork(priorNetwork);}catch(Exception ignored){}
        probeNetwork=null;priorNetwork=null;probeGateway="";
    }
    private void openModel(Class<?> target){openModel(target,false);}
    private void openModel(Class<?> target,boolean manual){
        if(opening)return;
        if(UpdateManager.isBusy()){
            if(manual)Toast.makeText(this,"Aguarde a finalização da atualização.",Toast.LENGTH_SHORT).show();
            return;
        }
        opening=true;stopProbe();detectClock.removeCallbacks(monitor);
        WifiRoute route=wifiRoute();if(route!=null){seenNetwork=route.network;seenGateway=route.gateway;}
        startActivity(new Intent(this,target));
    }
    @Override protected void onResume(){super.onResume();opening=false;foreground=true;
        if(themeDark!=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false))render();
        detectClock.post(monitor);
        checkForUpdate(false);
    }
    @Override protected void onPause(){foreground=false;detectClock.removeCallbacks(monitor);boolean retry=scanning;stopProbe();if(retry){seenNetwork=null;seenGateway="";}super.onPause();}
    @Override protected void onDestroy(){foreground=false;detectClock.removeCallbacksAndMessages(null);stopProbe();if(updatesPanel!=null)updatesPanel.dismiss();super.onDestroy();}
}
