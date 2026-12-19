package br.com.wificonfig;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;

/** Explicit, read-only Wi-Fi diagnostics. No equipment or router configuration is changed. */
public final class DiagnosticActivity extends Activity {
    private AppVisuals v;
    private ScrollView scroll;
    private LinearLayout statusCard,resultList;
    private CheckBox includeInternet;
    private TextView statusTitle,statusDetail,primary;
    private ProgressBar progress;
    private NetworkDiagnostics.Job job;
    private boolean running=false,canceling=false,started=false,foreground=false;
    private int runId=0;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        v=new AppVisuals(this);
        render();
    }

    private void render(){
        getWindow().setStatusBarColor(v.navy);
        getWindow().setNavigationBarColor(v.base);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                |View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                |(v.dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));

        LinearLayout root=v.column();
        root.setBackgroundColor(v.base);
        LinearLayout header=v.header("Diagnóstico inteligente","back",()->closeScreen());
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=v.column();body.setPadding(v.dp(16),v.dp(16),v.dp(16),v.dp(18));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));

        LinearLayout introduction=card();
        LinearLayout introHead=new LinearLayout(this);introHead.setGravity(Gravity.CENTER_VERTICAL);
        introduction.addView(introHead,new LinearLayout.LayoutParams(-1,-2));
        AppVisuals.Icon icon=new AppVisuals.Icon(this,"diagnostic",v.blue);
        icon.setBackground(v.surface(v.iconBg,0,12));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        introHead.addView(icon,new LinearLayout.LayoutParams(v.dp(44),v.dp(44)));
        TextView introTitle=v.text("Avalie sua conexão Wi-Fi",19,v.ink,true);introTitle.setPadding(v.dp(11),0,0,0);
        introHead.addView(introTitle,new LinearLayout.LayoutParams(0,-2,1));
        TextView intro=v.text("Conecte o celular ao Wi-Fi que deseja testar. O diagnóstico não modifica configurações nem solicita senhas do equipamento.",14,v.muted,false);
        intro.setLineSpacing(v.dp(3),1f);v.add(introduction,intro,12);
        v.add(body,introduction,0);

        LinearLayout options=card();
        includeInternet=new CheckBox(this);includeInternet.setText("Incluir teste de internet");
        includeInternet.setTextColor(v.ink);includeInternet.setTextSize(15);includeInternet.setMinimumHeight(v.dp(48));
        includeInternet.setButtonTintList(new ColorStateList(new int[][]{
                new int[]{android.R.attr.state_checked},new int[]{}},new int[]{v.blue,v.muted}));
        includeInternet.setChecked(false);
        options.addView(includeInternet,new LinearLayout.LayoutParams(-1,-2));
        TextView explanation=v.text("Opcional: consulta DNS e HTTPS ao Google pela rede Wi-Fi, sem usar os dados móveis. O serviço externo pode receber o IP e o horário do acesso. Sem esta opção, somente a rede local será testada.",13,v.muted,false);
        explanation.setLineSpacing(v.dp(3),1f);v.add(options,explanation,5);v.add(body,options,11);

        LinearLayout status=card();statusCard=status;
        statusTitle=v.text("Pronto para testar",17,v.ink,true);
        statusTitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        v.add(status,statusTitle,0);
        statusDetail=v.text("Toque em Iniciar diagnóstico para começar.",14,v.muted,false);
        statusDetail.setLineSpacing(v.dp(3),1f);v.add(status,statusDetail,7);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminateTintList(ColorStateList.valueOf(v.blue));
        progress.setProgressTintList(ColorStateList.valueOf(v.blue));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(v.edge));
        LinearLayout.LayoutParams barSize=new LinearLayout.LayoutParams(-1,v.dp(8));barSize.topMargin=v.dp(13);
        status.addView(progress,barSize);progress.setVisibility(View.GONE);
        v.add(body,status,11);

        resultList=v.column();resultList.setVisibility(View.GONE);v.add(body,resultList,13);

        LinearLayout footer=new LinearLayout(this);
        boolean stacked=getResources().getConfiguration().screenWidthDp<360||getResources().getConfiguration().fontScale>1.2f;
        footer.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);footer.setPadding(v.dp(16),v.dp(8),v.dp(16),v.dp(12));
        footer.setBackgroundColor(v.base);
        primary=v.action("Iniciar diagnóstico",()->{if(running)cancelRun();else beginRun();},true);
        TextView close=v.action("Fechar",()->closeScreen(),false);
        if(stacked){v.add(footer,primary,0);v.add(footer,close,8);}
        else{
            footer.addView(primary,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=v.dp(9);close.setMinWidth(v.dp(96));
            footer.addView(close,lp);
        }
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));

        root.setOnApplyWindowInsetsListener((view,insets)->{
            int l,t,r,b;
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                l=bars.left;t=bars.top;r=bars.right;b=bars.bottom;
            }else{
                l=insets.getSystemWindowInsetLeft();t=insets.getSystemWindowInsetTop();
                r=insets.getSystemWindowInsetRight();b=insets.getSystemWindowInsetBottom();
            }
            view.setPadding(l,0,r,b);
            header.setPadding(v.dp(16),v.dp(16)+t,v.dp(16),v.dp(16));
            return Build.VERSION.SDK_INT>=30?WindowInsets.CONSUMED:insets.consumeSystemWindowInsets();
        });
        setContentView(root);root.requestApplyInsets();
    }

    private LinearLayout card(){
        LinearLayout card=v.column();card.setPadding(v.dp(15),v.dp(14),v.dp(15),v.dp(14));
        card.setBackground(v.surface(v.paper,v.edge,17));card.setElevation(v.dp(v.dark?0:1f));
        return card;
    }

    private boolean valid(int id){return id==runId&&!isFinishing()&&!isDestroyed();}

    private void beginRun(){
        if(running||!foreground||isFinishing()||isDestroyed())return;
        if(UpdateManager.isBusy()){
            Toast.makeText(this,"Aguarde a finalização da atualização.",Toast.LENGTH_SHORT).show();return;
        }
        final int id=++runId;final boolean internet=includeInternet.isChecked();
        started=true;running=true;canceling=false;includeInternet.setEnabled(false);
        resultList.removeAllViews();resultList.setVisibility(View.GONE);
        statusTitle.setText("Diagnóstico em andamento");
        statusDetail.setText("Identificando a rede Wi-Fi…");
        progress.setVisibility(View.VISIBLE);progress.setIndeterminate(true);
        setPrimary("Cancelar diagnóstico",false,true);showStatus();
        try{
            NetworkDiagnostics.Job pending=NetworkDiagnostics.start(getApplicationContext(),internet,new NetworkDiagnostics.Callback(){
                @Override public void onProgress(String phase,int completed,int total){
                    if(!valid(id)||!running||canceling)return;
                    String caption=phase==null||phase.isEmpty()?"Executando testes…":phase;
                    if(total>0){
                        progress.setIndeterminate(false);progress.setMax(total);
                        int done=Math.max(0,Math.min(total,completed));progress.setProgress(done);
                        caption+="\n"+done+" de "+total+" etapas";
                    }else{progress.setIndeterminate(true);}
                    statusDetail.setText(caption);
                }
                @Override public void onComplete(NetworkDiagnostics.Report report){
                    if(!valid(id)||!running)return;
                    showReport(report);
                }
            });
            if(valid(id)&&running)job=pending;
            else if(pending!=null&&!pending.isFinished())pending.cancel();
            if(valid(id)&&running&&job==null)showUnavailable();
        }catch(Exception ignored){if(valid(id)&&running)showUnavailable();}
    }

    private void setPrimary(String label,boolean emphasized,boolean enabled){
        primary.setText(label);
        primary.setEnabled(enabled);primary.setAlpha(enabled?1f:.55f);
        primary.setTextColor(emphasized?Color.WHITE:v.blue);
        primary.setBackground(v.ripple(emphasized?v.gradient(0xff1465d1,0xff0042c8,0,13):v.surface(v.iconBg,v.edge,13)));
    }

    private void cancelRun(){
        if(!running||canceling)return;
        canceling=true;statusTitle.setText("Cancelando diagnóstico");
        statusDetail.setText("Aguarde o encerramento dos testes em andamento.");
        setPrimary("Cancelando…",false,false);
        if(job!=null)job.cancel();
    }

    private void resetControls(){
        running=false;canceling=false;job=null;progress.setVisibility(View.GONE);
        includeInternet.setEnabled(true);
        setPrimary(started?"Repetir diagnóstico":"Iniciar diagnóstico",true,true);
    }

    private void showUnavailable(){
        resetControls();
        statusTitle.setText("Não foi possível executar");
        statusDetail.setText("O diagnóstico não foi concluído. Tente novamente.");showStatus();
    }

    private void showStatus(){
        if(!foreground||statusCard==null)return;
        scroll.post(()->{
            if(foreground&&!isFinishing()&&!isDestroyed())scroll.scrollTo(0,Math.max(0,statusCard.getTop()-v.dp(8)));
        });
    }

    private void showReport(NetworkDiagnostics.Report report){
        resetControls();
        if(report==null){showUnavailable();return;}
        statusTitle.setText(report.canceled?"Diagnóstico cancelado":"Diagnóstico concluído");
        String summary=report.summary;
        statusDetail.setText(summary==null||summary.trim().isEmpty()?
            (report.canceled?"Os resultados abaixo são parciais.":"Consulte os resultados abaixo."):summary);
        resultList.removeAllViews();
        if(report.findings!=null&&!report.findings.isEmpty()){
            resultList.setVisibility(View.VISIBLE);
            v.add(resultList,v.text(report.canceled?"Resultados parciais":"Resultados dos testes",18,v.ink,true),0);
            String scope=report.internetRequested?"Escopo solicitado: rede local e internet pelo Wi-Fi.":"Escopo solicitado: rede local. Internet não testada.";
            v.add(resultList,v.text(scope,13,v.muted,false),5);
            for(NetworkDiagnostics.Finding finding:report.findings){if(finding!=null)addFinding(finding);}
        }else{resultList.setVisibility(View.GONE);}
        showStatus();
    }

    private void addFinding(NetworkDiagnostics.Finding finding){
        LinearLayout card=card();
        TextView title=v.text(finding.title==null?"Etapa":finding.title,16,v.ink,true);
        String label;int ink,back;
        switch(finding.state==null?NetworkDiagnostics.State.UNAVAILABLE:finding.state){
            case OK:
                label="Verificado";ink=v.dark?0xff86efac:0xff166534;back=v.dark?0xff18382d:0xffdcfce7;break;
            case WARNING:
                label="Atenção";ink=v.dark?0xfffde68a:0xff92400e;back=v.dark?0xff4b340e:0xfffef3c7;break;
            case ERROR:
                label="Falha no teste";ink=v.dark?0xfffecaca:0xff991b1b;back=v.dark?0xff472c35:0xfffee2e2;break;
            case SKIPPED:
                label="Não realizado";ink=v.muted;back=v.iconBg;break;
            default:
                label="Não confirmado";ink=v.muted;back=v.iconBg;
        }
        TextView badge=v.text(label,12,ink,true);badge.setPadding(v.dp(9),v.dp(5),v.dp(9),v.dp(5));
        badge.setBackground(v.surface(back,0,12));
        boolean stacked=getResources().getConfiguration().screenWidthDp<360||getResources().getConfiguration().fontScale>1.2f;
        if(stacked){
            v.add(card,title,0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.topMargin=v.dp(7);
            card.addView(badge,lp);
        }else{
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=v.dp(8);row.addView(badge,lp);
            v.add(card,row,0);
        }
        if(finding.detail!=null&&!finding.detail.trim().isEmpty()){
            TextView detail=v.text(finding.detail,14,v.ink,false);detail.setLineSpacing(v.dp(3),1f);v.add(card,detail,9);
        }
        if(finding.recommendation!=null&&!finding.recommendation.trim().isEmpty()){
            TextView recommendation=v.text("Orientação: "+finding.recommendation,13,v.muted,false);
            recommendation.setLineSpacing(v.dp(3),1f);v.add(card,recommendation,8);
        }
        v.add(resultList,card,9);
    }

    private void closeScreen(){
        ++runId;
        if(job!=null&&!job.isFinished())job.cancel();
        job=null;
        finish();
    }
    @Override public void onBackPressed(){closeScreen();}
    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;super.onPause();}
    @Override protected void onStop(){
        if(running&&!isFinishing())cancelRun();
        super.onStop();
    }
    @Override protected void onDestroy(){
        ++runId;
        if(job!=null&&!job.isFinished())job.cancel();
        job=null;
        super.onDestroy();
    }
}
