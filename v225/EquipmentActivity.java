package br.com.wificonfig;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
public class EquipmentActivity extends Activity {
 boolean opening=false;
 int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}
 GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 TextView label(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 ImageView image(String file,int height){ImageView v=new ImageView(this);v.setScaleType(ImageView.ScaleType.FIT_CENTER);try(java.io.InputStream in=getAssets().open(file)){v.setImageBitmap(BitmapFactory.decodeStream(in));}catch(Exception ignored){}v.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(height)));return v;}
 GradientDrawable surface(int color,int stroke,int radius){GradientDrawable d=bg(color,radius);d.setStroke(dp(1),stroke);return d;}
 void choice(LinearLayout parent,String file,String brandName,String modelName,String spec,String type,Class<?> target,boolean dark){
  int ink=dark?0xffedf4ff:0xff122440, muted=dark?0xffa5b7d0:0xff536881, accent=dark?0xff9fc8ff:0xff155bc4;
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(12),dp(12),dp(12),dp(12));
  card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x283b82f6),surface(dark?0xff14243a:0xffFFFFFF,dark?0xff304562:0xffdce6f1,20),null));
  card.setElevation(dp(2));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);parent.addView(card,p);
  int width=getResources().getConfiguration().screenWidthDp<360?94:116;
  LinearLayout well=new LinearLayout(this);well.setGravity(Gravity.CENTER);well.setPadding(dp(5),dp(5),dp(5),dp(5));well.setBackground(bg(dark?0xff1c304b:0xffedf3fa,15));card.addView(well,new LinearLayout.LayoutParams(dp(width),dp(126)));ImageView pic=image(file,114);well.addView(pic,new LinearLayout.LayoutParams(-1,dp(114)));
  LinearLayout text=new LinearLayout(this);text.setOrientation(1);text.setPadding(dp(14),0,0,0);card.addView(text,new LinearLayout.LayoutParams(0,-2,1));
  TextView brand=label(brandName+"  •  "+type,11,muted,true);brand.setIncludeFontPadding(false);text.addView(brand);
  TextView model=label(modelName,23,ink,true);model.setIncludeFontPadding(false);model.setMaxLines(1);model.setAutoSizeTextTypeUniformWithConfiguration(16,23,1,android.util.TypedValue.COMPLEX_UNIT_SP);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(4);text.addView(model,mp);
  TextView detail=label(spec,12,muted,false);detail.setIncludeFontPadding(false);LinearLayout.LayoutParams dt=new LinearLayout.LayoutParams(-1,-2);dt.topMargin=dp(5);text.addView(detail,dt);
  TextView open=label("Configurar  ›",13,0xffffffff,true);open.setGravity(Gravity.CENTER);open.setIncludeFontPadding(false);open.setPadding(dp(12),0,dp(12),0);open.setBackground(bg(dark?0xff2864ba:0xff155bc4,11));LinearLayout.LayoutParams op=new LinearLayout.LayoutParams(-1,dp(37));op.topMargin=dp(11);text.addView(open,op);
  card.setContentDescription("Configurar "+brandName+" "+modelName+", "+spec);card.setFocusable(true);card.setOnClickListener(v->{if(opening)return;opening=true;startActivity(new Intent(this,target));});
 }
 @Override public void onCreate(Bundle b){super.onCreate(b);boolean dark=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);
  int base=dark?0xff0b1525:0xfff0f4fa, ink=dark?0xffedf4ff:0xff122440, muted=dark?0xffa5b7d0:0xff536881;
  getWindow().setStatusBarColor(0xff0b2345);getWindow().setNavigationBarColor(base);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(base);scroll.setVerticalScrollBarEnabled(false);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
  LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setPadding(dp(20),dp(14),dp(20),dp(18));GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff0b2345,0xff123d75});gradient.setCornerRadii(new float[]{0,0,0,0,dp(28),dp(28),dp(28),dp(28)});hero.setBackground(gradient);root.addView(hero);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|(dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));scroll.setOnApplyWindowInsetsListener((v,insets)->{int l,t,r,bottom;if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());l=bars.left;t=bars.top;r=bars.right;bottom=bars.bottom;}else{l=insets.getSystemWindowInsetLeft();t=insets.getSystemWindowInsetTop();r=insets.getSystemWindowInsetRight();bottom=insets.getSystemWindowInsetBottom();}hero.setPadding(dp(20),dp(14)+t,dp(20),dp(18));v.setPadding(l,0,r,bottom);return insets;});scroll.requestApplyInsets();
  LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);hero.addView(brand,new LinearLayout.LayoutParams(-1,-2));ImageView logo=image("logo.png",48);brand.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView title=label("Wi-Fi Config",24,Color.WHITE,true);title.setIncludeFontPadding(false);title.setPadding(dp(10),0,0,0);brand.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView headline=label("Selecione o equipamento",23,Color.WHITE,true);headline.setIncludeFontPadding(false);headline.setPadding(0,dp(15),0,0);hero.addView(headline,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(4),dp(16),dp(14));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));choice(content,"ont.png","TP-Link","XX530V","AX3000 · Wi-Fi 6","ONT",MainActivity.class,dark);
  choice(content,"xc.png","TP-Link","XC220-G3","AC1200 · Wi-Fi 5","ONT",XcActivity.class,dark);
  choice(content,"ax2.webp","Huawei","AX2","WS7001 · Wi-Fi 6","Roteador",HuaweiActivity.class,dark);
  View spacer=new View(this);content.addView(spacer,new LinearLayout.LayoutParams(-1,0,1));TextView footer=label("Desenvolvido por Gabriel de Lima",11,muted,false);footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(15),0,dp(8));content.addView(footer);
 }
 @Override protected void onResume(){super.onResume();opening=false;}
}