package com.vladai.app;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.*;
public class MainActivity extends Activity {
 Button research; LinearLayout root; TextView history; EditText input; ScrollView scroll;
 String log=""; NeuralCore core; WordMemory words; AnswerMemory answers; FactMemory facts; KnowledgeBase knowledge; DialogueMemory dialogue;
 private void append(String s){log+="\n"+s+"\n";if(log.length()>30000)log=log.substring(log.length()-30000);history.setText(log);getSharedPreferences("chat",0).edit().putString("log",log).apply();scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
 public void onCreate(Bundle b){super.onCreate(b);
 core=new NeuralCore(getSharedPreferences("core",0));
 dialogue=new DialogueMemory(getSharedPreferences("dialogue",0));
 knowledge=new KnowledgeBase(getSharedPreferences("knowledge",0));
 facts=new FactMemory(getSharedPreferences("facts",0));
 answers=new AnswerMemory(getSharedPreferences("answers",0));
 words=new WordMemory(getSharedPreferences("words",0));
 root=new LinearLayout(this); root.setOrientation(1); root.setPadding(24,32,24,24); setContentView(root);
 TextView title=new TextView(this); title.setText("VladAI • 1.0"); title.setTextSize(26); root.addView(title);
 scroll=new ScrollView(this); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
 history=new TextView(this); history.setTextSize(18); scroll.addView(history);
 log=getSharedPreferences("chat",0).getString("log","VladAI: Привет! Для обучения напиши /учить и текст.\n"); history.setText(log);
 input=new EditText(this); input.setHint("Сообщение или /помощь"); root.addView(input);
 research=new Button(this); research.setText("Научный поиск"); root.addView(research);
 research.setOnClickListener(v->{String q=input.getText().toString().trim();if(q.isEmpty()){input.setError("Введи тему исследования");return;}input.setText("");research.setEnabled(false);append("Ты: "+q+"\nVladAI: Поиск научных публикаций…");new Thread(()->{String result;try{result=Research.run(q);}catch(Exception e){result="Ошибка поиска: "+e.getMessage();}final String answer=result;runOnUiThread(()->{append("VladAI: "+answer);research.setEnabled(true);});}).start();});
 Button send=new Button(this); send.setText("Отправить"); root.addView(send);
 send.setOnClickListener(v->{String s=input.getText().toString().trim(); if(s.isEmpty())return; input.setText("");
 String reply;
 if(s.equals("/помощь")) reply="/учить текст — обучение; /запомни вопрос => ответ; /забудь вопрос; /статус; /очистить — очистить чат; /факт ключ => значение; /факты; /удалифакт ключ; /дайфакт ключ; /знание вопрос => ответ; /знания; /удализнание вопрос; /контекст; /сбросконтекста.";
 else if(s.equals("/контекст")) reply="Последний вопрос: "+dialogue.previousQuestion()+"\nОтвет: "+dialogue.previousAnswer();
 else if(s.equals("/сбросконтекста")){dialogue.clear();reply="Контекст очищен.";}
 else if(s.startsWith("/знание ")) reply=knowledge.put(s.substring(8))?"Знание сохранено.":"Формат: /знание вопрос => ответ";
 else if(s.equals("/знания")) reply=knowledge.list();
 else if(s.startsWith("/удализнание ")) reply=knowledge.remove(s.substring(13))?"Знание удалено.":"Знание не найдено.";
 else if(s.startsWith("/факт ")) reply=facts.put(s.substring(6))?"Факт сохранён.":"Формат: /факт ключ => значение";
 else if(s.equals("/факты")) reply=facts.list();
 else if(s.startsWith("/удалифакт ")) reply=facts.remove(s.substring(11))?"Факт удалён.":"Факт не найден.";
 else if(s.startsWith("/дайфакт ")) {reply=facts.get(s.substring(9));if(reply==null)reply="Факт не найден.";}
 else if(s.equals("/очистить")){log="";dialogue.clear();reply="История чата очищена. Обучение сохранено.";}
 else if(s.startsWith("/забудь ")) reply=answers.forget(s.substring(8))?"Ответ удалён.":"Такого ответа нет.";
 else if(s.startsWith("/учить ")){int n=core.train(s.substring(7));words.train(s.substring(7));reply="Обучение завершено. Обновлений: "+n;}
 else if(s.startsWith("/запомни ")) reply=answers.teach(s.substring(9))?"Ответ сохранён.":"Формат: /запомни вопрос => ответ";
 else if(s.equals("/статус")) reply="Обновлений весов: "+core.trainingSteps()+"; словарных связей: "+words.size()+"; ответов: "+answers.size()+"; фактов: "+facts.size()+"; знаний: "+knowledge.size();
 else { String query=s; if(dialogue.isFollowUp(s)&&!dialogue.previousQuestion().isEmpty())query=dialogue.previousQuestion(); reply=knowledge.search(query); if(reply==null)reply=facts.get(s); if(reply==null)reply=answers.match(query); if(reply==null)reply=words.generate(s); if(reply.isEmpty())reply=core.generate(query); dialogue.add(s,reply); }
 log+="\nТы: "+s+"\nVladAI: "+reply+"\n"; if(log.length()>30000)log=log.substring(log.length()-30000);
 history.setText(log); getSharedPreferences("chat",0).edit().putString("log",log).apply(); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
 }
}
