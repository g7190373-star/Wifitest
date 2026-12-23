package br.com.wificonfig;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.json.*;

/** Isolated Intelbras W6-1500 installer; never use TP-Link/Huawei scripts here. */
public final class W6Activity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private ConnectivityManager cm;
    private Network wifi, previous;
    private String host="", adapter="", stage="detect", resumeStage="";
    private boolean active=false, foreground=false, reconnectNeeded=false, inFlight=false, userStarted=false, modelVerified=false, done=false;
    private int epoch=0, consecutiveFailures=0;
    private long stageAt=0;
    private JSONObject config;
    private EditText adminUser,adminPassword,pppoeUser,pppoePassword,ssid24,ssid5,wifiPassword;
    private CheckBox terms,mesh,remote;
    private TextView status,stageLabel,networkLabel,info;
    private Button start,resume,stop,showPanel;
    private ProgressBar progress;
    private WebView web;
    private LinearLayout form, panelContainer;
    private boolean dark=false, showWeb=false;
    private int base,paper,ink,muted,accent,edge;

    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));return t;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void margin(LinearLayout p,View v,int top){LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-1,-2);q.topMargin=dp(top);p.addView(v,q);}
    private EditText field(LinearLayout p,String label,String hint,boolean password){margin(p,text(label,13,muted,true),12);EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setTextColor(ink);e.setHintTextColor(muted);e.setTextSize(15);e.setPadding(dp(12),dp(10),dp(12),dp(10));GradientDrawable g=bg(dark?0xff203653:0xfff3f6fb,11);g.setStroke(dp(1),edge);e.setBackground(g);e.setInputType(InputType.TYPE_CLASS_TEXT|(password?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));e.setSaveEnabled(false);margin(p,e,5);return e;}
    private Button action(String title,boolean primary,Runnable r){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?Color.WHITE:ink);b.setBackgroundTintList(ColorStateList.valueOf(primary?0xff1761cf:(dark?0xff263954:0xffe5edf7)));b.setOnClickListener(v->r.run());return b;}
    private CheckBox box(String s,boolean checked){CheckBox c=new CheckBox(this);c.setText(s);c.setTextColor(ink);c.setTextSize(13);c.setChecked(checked);return c;}
    @Override public void onCreate(Bundle b){super.onCreate(b);cm=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);dark=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);base=dark?0xff0c1525:0xffeff4fa;paper=dark?0xff15243a:Color.WHITE;ink=dark?0xffedf5ff:0xff102441;muted=dark?0xffa9bad0:0xff536981;accent=dark?0xff79c5ff:0xff125dcc;edge=dark?0xff30445f:0xffdce6f2;try(InputStream in=getAssets().open("w6-automation.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] x=new byte[8192];int n;while((n=in.read(x))!=-1)out.write(x,0,n);adapter=new String(out.toByteArray(),StandardCharsets.UTF_8);}catch(Exception ignored){}build();if(adapter.isEmpty()){status.setText("Módulo Intelbras ausente. Não é possível configurar.");start.setEnabled(false);}}
    private void build(){
        getWindow().setStatusBarColor(0xff081b40);getWindow().setNavigationBarColor(base);if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(base);LinearLayout root=column();scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
        LinearLayout header=column();header.setBackgroundColor(0xff081b40);header.setPadding(dp(16),dp(12),dp(16),dp(20));root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,insets)->{int t,l,r,b;if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());android.graphics.Insets ime=insets.getInsets(WindowInsets.Type.ime());t=bars.top;l=bars.left;r=bars.right;b=Math.max(bars.bottom,ime.bottom);}else{t=insets.getSystemWindowInsetTop();l=insets.getSystemWindowInsetLeft();r=insets.getSystemWindowInsetRight();b=insets.getSystemWindowInsetBottom();}header.setPadding(dp(16),dp(12)+t,dp(16),dp(20));v.setPadding(l,0,r,b);return Build.VERSION.SDK_INT>=30?WindowInsets.CONSUMED:insets.consumeSystemWindowInsets();});scroll.requestApplyInsets();
        TextView back=text("‹  Equipamentos",15,0xffb6cbea,true);back.setOnClickListener(v->onBackPressed());margin(header,back,2);margin(header,text("Intelbras W6-1500",25,Color.WHITE,true),14);margin(header,text("AX1500  ·  Wi-Fi 6",13,0xffb6cbea,false),4);
        LinearLayout body=column();body.setPadding(dp(16),dp(14),dp(16),dp(18));root.addView(body,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout state=column();state.setPadding(dp(14),dp(12),dp(14),dp(12));state.setBackground(bg(paper,16));body.addView(state,new LinearLayout.LayoutParams(-1,-2));networkLabel=text("Aguardando conexão Wi-Fi",12,muted,false);margin(state,networkLabel,0);stageLabel=text("Aguardando configuração",17,ink,true);margin(state,stageLabel,5);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgress(0);margin(state,progress,8);status=text("Conecte-se ao W6-1500 e preencha os dados. O modelo será conferido antes de gravar.",14,muted,false);margin(state,status,6);
        form=column();form.setBackground(bg(paper,16));form.setPadding(dp(14),dp(14),dp(14),dp(14));margin(body,form,12);
        margin(form,text("Credenciais do equipamento",16,ink,true),0);adminUser=field(form,"Usuário administrativo","Usuário do painel",false);adminUser.setText("admin");adminPassword=field(form,"Senha administrativa","Senha definida ou a criar",true);
        margin(form,text("Internet / PPPoE",16,ink,true),16);pppoeUser=field(form,"Login PPPoE","Usuário PPPoE",false);pppoePassword=field(form,"Senha PPPoE","Senha PPPoE",true);
        margin(form,text("Redes Wi-Fi",16,ink,true),16);ssid24=field(form,"Nome da rede 2.4 GHz","Nome da rede",false);ssid5=field(form,"Nome da rede 5 GHz","Se vazio, usa nome + _5G",false);wifiPassword=field(form,"Senha Wi-Fi","Senha das duas redes",true);
        terms=box("Li e aceito os termos do fabricante se o assistente inicial os solicitar.",false);margin(form,terms,10);
        mesh=box("Autorizo separar as redes e desabilitar Mesh/Band Steering, se necessário.",false);margin(form,mesh,4);
        remote=box("Aplicar preset de acesso remoto (HTTPS 8443 / HTTP 8080).",true);margin(form,remote,4);
        margin(form,text("O preset libera gerenciamento WAN sem faixa de IP. Use apenas se autorizado pelo provedor.",12,muted,false),4);
        start=action("Configurar tudo",true,this::begin);margin(body,start,12);
        resume=action("Reconectar / continuar",true,this::resumeRun);resume.setVisibility(View.GONE);margin(body,resume,4);
        stop=action("Pausar",false,()->pause("Configuração pausada. Verifique o painel antes de continuar.",true));stop.setVisibility(View.GONE);margin(body,stop,4);
        showPanel=action("Mostrar painel do equipamento",false,()->{showWeb=!showWeb;setPanelVisible(showWeb);showPanel.setText(showWeb?"Ocultar painel do equipamento":"Mostrar painel do equipamento");if(showWeb&&!active&&!done&&web.getUrl()==null)openPanelOnly();});margin(body,showPanel,4);
        panelContainer=column();margin(body,panelContainer,8);web=new WebView(this);panelContainer.addView(web,new LinearLayout.LayoutParams(-1,dp(480)));configureWeb();setPanelVisible(false);
        info=text("Desenvolvido por Gabriel Vinícius",11,muted,false);info.setGravity(android.view.Gravity.CENTER);margin(body,info,16);
    }
    private void setPanelVisible(boolean visible){showWeb=visible;ViewGroup.LayoutParams lp=panelContainer.getLayoutParams();lp.height=visible?dp(480):1;panelContainer.setLayoutParams(lp);panelContainer.setClipChildren(true);web.setAlpha(visible?1f:0f);web.setImportantForAccessibility(visible?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
    private void configureWeb(){WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setSaveFormData(false);s.setCacheMode(WebSettings.LOAD_NO_CACHE);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);s.setBlockNetworkLoads(true);if(Build.VERSION.SDK_INT>=21)CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !allowed(r.getUrl());}@Override public boolean shouldOverrideUrlLoading(WebView v,String u){return !allowed(Uri.parse(u));}@Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){if(!allowed(r.getUrl()))return blocked();if(!userStarted&&!"GET".equals(r.getMethod())&&!"HEAD".equals(r.getMethod()))return blocked();return null;}@Override public WebResourceResponse shouldInterceptRequest(WebView v,String u){return allowed(Uri.parse(u))?null:blocked();}@Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap b){if(!allowed(Uri.parse(u))){v.stopLoading();return;}inFlight=false;}@Override public void onPageFinished(WebView v,String u){if(!allowed(Uri.parse(u)))return;if(active)schedule(200);}@Override public void onReceivedSslError(WebView v,SslErrorHandler h,android.net.http.SslError e){h.cancel();pause("Certificado do painel não confirmado. Nenhum comando adicional enviado.",false);}});
    }
    private WebResourceResponse blocked(){return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
    private static class Route{final Network net;final String ip;Route(Network n,String i){net=n;ip=i;}}
    private boolean privateIp(InetAddress a){if(!(a instanceof Inet4Address)||a.isAnyLocalAddress()||a.isLoopbackAddress())return false;byte[] b=a.getAddress();int x=b[0]&255,y=b[1]&255;return x==10||(x==172&&y>=16&&y<=31)||(x==192&&y==168);}
    private Route findRoute(){try{Route result=null;for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c==null||!c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)||!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))continue;LinkProperties lp=cm.getLinkProperties(n);if(lp==null)continue;Set<String> gateways=new HashSet<>();for(RouteInfo r:lp.getRoutes())if(r.isDefaultRoute()&&privateIp(r.getGateway()))gateways.add(r.getGateway().getHostAddress());if(gateways.size()!=1)continue;if(result!=null)return null;result=new Route(n,gateways.iterator().next());}return result;}catch(Exception e){return null;}}
    private boolean routeValid(){try{Route r=findRoute();return r!=null&&wifi!=null&&wifi.equals(r.net)&&host.equals(r.ip)&&wifi.equals(cm.getBoundNetworkForProcess());}catch(Exception e){return false;}}
    private boolean allowed(Uri uri){if(uri==null||host.isEmpty()||!routeValid()||!host.equals(uri.getHost())||uri.getUserInfo()!=null)return false;String scheme=uri.getScheme();int p=uri.getPort();return ("http".equals(scheme)&&(p==-1||p==80))||("https".equals(scheme)&&(p==-1||p==443));}
    private boolean bind(){Route r=findRoute();if(r==null){status.setText("Conecte-se somente à rede Wi-Fi do Intelbras (sem VPN). A internet não é necessária.");return false;}release(false);try{previous=cm.getBoundNetworkForProcess();if(!cm.bindProcessToNetwork(r.net))return false;wifi=r.net;host=r.ip;networkLabel.setText("Painel local · "+host);web.getSettings().setBlockNetworkLoads(false);web.loadUrl("http://"+host+"/");return true;}catch(Exception e){release(false);return false;}}
    private void release(boolean clear){try{if(wifi!=null&&wifi.equals(cm.getBoundNetworkForProcess()))cm.bindProcessToNetwork(previous);}catch(Exception ignored){}wifi=null;previous=null;host="";if(web!=null){web.getSettings().setBlockNetworkLoads(true);if(clear){web.stopLoading();web.loadUrl("about:blank");}}}
    private void openPanelOnly(){if(bind())status.setText("Painel aberto para inspeção. A automação ainda não foi iniciada.");}
    private String value(EditText e){return e.getText().toString();}
    private boolean ssidOk(String s){return !s.isEmpty()&&s.getBytes(StandardCharsets.UTF_8).length<=32&&s.matches("[\\x20-\\x7E]+")&&!s.trim().isEmpty();}
    private JSONObject getConfig(){String a=value(adminUser).trim(),p=value(adminPassword),u=value(pppoeUser),pw=value(pppoePassword),n=value(ssid24),n5=value(ssid5),w=value(wifiPassword);if(n5.isEmpty())n5=n+"_5G";if(a.isEmpty()||p.isEmpty()||u.isEmpty()||pw.isEmpty()||!ssidOk(n)||!ssidOk(n5)||n.equals(n5)||w.length()<8||w.length()>63||!w.matches("[\\x20-\\x7E]+")){status.setText("Confira os campos: credenciais, SSIDs diferentes de até 32 bytes e senha Wi-Fi de 8–63 caracteres.");return null;}try{return new JSONObject().put("adminUser",a).put("adminPassword",p).put("pppoeUser",u).put("pppoePassword",pw).put("ssid24",n).put("ssid5",n5).put("wifiPassword",w).put("termsAccepted",terms.isChecked()).put("allowMeshDisable",mesh.isChecked()).put("enableRemote",remote.isChecked()).put("remote",new JSONObject().put("httpsEnabled",true).put("httpsPort",8443).put("httpEnabled",true).put("httpPort",8080).put("ipRangeEnabled",false).put("ipv6Enabled",false).put("pingWan",true));}catch(Exception ignored){return null;}}
    private void begin(){if(adapter.isEmpty()||active)return;JSONObject c=getConfig();if(c==null)return;config=c;try{config.put("runId",java.util.UUID.randomUUID().toString());}catch(Exception ignored){}stage="detect";resumeStage="";modelVerified=false;userStarted=true;done=false;reconnectNeeded=false;if(!bind()){userStarted=false;return;}setInputs(false);active=true;epoch++;stageAt=SystemClock.elapsedRealtime();consecutiveFailures=0;start.setVisibility(View.GONE);resume.setVisibility(View.GONE);stop.setVisibility(View.VISIBLE);progress.setIndeterminate(true);stageLabel.setText("Identificando o W6-1500");status.setText("Verificando o modelo antes de enviar comandos.");schedule(350);}
    private void setInputs(boolean enabled){for(int i=0;i<form.getChildCount();i++){View v=form.getChildAt(i);if(v instanceof EditText||v instanceof CheckBox)v.setEnabled(enabled);}}
    private void schedule(long delay){int token=epoch;main.postDelayed(()->{if(token==epoch&&active&&foreground)tick(token);},delay);}
    private void tick(int token){if(inFlight)return;if(!routeValid()){resumeStage=stage;pause("A rede mudou ou ficou indisponível. Reconecte ao mesmo Intelbras e continue.",true);return;}long cap="factory".equals(stage)?150000:55000;if(SystemClock.elapsedRealtime()-stageAt>cap){pause("Tempo esgotado em "+label(stage)+". O último envio pode estar pendente; confira antes de continuar.",true);return;}String url=web.getUrl();if(url==null||!allowed(Uri.parse(url))){schedule(500);return;}
        try{config.put("stage",stage);config.put("resumeStage",resumeStage);config.put("termsAccepted",terms.isChecked());config.put("allowMeshDisable",mesh.isChecked());config.put("enableRemote",remote.isChecked());}catch(Exception e){pause("Dados inválidos.",false);return;}
        inFlight=true;String js="(function(){try{if(!window.W6Automation){"+adapter+"\n}if(!window.W6Automation)return JSON.stringify({status:'WAIT',detail:'Painel em carregamento'});return window.W6Automation.step("+config.toString()+");}catch(e){return JSON.stringify({status:'WAIT',detail:'Aguardando painel'});}})()";
        web.evaluateJavascript(js,raw->{if(token!=epoch)return;inFlight=false;if(!active)return;try{Object obj=new JSONArray("["+raw+"]").opt(0);JSONObject data=obj instanceof JSONObject?(JSONObject)obj:new JSONObject(String.valueOf(obj));consecutiveFailures=0;handle(data);}catch(Exception e){if(++consecutiveFailures>=8)pause("Painel não respondeu ao módulo. Confira a rede.",true);else schedule(650);}});
    }
    private String label(String s){switch(s){case "detect":return "Identificação";case "factory":return "Configuração inicial";case "login":return "Autenticação";case "pppoe":return "Internet / PPPoE";case "remote":return "Acesso remoto";case "channel":return "Canal 6";case "wifi5":return "Wi-Fi 5 GHz";case "wifi24":return "Wi-Fi 2.4 GHz";case "verify":return "Verificação final";default:return "Configuração";}}
    private int percent(String s){switch(s){case "detect":return 5;case "factory":return 18;case "login":return 28;case "pppoe":return 42;case "remote":return 55;case "channel":return 68;case "wifi5":return 78;case "wifi24":return 88;case "verify":return 95;default:return 0;}}
    private boolean validStage(String s){return java.util.Arrays.asList("detect","factory","login","pppoe","remote","channel","wifi5","wifi24","verify","done").contains(s);}
    private String message(String detail){if(detail.equals("MODEL_MISMATCH"))return "O painel não pertence ao Intelbras W6-1500.";
      if(detail.equals("TERMS_REQUIRED"))return "Confirme o aceite dos termos da configuração inicial.";
      if(detail.equals("MESH_DISABLE_REQUIRED")||detail.equals("DISABLE_MESH_IN_PANEL"))return "É necessário desativar o Mesh para separar os nomes das redes.";
      if(detail.equals("FINAL_READBACK_MISMATCH"))return "Uma ou mais configurações não correspondem aos valores solicitados.";
      if(detail.contains("UNCONFIRMED"))return "A gravação foi enviada, mas ainda não foi confirmada.";
      if(detail.startsWith("TIMEOUT"))return "Tempo de espera excedido nesta etapa.";
      if(detail.contains("ERROR")||detail.contains("EXCEPTION"))return "O painel informou um erro nesta etapa.";
      if(detail.contains("SAVE")||detail.contains("CONFIRM")||detail.contains("APPLY"))return "Aguardando a confirmação da gravação.";
      return "Processando "+label(stage)+"…";}
    private void handle(JSONObject o){String result=o.optString("status"),detail=o.optString("detail","");String next=o.optString("nextStage",stage);String requestedResume=o.optString("resumeStage","");if(validStage(requestedResume))resumeStage=requestedResume;if(o.optBoolean("modelVerified"))modelVerified=true;stageLabel.setText(label(stage));progress.setIndeterminate(false);progress.setProgress(percent(stage));if(!detail.isEmpty())status.setText(message(detail));
        switch(result){case "WAIT":case "ACTION":schedule(650);break;
            case "ADVANCE":if(!validStage(next)){pause("Etapa não reconhecida.",false);return;}if(!stage.equals(next)){if(!next.equals("login")&&!next.equals("detect"))resumeStage="";stage=next;stageAt=SystemClock.elapsedRealtime();}schedule(400);break;
            case "RECONNECT":resumeStage=validStage(requestedResume)?requestedResume:(validStage(next)?next:"verify");pause("Reconecte ao mesmo Intelbras / nova rede Wi-Fi e continue. "+message(detail),true);break;
            case "NEED_CONSENT":case "NEED_MANUAL":pause(message(detail)+" Confira o painel e continue.",false);setPanelVisible(true);showPanel.setText("Ocultar painel do equipamento");break;
            case "DONE":if(!modelVerified||!o.optBoolean("verified",false)){pause("O envio terminou, mas a confirmação integral não foi obtida. Reconecte e confira.",true);return;}finishRun(o);break;
            case "ERROR":pause(message(detail)+" Confira o painel.",false);break;
            default:pause("Resposta inesperada do módulo.",false);}
    }
    private void pause(String message,boolean needsNetwork){active=false;inFlight=false;epoch++;reconnectNeeded=needsNetwork;progress.setIndeterminate(false);status.setText(message);stageLabel.setText(needsNetwork?"Confirmação pendente":"Ação necessária");stop.setVisibility(View.GONE);resume.setVisibility(View.VISIBLE);resume.setText(needsNetwork?"Reconectar / continuar":"Continuar");if(!needsNetwork){adminUser.setEnabled(true);adminPassword.setEnabled(true);terms.setEnabled(true);mesh.setEnabled(true);}if(needsNetwork){if(resumeStage.isEmpty())resumeStage=stage;release(false);}}
    private void resumeRun(){if(config==null){begin();return;}if(!reconnectNeeded){try{config.put("termsAccepted",terms.isChecked());config.put("allowMeshDisable",mesh.isChecked());config.put("enableRemote",remote.isChecked());config.put("adminUser",value(adminUser).trim());config.put("adminPassword",value(adminPassword));}catch(Exception ignored){}if(!routeValid()){reconnectNeeded=true;wifiSettings();return;}active=true;epoch++;stageAt=SystemClock.elapsedRealtime();setInputs(false);resume.setVisibility(View.GONE);stop.setVisibility(View.VISIBLE);schedule(100);return;}
        // Always require the technician to confirm that the phone is on this same router.
        new AlertDialog.Builder(this).setTitle("Reconectar ao Intelbras").setMessage("Conecte o celular à nova rede do mesmo W6-1500. Se a alteração Wi-Fi já ocorreu, utilize a senha informada. O modelo será conferido novamente antes de qualquer gravação.").setNegativeButton("Abrir Wi-Fi",(d,w)->wifiSettings()).setPositiveButton("Já estou conectado",(d,w)->{String target=resumeStage.isEmpty()?stage:resumeStage;resumeStage=target;stage="detect";modelVerified=false;if(!bind()){wifiSettings();return;}reconnectNeeded=false;active=true;epoch++;stageAt=SystemClock.elapsedRealtime();setInputs(false);resume.setVisibility(View.GONE);stop.setVisibility(View.VISIBLE);schedule(400);}).show();
    }
    private void wifiSettings(){try{startActivity(new Intent(Build.VERSION.SDK_INT>=29?Settings.Panel.ACTION_WIFI:Settings.ACTION_WIFI_SETTINGS));}catch(Exception e){startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));}}
    private void finishRun(JSONObject o){active=false;done=true;epoch++;stageLabel.setText("Configuração concluída");progress.setProgress(100);status.setText("Modo PPPoE, nomes Wi-Fi, segurança, canal 6 e perfil remoto selecionado conferidos. A senha exata não é exposta na leitura final; a autenticação WAN pode permanecer pendente.");stop.setVisibility(View.GONE);resume.setVisibility(View.GONE);start.setVisibility(View.GONE);try{String sn=InstallationHistory.serial(o.optString("serial",""));JSONObject info=InstallationHistory.make(sn,config.optString("pppoeUser"),System.currentTimeMillis(),"Intelbras W6-1500");if(!sn.isEmpty()){if(!InstallationHistory.duplicate(InstallationHistory.read(this,"records"),sn))InstallationHistory.prepend(this,"records",info);}else InstallationHistory.prepend(this,"pending",info);}catch(Exception ignored){}config=null;adminPassword.setText("");pppoePassword.setText("");wifiPassword.setText("");release(false);}
    @Override protected void onResume(){super.onResume();foreground=true;if(active)schedule(300);else if(!done){Route r=findRoute();networkLabel.setText(r==null?"Aguardando uma rede Wi-Fi local":"Rede Wi-Fi disponível · "+r.ip);}}
    @Override protected void onPause(){foreground=false;super.onPause();}
    @Override public void onBackPressed(){if(active||reconnectNeeded)new AlertDialog.Builder(this).setTitle("Sair da configuração?").setMessage("Nenhum comando será repetido. Uma gravação enviada pode precisar de conferência no painel.").setNegativeButton("Continuar",null).setPositiveButton("Sair",(d,w)->finish()).show();else finish();}
    @Override protected void onDestroy(){active=false;epoch++;main.removeCallbacksAndMessages(null);release(true);if(web!=null){if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);web.destroy();web=null;}config=null;super.onDestroy();}
}
