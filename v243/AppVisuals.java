package br.com.wificonfig;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class AppVisuals {
    final Activity a;
    final boolean dark;
    final int base, paper, ink, muted, blue, edge, iconBg, navy=0xff081b40;
    AppVisuals(Activity a){
        this.a=a;dark=a.getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);
        base=dark?0xff0c1525:0xffeff4fa;paper=dark?0xff15243a:0xffffffff;ink=dark?0xffedf5ff:0xff102441;
        muted=dark?0xffa9bad0:0xff536981;blue=dark?0xff79c5ff:0xff125dcc;edge=dark?0xff30445f:0xffdce6f2;iconBg=dark?0xff203653:0xffe9f2ff;
    }
    int dp(float v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    GradientDrawable surface(int fill,int border,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));if(border!=0)g.setStroke(dp(1),border);return g;
    }
    GradientDrawable gradient(int first,int last,int border,int radius){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{first,last});g.setCornerRadius(dp(radius));if(border!=0)g.setStroke(dp(1),border);return g;
    }
    GradientDrawable headerBg(){return gradient(navy,0xff123962,0,0);}
    TextView text(String value,float size,int color,boolean bold){
        TextView t=new TextView(a);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);return t;
    }
    LinearLayout column(){LinearLayout l=new LinearLayout(a);l.setOrientation(1);return l;}
    void gap(LinearLayout p,int height){p.addView(new View(a),new LinearLayout.LayoutParams(1,dp(height)));}
    void add(LinearLayout parent,View v,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(margin);parent.addView(v,lp);}
    RippleDrawable ripple(Drawable d){return new RippleDrawable(ColorStateList.valueOf(dark?0x3367bcff:0x223879e9),d,null);}
    ImageView picture(String file){
        ImageView v=new ImageView(a);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try(java.io.InputStream in=a.getAssets().open(file)){v.setImageBitmap(BitmapFactory.decodeStream(in));}catch(Exception ignored){}
        return v;
    }
    static final class Icon extends View{
        final String kind;final int color;final Paint p=new Paint(3);
        Icon(Activity a,String kind,int color){super(a);this.kind=kind;this.color=color;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float side=Math.min(getWidth(),getHeight())*.52f;canvas.save();canvas.translate((getWidth()-side)/2,(getHeight()-side)/2);canvas.scale(side/24f,side/24f);
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
            Path path=new Path();
            switch(kind){
              case "gear":
                float[] pts={10,2,9.3f,5,7.3f,5.9f,4.6f,4.4f,2.6f,7.9f,5,10,5,13,2.6f,15.1f,4.6f,18.6f,7.3f,17.1f,9.3f,18,10,21,14,21,14.7f,18,16.7f,17.1f,19.4f,18.6f,21.4f,15.1f,19,13,19,10,21.4f,7.9f,19.4f,4.4f,16.7f,5.9f,14.7f,5,14,2};
                path.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)path.lineTo(pts[i],pts[i+1]);path.close();canvas.drawPath(path,p);canvas.drawCircle(12,11.5f,3,p);break;
              case "history":
                canvas.drawCircle(12,12,9,p);path.moveTo(12,7);path.lineTo(12,12);path.lineTo(15,14);canvas.drawPath(path,p);break;
              case "moon":
                path.moveTo(20.5f,15);path.cubicTo(13,17,7,10,9.5f,3);path.cubicTo(1,5,0,17,9,21);path.cubicTo(13.5f,23,19,20,20.5f,15);path.close();canvas.drawPath(path,p);break;
              case "sun":
                canvas.drawCircle(12,12,4,p);for(int i=0;i<8;i++){double r=i*Math.PI/4;canvas.drawLine((float)(12+7*Math.cos(r)),(float)(12+7*Math.sin(r)),(float)(12+10*Math.cos(r)),(float)(12+10*Math.sin(r)),p);}break;
              case "info":
                canvas.drawCircle(12,12,9,p);canvas.drawLine(12,11,12,16,p);p.setStyle(Paint.Style.FILL);canvas.drawCircle(12,7.6f,1.1f,p);break;
              case "back":
                path.moveTo(15,4);path.lineTo(7,12);path.lineTo(15,20);canvas.drawPath(path,p);break;
              case "forward":
                path.moveTo(9,5);path.lineTo(16,12);path.lineTo(9,19);canvas.drawPath(path,p);break;
              case "update":
                canvas.drawArc(3,3,21,21,33,280,false,p);
                path.moveTo(20,3);path.lineTo(20,9);path.lineTo(14,9);canvas.drawPath(path,p);break;
              case "diagnostic":
                canvas.drawRoundRect(2,3,22,21,4,4,p);
                path.moveTo(5,12);path.lineTo(8,12);path.lineTo(10,8);
                path.lineTo(13,16);path.lineTo(16,10);path.lineTo(19,10);canvas.drawPath(path,p);break;
            }
            canvas.restore();
        }
    }
    static View gear(Activity a){
        AppVisuals v=new AppVisuals(a);Icon icon=new Icon(a,"gear",Color.WHITE);
        icon.setBackground(v.ripple(v.gradient(0x19ffffff,0x08ffffff,0x8891b6dc,13)));
        icon.setContentDescription("Configurações");icon.setFocusable(true);return icon;
    }
    LinearLayout header(String title,String kind,Runnable back){
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(16),dp(16),dp(16),dp(16));row.setBackground(headerBg());
        Icon icon=new Icon(a,kind,Color.WHITE);icon.setBackground(ripple(surface(0x19ffffff,0x6691b6dc,12)));row.addView(icon,new LinearLayout.LayoutParams(dp(back!=null?48:40),dp(back!=null?48:40)));
        if(back!=null){icon.setContentDescription("Voltar");icon.setFocusable(true);icon.setOnClickListener(v->back.run());}else icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView titleView=text(title,21,Color.WHITE,true);titleView.setPadding(dp(12),0,0,0);row.addView(titleView,new LinearLayout.LayoutParams(0,-2,1));return row;
    }
    View row(String title,String subtitle,String kind,Runnable action){
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(74));row.setPadding(dp(12),dp(10),dp(10),dp(10));row.setBackground(ripple(surface(paper,edge,15)));
        Icon ic=new Icon(a,kind,blue);ic.setBackground(surface(iconBg,0,12));ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(ic,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout words=column();words.setPadding(dp(11),0,dp(3),0);words.addView(text(title,15,ink,true));gap(words,4);words.addView(text(subtitle,12,muted,false));row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        Icon arrow=new Icon(a,"forward",blue);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(arrow,new LinearLayout.LayoutParams(dp(22),dp(28)));row.setFocusable(true);row.setOnClickListener(v->action.run());return row;
    }
    TextView action(String title,Runnable run,boolean primary){
        TextView t=text(title,15,primary?Color.WHITE:blue,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setPadding(dp(10),dp(10),dp(10),dp(10));
        t.setBackground(ripple(primary?gradient(0xff1465d1,0xff0042c8,0,13):surface(iconBg,edge,13)));t.setFocusable(true);t.setOnClickListener(v->run.run());return t;
    }
    static void showSettings(Activity a,Runnable themeChanged){
        showSettings(a,themeChanged,null);
    }
    static void showSettings(Activity a,Runnable themeChanged,Runnable updates){
        showSettings(a,themeChanged,updates,null);
    }
    static void showSettings(Activity a,Runnable themeChanged,Runnable updates,Runnable diagnostic){
        AppVisuals v=new AppVisuals(a);Dialog dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=v.column();panel.setBackground(v.surface(v.base,v.edge,23));panel.setClipToOutline(true);
        panel.addView(v.header("Configurações","gear",null),new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content=v.column();content.setPadding(v.dp(14),v.dp(14),v.dp(14),v.dp(14));scroll.addView(content);panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        v.add(content,v.row("Histórico de configuração","Instalações registradas","history",()->{dialog.dismiss();InstallationHistory.show(a);}),0);
        v.add(content,v.row("Alterar tema",v.dark?"Mudar para tema claro":"Mudar para tema escuro",v.dark?"sun":"moon",()->{dialog.dismiss();a.getSharedPreferences("installation_options",0).edit().putBoolean("dark_ui",!v.dark).apply();themeChanged.run();}),9);
        if(updates!=null)v.add(content,v.row("Atualizações","Consultar nova versão","update",()->{dialog.dismiss();updates.run();}),9);
        if(diagnostic!=null)v.add(content,v.row("Diagnóstico inteligente","Testar a conexão Wi-Fi","diagnostic",()->{dialog.dismiss();diagnostic.run();}),9);
        v.add(content,v.row("Sobre o Sistema","Conheça o aplicativo","info",()->{dialog.dismiss();showAbout(a);}),9);
        v.add(content,v.action("Fechar",()->dialog.dismiss(),false),14);
        dialog.setContentView(panel);dialog.show();
        if(dialog.getWindow()!=null){Window w=dialog.getWindow();w.setBackgroundDrawableResource(android.R.color.transparent);int width=Math.min(v.dp(440),a.getResources().getDisplayMetrics().widthPixels-v.dp(32));w.setLayout(width,-2);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.55f);}
    }
    // The dashboard owns the asynchronous check and supplies its status to this UI.
    static final class UpdatesPanel {
        final AppVisuals v;
        final Dialog dialog;
        final TextView title, description, checkAction, updateAction;
        final ProgressBar spinner;
        UpdatesPanel(Activity a,String installedVersion,Runnable check,Runnable update,Runnable dismissed){
            v=new AppVisuals(a);
            dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout panel=v.column();
            panel.setBackground(v.surface(v.base,v.edge,23));panel.setClipToOutline(true);
            panel.addView(v.header("Atualizações","update",null),new LinearLayout.LayoutParams(-1,-2));
            ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
            LinearLayout content=v.column();content.setPadding(v.dp(14),v.dp(14),v.dp(14),v.dp(14));
            scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
            panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

            LinearLayout version=v.column();version.setPadding(v.dp(14),v.dp(13),v.dp(14),v.dp(13));
            version.setBackground(v.surface(v.paper,v.edge,15));v.add(content,version,0);
            v.add(version,v.text("Versão instalada",12,v.muted,false),0);
            v.add(version,v.text(installedVersion,22,v.ink,true),4);

            LinearLayout status=v.column();status.setPadding(v.dp(14),v.dp(14),v.dp(14),v.dp(14));
            status.setBackground(v.surface(v.paper,v.edge,15));v.add(content,status,10);
            LinearLayout heading=new LinearLayout(a);heading.setGravity(Gravity.CENTER_VERTICAL);v.add(status,heading,0);
            spinner=new ProgressBar(a);spinner.setIndeterminateTintList(ColorStateList.valueOf(v.blue));
            LinearLayout.LayoutParams spinLp=new LinearLayout.LayoutParams(v.dp(22),v.dp(22));spinLp.rightMargin=v.dp(10);
            heading.addView(spinner,spinLp);spinner.setVisibility(View.GONE);
            spinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            title=v.text("Consultar atualizações",17,v.ink,true);
            title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            description=v.text("Verifique se há uma nova versão do aplicativo.",14,v.muted,false);
            description.setLineSpacing(v.dp(3),1f);v.add(status,description,7);

            updateAction=v.action("Atualizar",update,true);v.add(content,updateAction,14);
            updateAction.setVisibility(View.GONE);
            checkAction=v.action("Consultar atualizações",check,true);v.add(content,checkAction,9);
            LinearLayout footer=v.column();footer.setPadding(v.dp(14),0,v.dp(14),v.dp(14));
            v.add(footer,v.action("Fechar",()->dialog.dismiss(),false),0);panel.addView(footer,new LinearLayout.LayoutParams(-1,-2));
            dialog.setContentView(panel);
            dialog.setOnDismissListener(d->dismissed.run());
        }
        void show(){
            dialog.show();
            Window w=dialog.getWindow();
            if(w!=null){
                w.setBackgroundDrawableResource(android.R.color.transparent);
                int width=Math.min(v.dp(440),v.a.getResources().getDisplayMetrics().widthPixels-v.dp(32));
                int height=Math.min(v.dp(490),v.a.getResources().getDisplayMetrics().heightPixels-v.dp(80));
                w.setLayout(width,Math.max(v.dp(220),height));
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.55f);
            }
        }
        boolean isShowing(){return dialog.isShowing();}
        void dismiss(){dialog.dismiss();}
        void paint(String heading,String copy,boolean checking,boolean available,boolean checked){
            title.setText(heading);description.setText(copy);
            spinner.setVisibility(checking?View.VISIBLE:View.GONE);
            updateAction.setVisibility(available&&!checking?View.VISIBLE:View.GONE);
            checkAction.setText(checking?"Consultando…":checked?"Consultar novamente":"Consultar atualizações");
            boolean secondary=available&&!checking;
            checkAction.setTextColor(secondary?v.blue:Color.WHITE);
            checkAction.setBackground(v.ripple(secondary?v.surface(v.iconBg,v.edge,13):v.gradient(0xff1465d1,0xff0042c8,0,13)));
            checkAction.setEnabled(!checking);checkAction.setAlpha(checking?.55f:1f);
        }
    }
    static void showAbout(Activity a){
        AppVisuals v=new AppVisuals(a);
        Dialog dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout root=v.column();root.setBackgroundColor(v.base);
        root.addView(v.header("Sobre o Sistema","back",()->dialog.dismiss()),new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout content=v.column();content.setPadding(v.dp(16),v.dp(20),v.dp(16),v.dp(18));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        LinearLayout card=v.column();card.setGravity(Gravity.CENTER_HORIZONTAL);card.setPadding(v.dp(20),v.dp(24),v.dp(20),v.dp(22));card.setBackground(v.surface(v.paper,v.edge,20));card.setElevation(v.dp(v.dark?0:2));content.addView(card,new LinearLayout.LayoutParams(-1,-2));
        ImageView logo=v.picture("logo.png");logo.setContentDescription("Wi-Fi Config");card.addView(logo,new LinearLayout.LayoutParams(v.dp(70),v.dp(70)));
        TextView brand=v.text("Wi-Fi Config",24,v.ink,true);brand.setGravity(Gravity.CENTER);v.add(card,brand,13);
        View line=new View(a);line.setBackgroundColor(v.edge);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,v.dp(1));lp.topMargin=v.dp(20);lp.bottomMargin=v.dp(19);card.addView(line,lp);
        TextView body=v.text("O Wi-Fi Config nasceu para facilitar a vida de quem trabalha em campo. A ideia é configurar roteadores e ONTs em menos de um minuto, automatizando etapas que antes tomavam tempo.\n\nAssim, sobra mais tempo para os atendimentos, o dia a dia do técnico fica mais fácil e a produtividade aumenta.",16,v.ink,false);body.setLineSpacing(v.dp(5),1.04f);card.addView(body,new LinearLayout.LayoutParams(-1,-2));
        content.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));
        TextView credit=v.text("Desenvolvido por",11,v.muted,false);credit.setGravity(Gravity.CENTER);v.add(content,credit,24);
        ImageView signature=v.picture("signature.png");signature.setColorFilter(v.blue,PorterDuff.Mode.SRC_IN);signature.setContentDescription("Gabriel Vinícius");LinearLayout.LayoutParams signLp=new LinearLayout.LayoutParams(v.dp(160),v.dp(32));signLp.gravity=Gravity.CENTER_HORIZONTAL;signLp.topMargin=v.dp(6);content.addView(signature,signLp);
        dialog.setContentView(root);dialog.show();
        if(dialog.getWindow()!=null){Window w=dialog.getWindow();w.setLayout(-1,-1);w.setStatusBarColor(v.navy);w.setNavigationBarColor(v.base);w.getDecorView().setSystemUiVisibility(v.dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
    }
}
