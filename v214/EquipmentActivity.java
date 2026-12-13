package br.com.wificonfig;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
 void choice(LinearLayout parent,String file,String name,String subtitle,Class<?> target,boolean dark){LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(14),dp(18),dp(14),dp(18));card.setBackground(bg(dark?0xff172337:0xfff5f8fe,18));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(14);parent.addView(card,p);ImageView pic=image(file,95);card.addView(pic,new LinearLayout.LayoutParams(dp(124),dp(95)));LinearLayout text=new LinearLayout(this);text.setOrientation(1);text.setPadding(dp(14),0,0,0);card.addView(text,new LinearLayout.LayoutParams(0,-2,1));text.addView(label(name,21,dark?Color.WHITE:0xff142139,true));text.addView(label(subtitle,14,dark?0xffb7c9e4:0xff49627f,false));TextView arrow=label("›",30,0xff508aeb,true);card.addView(arrow);card.setContentDescription(name+" "+subtitle);card.setFocusable(true);card.setOnClickListener(v->{if(opening)return;opening=true;startActivity(new Intent(this,target));});}
 @Override public void onCreate(Bundle b){super.onCreate(b);boolean dark=getSharedPreferences("installation_options",0).getBoolean("dark_ui",false);getWindow().setStatusBarColor(0xff09244d);getWindow().setNavigationBarColor(0xff09244d);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(0xff09244d);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(22),dp(32),dp(22),dp(24));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);ImageView logo=image("logo.png",76);root.addView(logo);TextView title=label("Wi-Fi Config",28,Color.WHITE,true);title.setGravity(Gravity.CENTER);root.addView(title);TextView intro=label("Selecione o equipamento",19,0xffdceaff,true);intro.setPadding(0,dp(30),0,dp(4));root.addView(intro);root.addView(label("Escolha o modelo que deseja configurar.",14,0xffb7c9e4,false));choice(root,"ont.png","AX3000","TP-Link • Wi-Fi 6",MainActivity.class,dark);choice(root,"xc.png","AC1200","TP-Link • Wi-Fi 5",XcActivity.class,dark);TextView footer=label("Desenvolvido por Gabriel de Lima",12,0xffb7c9e4,false);footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(28),0,0);root.addView(footer);}
 @Override protected void onResume(){super.onResume();opening=false;}
}