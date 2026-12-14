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
 void choice(LinearLayout parent,String file,String name,String subtitle,Class<?> target,boolean dark){
  int ink=dark?0xffedf4ff:0xff122440, muted=dark?0xffa5b7d0:0xff536881, accent=dark?0xff86b9ff:0xff155bc4;
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(12),dp(14),dp(14),dp(14));
  card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x243b82f6),surface(dark?0xff14243a:0xffFFFFFF,dark?0xff304562:0xffdbe5f2,20),null));
  card.setElevation(dp(3));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);parent.addView(card,p);
  LinearLayout well=new LinearLayout(this);well.setGravity(Gravity.CENTER);well.setBackground(bg(dark?0xff1c304b:0xffeef4fc,15));card.addView(well,new LinearLayout.LayoutParams(dp(108),dp(104)));ImageView pic=image(file,88);well.addView(pic,new LinearLayout.LayoutParams(dp(98),dp(88)));
  LinearLayout text=new LinearLayout(this);text.setOrientation(1);text.setPadding(dp(14),0,dp(5),0);card.addView(text,new LinearLayout.LayoutParams(0,-2,1));
  TextView brand=label("TP-LINK",10,muted,true);brand.setLetterSpacing(.12f);text.addView(brand);TextView model=label(name,23,ink,true);text.addView(model);
  text.addView(label(name.equals("AX3000")?"XX530V":"XC220-G3",12,muted,false));
  TextView chip=label(name.equals("AX3000")?"Wi-Fi 6":"Wi-Fi 5",11,accent,true);chip.setPadding(dp(8),dp(4),dp(8),dp(4));chip.setBackground(bg(dark?0xff203956:0xffeaf2ff,8));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.topMargin=dp(7);text.addView(chip,cp);
  TextView arrow=label("›",27,accent,true);arrow.setGravity(Gravity.CENTER);arrow.setBackground(bg(dark?0xff203956:0xffedf4ff,12));card.addView(arrow,new LinearLayout.LayoutParams(dp(32),dp(36)));
  card.setContentDescription(name+" "+subtitle);card.setFocusable(true);card.setOnClickListener(v->{if(opening)return;opening=true;startActivity(new Intent(this,target));});
 }
 @Override public void onCreate(Bundle b){super.onCreate(b);boolean dark=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);
  int base=dark?0xff0b1525:0xfff0f4fa, ink=dark?0xffedf4ff:0xff122440, muted=dark?0xffa5b7d0:0xff536881;
  getWindow().setStatusBarColor(0xff0b2345);getWindow().setNavigationBarColor(base);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(base);scroll.setVerticalScrollBarEnabled(false);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
  LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setPadding(dp(22),dp(22),dp(22),dp(28));GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff0b2345,0xff123d75});gradient.setCornerRadii(new float[]{0,0,0,0,dp(28),dp(28),dp(28),dp(28)});hero.setBackground(gradient);root.addView(hero);
  LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);hero.addView(brand);ImageView logo=image("logo.png",48);brand.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView title=label("Wi-Fi Config",24,Color.WHITE,true);title.setPadding(dp(10),0,0,0);brand.addView(title);
  TextView eyebrow=label("CONFIGURAÇÃO DE REDE",11,0xff8ebcf8,true);eyebrow.setLetterSpacing(.14f);eyebrow.setPadding(0,dp(24),0,dp(7));hero.addView(eyebrow);hero.addView(label("Tudo pronto para\ncomeçar.",29,Color.WHITE,true));TextView desc=label("Configure seu equipamento em poucos passos.",14,0xffc3d6f1,false);desc.setPadding(0,dp(8),0,0);hero.addView(desc);
  LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(20),dp(24),dp(20),dp(18));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);content.addView(heading);heading.addView(label("Equipamentos",21,ink,true),new LinearLayout.LayoutParams(0,-2,1));TextView count=label("2 modelos",12,muted,false);heading.addView(count);
  TextView intro=label("Selecione o modelo que deseja configurar.",13,muted,false);intro.setPadding(0,dp(5),0,dp(3));content.addView(intro);choice(content,"ont.png","AX3000","TP-Link • Wi-Fi 6",MainActivity.class,dark);choice(content,"xc.png","AC1200","TP-Link • Wi-Fi 5",XcActivity.class,dark);
  View spacer=new View(this);content.addView(spacer,new LinearLayout.LayoutParams(-1,0,1));TextView footer=label("Desenvolvido por Gabriel de Lima",11,muted,false);footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(24),0,dp(8));content.addView(footer);
 }
 @Override protected void onResume(){super.onResume();opening=false;}
}