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

public class EquipmentActivity extends Activity {
    private boolean opening=false, themeDark=false;
    private int base, ink, muted, accent, paper, edge, wellColor;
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
        TextView brandLabel=label(brand+"  ·  "+device,11,muted,"sans-serif-medium");add(details,brandLabel,0);
        TextView modelLabel=label(model,22,ink,"sans-serif-medium");modelLabel.setSingleLine(true);
        if(Build.VERSION.SDK_INT>=26)modelLabel.setAutoSizeTextTypeUniformWithConfiguration(17,22,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        add(details,modelLabel,4);
        TextView specLabel=label(spec,12,muted,"sans-serif");add(details,specLabel,5);
        LinearLayout cta=new LinearLayout(this);cta.setOrientation(LinearLayout.HORIZONTAL);cta.setGravity(Gravity.CENTER_VERTICAL);
        TextView action=label("Configurar",13,accent,"sans-serif-medium");cta.addView(action,new LinearLayout.LayoutParams(-2,-2));
        TextView arrow=label("›",24,accent,"sans-serif-medium");arrow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams arrowLp=new LinearLayout.LayoutParams(dp(22),dp(25));arrowLp.leftMargin=dp(3);cta.addView(arrow,arrowLp);add(details,cta,6);

        card.setContentDescription("Configurar "+brand+" "+model+", "+spec);
        card.setFocusable(true);card.setClickable(true);
        card.setOnClickListener(v->{if(opening)return;opening=true;startActivity(new Intent(this,target));});
    }
    @Override protected void onCreate(Bundle b){super.onCreate(b);render();}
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
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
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

        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(20),dp(16),dp(14));
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        add(content,label("Selecione o equipamento",22,ink,"sans-serif-medium"),0);
        choice(content,"ont.png","TP-Link","XX530V","AX3000  ·  Wi-Fi 6","ONT",MainActivity.class);
        choice(content,"xc.png","TP-Link","XC220-G3","AC1200  ·  Wi-Fi 5","ONT",XcActivity.class);
        choice(content,"ax2.webp","Huawei","AX2","WS7001  ·  Wi-Fi 6","Roteador",HuaweiActivity.class);
        content.addView(new View(this),new LinearLayout.LayoutParams(-1,0,1));
        TextView footer=label("Desenvolvido por Gabriel de Lima  ·  V2.0.29",10.5f,muted,"sans-serif");
        footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(15),0,dp(5));add(content,footer,0);
    }
    @Override protected void onResume(){super.onResume();opening=false;
        if(themeDark!=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false))render();
    }
}
