package br.com.wificonfig.bifrost;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Native layout for the local, authorized panel extractor.
 * All network, WebView policy, capture, and export operations belong to the Activity.
 * Construct and update on the main thread.
 */
public final class ExtractorUi {
    public interface Actions {
        void onConnect();
        void onMapScreen();
        void onExport();
        void onExportScripts();
        void onClear();
        void onBack();
    }

    private final Activity activity;
    private final boolean dark;
    private final int base,paper,ink,muted,accent,edge,navy,well;
    private final Status wifi,panel,capture;
    private final Button connect,map,export,clear,scripts;

    public ExtractorUi(Activity a, WebView web, Actions actions) {
        if(a==null||web==null||actions==null)throw new IllegalArgumentException("UI requires Activity, WebView and actions");
        activity=a;
        dark=(a.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        base=dark?0xff0c1525:0xffeff4fa;
        paper=dark?0xff15243a:Color.WHITE;
        ink=dark?0xffedf5ff:0xff102441;
        muted=dark?0xffa9bad0:0xff536981;
        accent=dark?0xff79c5ff:0xff125dcc;
        edge=dark?0xff30445f:0xffdce6f2;
        navy=0xff081b40;
        well=dark?0xff203653:0xffe9f2ff;

        a.getWindow().setStatusBarColor(navy);
        a.getWindow().setNavigationBarColor(base);
        a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if(Build.VERSION.SDK_INT>=30)a.getWindow().setDecorFitsSystemWindows(false);
        a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            |View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            |(dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));

        LinearLayout root=column();root.setBackgroundColor(base);
        Configuration config=a.getResources().getConfiguration();
        boolean wideShort=config.screenWidthDp>=600&&config.screenHeightDp<480;

        // Header follows the Wi-Fi Config palette and reserves the safe area for Android.
        LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14),dp(10),dp(14),dp(11));header.setBackground(gradient(navy,0xff123962,0,0));
        BackIcon back=new BackIcon(a);
        back.setBackground(ripple(surface(0x19ffffff,0x6691b6dc,12)));
        back.setContentDescription("Voltar");back.setFocusable(true);back.setOnClickListener(v->actions.onBack());
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout name=column();name.setPadding(dp(12),0,0,0);
        name.addView(text("Bifrost Extractor 2",21,Color.WHITE,true),new LinearLayout.LayoutParams(-1,-2));
        TextView subtitle=text("Mapeamento de painel local",12,0xffb6cbea,false);
        if(!wideShort)add(name,subtitle,4);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));

        // Compact feedback. The Activity supplies the actual connection/capture states.
        LinearLayout statusStrip=new LinearLayout(a);
        boolean compactStatus=wideShort||config.screenWidthDp<340||config.fontScale>1.25f;
        statusStrip.setOrientation(compactStatus?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        statusStrip.setPadding(dp(12),dp(9),dp(12),dp(9));
        wifi=new Status("Wi-Fi",compactStatus);
        panel=new Status("Painel",compactStatus);
        capture=new Status("Captura",compactStatus);
        addStatus(statusStrip,wifi.view,compactStatus,0);
        addStatus(statusStrip,panel.view,compactStatus,7);
        addStatus(statusStrip,capture.view,compactStatus,7);
        if(!wideShort)root.addView(statusStrip,new LinearLayout.LayoutParams(-1,-2));
        setWifiStatus("Não verificado",false);
        setPanelStatus("Aguardando conexão",false);
        setCaptureStatus("Pronta para iniciar",-1);

        // The supplied WebView is the largest, flexible region. Do not modify its settings,
        // client, network, URL, authentication, or JS bridge in this class.
        FrameLayout webFrame=new FrameLayout(a);
        webFrame.setBackground(surface(paper,edge,0));
        webFrame.setPadding(0,dp(1),0,dp(1));
        webFrame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        if(!wideShort)root.addView(webFrame,new LinearLayout.LayoutParams(-1,0,1));

        // Actions stay outside the WebView. On a small display, use two readable rows.
        LinearLayout footer=column();footer.setBackgroundColor(base);
        footer.setPadding(dp(12),dp(9),dp(12),dp(8));
        boolean stacked=wideShort||config.screenWidthDp<390||config.fontScale>1.2f;
        connect=action("Conectar","Conectar ao painel local",true,false,()->actions.onConnect());
        map=action("Mapear tela","Registrar a estrutura e opções técnicas permitidas",false,false,()->actions.onMapScreen());
        export=action("Exportar","Exportar os dados estruturais da captura",false,false,()->actions.onExport());
        clear=action("Limpar","Limpar a captura registrada",false,true,()->actions.onClear());
        LinearLayout first=new LinearLayout(a);
        if(stacked){
            addAction(first,connect,0);addAction(first,map,8);footer.addView(first,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout second=new LinearLayout(a);addAction(second,export,0);addAction(second,clear,8);add(footer,second,8);
        }else{
            addAction(first,connect,0);addAction(first,map,6);addAction(first,export,6);addAction(first,clear,6);
            footer.addView(first,new LinearLayout.LayoutParams(-1,-2));
        }
        scripts=action("Exportar scripts estáticos","Baixar ZIP separado dos pacotes JavaScript reconhecidos; exige revisão",false,false,()->actions.onExportScripts());
        add(footer,scripts,7);
        setScriptsEnabled(false);
        TextView privacy=text("Somente equipamentos autorizados. Coleta técnica local até limpar; não altera configurações ou exporta credenciais.",11.5f,muted,false);
        privacy.setGravity(Gravity.CENTER);privacy.setLineSpacing(dp(2),1f);add(footer,privacy,9);
        // Landscape: move tools into a scrollable side column rather than consuming
        // most of the scarce vertical space. The panel gets the remaining width.
        final ScrollView side;
        if(wideShort){
            LinearLayout middle=new LinearLayout(a);
            side=new ScrollView(a);side.setFillViewport(false);side.setVerticalScrollBarEnabled(false);
            LinearLayout tools=column();side.addView(tools,new ScrollView.LayoutParams(-1,-2));
            tools.addView(statusStrip,new LinearLayout.LayoutParams(-1,-2));
            tools.addView(footer,new LinearLayout.LayoutParams(-1,-2));
            middle.addView(side,new LinearLayout.LayoutParams(dp(218),-1));
            middle.addView(webFrame,new LinearLayout.LayoutParams(0,-1,1));
            root.addView(middle,new LinearLayout.LayoutParams(-1,0,1));
        }else{
            side=null;root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        }
        setActionsEnabled(true,false,false,false);

        // Never draw controls behind status/navigation bars or over the panel's fields.
        // When typing in a router page, hide auxiliary UI to maximize the usable WebView.
        root.setOnApplyWindowInsetsListener((view,insets)->{
            int l,t,r,b;
            boolean keyboard;
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets ime=insets.getInsets(WindowInsets.Type.ime());
                l=bars.left;t=bars.top;r=bars.right;b=Math.max(bars.bottom,ime.bottom);
                keyboard=insets.isVisible(WindowInsets.Type.ime());
            }else{
                l=insets.getSystemWindowInsetLeft();t=insets.getSystemWindowInsetTop();
                r=insets.getSystemWindowInsetRight();b=insets.getSystemWindowInsetBottom();
                keyboard=b>insets.getStableInsetBottom()+dp(80);
            }
            view.setPadding(l,0,r,b);
            header.setPadding(dp(14),dp(10)+t,dp(14),dp(11));
            if(side!=null){side.setVisibility(keyboard?View.GONE:View.VISIBLE);}
            else{
                statusStrip.setVisibility(keyboard?View.GONE:View.VISIBLE);
                footer.setVisibility(keyboard?View.GONE:View.VISIBLE);
            }
            return Build.VERSION.SDK_INT>=30?WindowInsets.CONSUMED:insets.consumeSystemWindowInsets();
        });
        a.setContentView(root);
        root.requestApplyInsets();
    }

    /** Actual Wi-Fi state obtained by the owner; ready is strictly a presentation flag. */
    public void setWifiStatus(String text, boolean ready){wifi.paint(text,ready,-1,false);}
    /** Actual local panel state obtained by the owner. */
    public void setPanelStatus(String text, boolean ready){panel.paint(text,ready,-1,false);}
    /** Capture state and actual event count; pass a negative count to hide the counter. */
    public void setCaptureStatus(String text, int count){capture.paint(text,false,count,true);}

    public void setActionsEnabled(boolean canConnect,boolean canMap,boolean canExport,boolean canClear){
        enabled(connect,canConnect);enabled(map,canMap);enabled(export,canExport);enabled(clear,canClear);
    }

    public void setScriptsEnabled(boolean canExport){enabled(scripts,canExport);}

    private void enabled(Button action,boolean value){
        action.setEnabled(value);action.setAlpha(value?1f:.48f);
    }
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout c=new LinearLayout(activity);c.setOrientation(LinearLayout.VERTICAL);return c;}
    private TextView text(String value,float size,int color,boolean medium){
        TextView t=new TextView(activity);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);
        return t;
    }
    private GradientDrawable surface(int color,int border,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));
        if(border!=0)bg.setStroke(dp(1),border);return bg;
    }
    private GradientDrawable gradient(int first,int last,int border,int radius){
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{first,last});
        bg.setCornerRadius(dp(radius));if(border!=0)bg.setStroke(dp(1),border);return bg;
    }
    private RippleDrawable ripple(Drawable background){
        return new RippleDrawable(ColorStateList.valueOf(dark?0x3367bcff:0x223879e9),background,null);
    }
    private void add(LinearLayout parent,View child,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(margin);parent.addView(child,lp);
    }
    private void addStatus(LinearLayout parent,View child,boolean vertical,int gap){
        LinearLayout.LayoutParams lp;
        if(vertical){lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);}
        else{lp=new LinearLayout.LayoutParams(0,-1,1f);lp.leftMargin=dp(gap);}
        parent.addView(child,lp);
    }
    private void addAction(LinearLayout parent,Button button,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=dp(gap);parent.addView(button,lp);
    }
    private Button action(String label,String hint,boolean primary,boolean destructive,Runnable run){
        Button b=new Button(activity);b.setText(label);b.setAllCaps(false);b.setTextSize(13);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(6),dp(8),dp(6),dp(8));b.setTextColor(primary?Color.WHITE:destructive?(dark?0xfffca5a5:0xffa22f35):accent);
        b.setBackgroundTintList(null);
        b.setBackground(ripple(primary?gradient(0xff1465d1,0xff0042c8,0,12)
            :destructive?surface(dark?0xff322532:0xfffff4f5,dark?0xff68414d:0xffecc5ca,12):surface(well,edge,12)));
        b.setContentDescription(hint);if(Build.VERSION.SDK_INT>=26)b.setTooltipText(hint);
        b.setOnClickListener(v->run.run());return b;
    }

    private final class Status{
        final LinearLayout view;
        final TextView value,counter;
        final String title;
        Status(String title,boolean horizontal){
            this.title=title;
            view=new LinearLayout(activity);view.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
            view.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.TOP);view.setPadding(dp(10),dp(8),dp(10),dp(8));
            view.setBackground(surface(paper,edge,12));
            TextView titleView=text(title,11,muted,true);
            titleView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            value=text("—",12.5f,ink,true);
            value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            counter=text("",11.5f,accent,true);counter.setVisibility(View.GONE);
            LinearLayout details=column();details.addView(value,new LinearLayout.LayoutParams(-1,-2));add(details,counter,3);
            if(horizontal){
                view.addView(titleView,new LinearLayout.LayoutParams(dp(65),-2));
                view.addView(details,new LinearLayout.LayoutParams(0,-2,1f));
            }else{
                view.addView(titleView,new LinearLayout.LayoutParams(-1,-2));add(view,details,4);
            }
        }
        void paint(String text,boolean ready,int count,boolean isCapture){
            String content=text==null||text.trim().isEmpty()?"Não informado":text;
            boolean counted=isCapture&&count>=0;
            String amount=counted?count+(count==1?" evento":" eventos"):"";
            if(!TextUtils.equals(value.getText(),content)){
                value.setText(content);value.setContentDescription(title+": "+content);
            }
            value.setTextColor(ready?(dark?0xff86efac:0xff166534):ink);
            counter.setVisibility(counted?View.VISIBLE:View.GONE);
            if(!TextUtils.equals(counter.getText(),amount))counter.setText(amount);
        }
    }

    private final class BackIcon extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        BackIcon(Activity a){super(a);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float side=Math.min(getWidth(),getHeight())*.52f;c.save();
            c.translate((getWidth()-side)/2f,(getHeight()-side)/2f);c.scale(side/24f,side/24f);
            paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.9f);
            paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
            Path p=new Path();p.moveTo(15,4);p.lineTo(7,12);p.lineTo(15,20);c.drawPath(p,paint);c.restore();
        }
    }
}

