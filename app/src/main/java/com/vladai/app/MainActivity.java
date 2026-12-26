package com.vladai.app;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.*;
public class MainActivity extends Activity {
 LinearLayout root; TextView history; EditText input; ScrollView scroll;
 String log="";
 public void onCreate(Bundle b){super.onCreate(b);
 root=new LinearLayout(this); root.setOrientation(1); root.setPadding(24,32,24,24); setContentView(root);
 TextView title=new TextView(this); title.setText("VladAI • 0.1"); title.setTextSize(26); root.addView(title);
 scroll=new ScrollView(this); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
 history=new TextView(this); history.setTextSize(18); scroll.addView(history);
 log=getSharedPreferences("chat",0).getString("log","VladAI: Привет! Это прототип. Модель ещё не подключена.\n"); history.setText(log);
 input=new EditText(this); input.setHint("Сообщение"); root.addView(input);
 Button send=new Button(this); send.setText("Отправить"); root.addView(send);
 send.setOnClickListener(v->{String s=input.getText().toString().trim(); if(s.isEmpty())return; input.setText(""); log+="\nТы: "+s+"\nVladAI: Сообщение сохранено. Ядро ИИ пока не обучено.\n"; history.setText(log); getSharedPreferences("chat",0).edit().putString("log",log).apply(); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
 }
}
