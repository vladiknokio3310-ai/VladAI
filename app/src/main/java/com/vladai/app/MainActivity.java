package com.vladai.app;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.*;
public class MainActivity extends Activity {
 LinearLayout root; TextView history; EditText input; ScrollView scroll;
 String log=""; NeuralCore core; WordMemory words;
 public void onCreate(Bundle b){super.onCreate(b);
 core=new NeuralCore(getSharedPreferences("core",0));
 words=new WordMemory(getSharedPreferences("words",0));
 root=new LinearLayout(this); root.setOrientation(1); root.setPadding(24,32,24,24); setContentView(root);
 TextView title=new TextView(this); title.setText("VladAI • 0.4"); title.setTextSize(26); root.addView(title);
 scroll=new ScrollView(this); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
 history=new TextView(this); history.setTextSize(18); scroll.addView(history);
 log=getSharedPreferences("chat",0).getString("log","VladAI: Привет! Для обучения напиши /учить и текст.\n"); history.setText(log);
 input=new EditText(this); input.setHint("/учить текст или /статус"); root.addView(input);
 Button send=new Button(this); send.setText("Отправить"); root.addView(send);
 send.setOnClickListener(v->{String s=input.getText().toString().trim(); if(s.isEmpty())return; input.setText("");
 String reply;
 if(s.startsWith("/учить ")){int n=core.train(s.substring(7));words.train(s.substring(7));reply="Обучение завершено. Обновлений: "+n;}
 else if(s.equals("/статус")) reply="Обновлений весов: "+core.trainingSteps()+"; словарных связей: "+words.size();
 else { reply=words.generate(s); if(reply.isEmpty())reply=core.generate(s); }
 log+="\nТы: "+s+"\nVladAI: "+reply+"\n"; if(log.length()>30000)log=log.substring(log.length()-30000);
 history.setText(log); getSharedPreferences("chat",0).edit().putString("log",log).apply(); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
 }
}
