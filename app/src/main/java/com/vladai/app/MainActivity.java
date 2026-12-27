package com.vladai.app;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.*;
public class MainActivity extends Activity {
 TeamAI team;
 DistillationMemory distillation;
 LearningMemory learned;
 ConceptMemory concepts;

 Button research; LinearLayout root; TextView history; EditText input; ScrollView scroll;
 volatile VladLM languageModel; volatile VladLM2 languageModelV2; String log=""; NeuralCore core; WordMemory words; AnswerMemory answers; FactMemory facts; KnowledgeBase knowledge; DialogueMemory dialogue;
 private void append(String s){log+="\n"+s+"\n";if(log.length()>30000)log=log.substring(log.length()-30000);history.setText(log);getSharedPreferences("chat",0).edit().putString("log",log).apply();scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
 public void onCreate(Bundle b){super.onCreate(b);
 core=new NeuralCore(getSharedPreferences("core",0));
 learned=new LearningMemory(getSharedPreferences("learned",0));
 concepts=new ConceptMemory(getSharedPreferences("concepts",0));
 dialogue=new DialogueMemory(getSharedPreferences("dialogue",0));
 knowledge=new KnowledgeBase(getSharedPreferences("knowledge",0));
 facts=new FactMemory(getSharedPreferences("facts",0));
 answers=new AnswerMemory(getSharedPreferences("answers",0));
 words=new WordMemory(getSharedPreferences("words",0));

 root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xfff7f7f8);root.setPadding(dp(10),dp(6),dp(10),dp(10));setContentView(root);
 TextView title=new TextView(this);title.setText("VladAI");title.setTextSize(21);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setTextColor(0xff202123);title.setPadding(dp(12),dp(8),0,dp(8));LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);root.addView(header); Button menuHeader=chip("☰");menuHeader.setTextSize(18);menuHeader.setBackground(round(0xffeeeeef));header.addView(menuHeader);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
 Button menu=chip("☰  Меню");
 research=chip("Научный поиск");
 Button teamButton=chip("Совместная работа");
 Button learn=chip("Автообучение");
 scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
 history=new TextView(this);history.setTextSize(16);history.setTextColor(0xff202123);history.setPadding(dp(14),dp(18),dp(14),dp(18));history.setLineSpacing(dp(3),1);history.setTextIsSelectable(true);scroll.addView(history);
 log=getSharedPreferences("chat",0).getString("log","VladAI: Привет! Чем помочь?\n");history.setText(log);
 LinearLayout composer=new LinearLayout(this);composer.setGravity(Gravity.CENTER_VERTICAL);root.addView(composer);
 input=new EditText(this);input.setHint("Спроси что угодно…");input.setHintTextColor(0xff777777);input.setTextColor(0xff171717);input.setMaxLines(5);input.setBackground(round(0xffeeeeef));input.setPadding(dp(16),dp(13),dp(16),dp(13));input.setTextSize(16);composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
 Button send=chip("↑");send.setTextSize(20);send.setTextColor(0xffffffff);send.setBackground(round(0xff202123));send.setPadding(dp(10),dp(4),dp(10),dp(4));composer.addView(send,new LinearLayout.LayoutParams(dp(48),dp(48)));
 research.setOnClickListener(v->{String q=input.getText().toString().trim();if(q.isEmpty()){input.setError("Введи тему исследования");return;}input.setText("");research.setEnabled(false);append("Ты: "+q+"\nVladAI: Ищу публикации…");new Thread(()->{String result;try{result=Research.run(q);}catch(Exception e){result="Ошибка поиска: "+e.getMessage();}final String answer=result;runOnUiThread(()->{append("VladAI: "+answer);research.setEnabled(true);
 if(answer.contains("Источники и аннотации:")){
  new android.app.AlertDialog.Builder(this).setTitle("Сохранить подборку?")
   .setMessage("Тема: "+q+"\nМатериалы будут сохранены как результаты поиска, а не как проверенные факты.")
   .setNegativeButton("Не сохранять",null).setPositiveButton("Сохранить",(d,w)->{
    knowledge.put(q+" => "+answer);learned.learn(q+" => "+answer);append("VladAI: Подборка сохранена.");
   }).show();
 }
 });}).start();});
 team=new TeamAI(getSharedPreferences("team",0));distillation=new DistillationMemory(getApplicationContext());teamButton.setOnClickListener(v->teamMenu());
 learn.setOnClickListener(v->autoMenu());
 menuHeader.setOnClickListener(v->showMenu(research,teamButton,learn,send));
 autoStart();
 loadLanguageModel();
 send.setOnClickListener(v->{String s=input.getText().toString().trim(); if(s.isEmpty())return; input.setText("");
 android.content.SharedPreferences taskState=getSharedPreferences("task_state",0);
 String lower=s.toLowerCase(java.util.Locale.ROOT);
 if(!s.startsWith("/") && taskState.getBoolean("awaiting",false)){
  taskState.edit().putBoolean("awaiting",false).putString("spec",s).apply();
  String a="Записал задачу: "+s+"\nПока я не умею самостоятельно писать полноценные программы. Могу сохранить описание для дальнейшей работы.";
  dialogue.add(s,a);append("Ты: "+s+"\nVladAI: "+a);return;
 }
 if(!s.startsWith("/") && lower.matches("(сделаешь|напишешь|можешь написать|помоги написать|напиши|сделай) (скрипт|код|программу)[?!. ]*")){
  taskState.edit().putBoolean("awaiting",true).apply();
  String a="Да, давай разберёмся. Что должен делать скрипт?";
  dialogue.add(s,a);append("Ты: "+s+"\nVladAI: "+a);return;
 }
 String reply;
 if(s.equals("/помощь")) reply="/связь понятие => объяснение; /связи; /удалисвязь понятие; /урок вопрос => ответ — сохранить проверенный урок; /уроки; /забылурок вопрос; /учить текст — обучение; /запомни вопрос => ответ; /забудь вопрос; /статус; /эволюция — состояние Evolution Engine; /экспортобучения — выгрузить датасет; /очистить — очистить чат; /факт ключ => значение; /факты; /удалифакт ключ; /дайфакт ключ; /знание вопрос => ответ; /знания; /удализнание вопрос; /контекст; /сбросконтекста; /модель вопрос — тест старой модели; /модель2 вопрос — тест BPE-модели v2.";
 else if(s.startsWith("/связь ")) reply=concepts.teach(s.substring(7))?"Связь сохранена.":"Формат: /связь понятие => объяснение";
 else if(s.equals("/связи")) reply=concepts.list();
 else if(s.startsWith("/удалисвязь ")) reply=concepts.remove(s.substring(12))?"Связь удалена.":"Связь не найдена.";
 else if(s.startsWith("/урок ")) reply=learned.learn(s.substring(6))?"Урок сохранён.":"Формат: /урок вопрос => проверенный ответ";
 else if(s.equals("/уроки")) reply=learned.list();
 else if(s.startsWith("/забылурок ")) reply=learned.remove(s.substring(11))?"Урок удалён.":"Урок не найден.";
 else if(s.equals("/контекст")) reply=dialogue.recentContext();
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
 else if(s.equals("/эволюция")) reply=EvolutionEngine.report(getApplicationContext(),distillation);
 else if(s.equals("/экспортобучения")) { android.content.Intent export=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT); export.addCategory(android.content.Intent.CATEGORY_OPENABLE); export.setType("application/x-ndjson"); export.putExtra(android.content.Intent.EXTRA_TITLE,"vladai_teacher_dataset.jsonl"); startActivityForResult(export,77); reply="Выбери место для сохранения датасета. После сохранения загрузи JSONL в Kaggle."; }
 else if(s.equals("/статус")) reply="Обновлений весов: "+core.trainingSteps()+"; словарных связей: "+words.size()+"; ответов: "+answers.size()+"; фактов: "+facts.size()+"; знаний: "+knowledge.size();
 else if(dialogue.isFollowUp(s)) reply=dialogue.expandPrevious();
 else { String query=s; reply=facts.get(s); if(reply==null)reply=answers.match(query); if(reply==null)reply=learned.find(query); if(reply==null)reply=concepts.find(query); if(reply==null)reply=knowledge.search(query);
  if(isSmallTalk(s)) reply=new Reasoning(learned,knowledge,facts,answers).respond(s);
  if(reply==null && !s.startsWith("/") && team!=null && team.hasConfiguredProvider()){
   final String question=s;
   append("Ты: "+question+"\nVladAI: Анализирую задачу…");
   send.setEnabled(false);
   new Thread(()->{
    String generated;
    try{generated=new CognitiveEngine(team).respond(question,dialogue.recentContext());}
    catch(Exception e){generated="Не удалось получить ответ от API: "+e.getMessage();}
    final String answer=generated==null||generated.trim().isEmpty()?"Пустой ответ от API. Попробуй ещё раз.":generated.trim();
    runOnUiThread(()->{dialogue.add(question,answer);append("VladAI: "+answer);send.setEnabled(true);});
   }).start();return;
  }
  if(reply==null && languageModelV2!=null && (s.startsWith("/модель2 ") || !s.startsWith("/"))){
   final String question=s.startsWith("/модель2 ")?s.substring(9).trim():s;
   final String prompt=dialogue.recentContext()+"Ты: "+question+"\nVladAI:";
   append("Ты: "+question+"\nVladAI: Формирую ответ локальной моделью…");
   send.setEnabled(false);
   new Thread(()->{
    String generated;
    try{generated=languageModelV2.generate(prompt,48,0.72f,24);}
    catch(Exception e){generated="Ошибка BPE-модели v2: "+e.getMessage();}
    final String answer=generated.isEmpty()?"Модель пока не смогла сформировать ответ. Можно уточнить вопрос или воспользоваться поиском.":generated;
    runOnUiThread(()->{dialogue.add(question,answer);append("VladAI: "+answer);send.setEnabled(true);});
   }).start();return;
  }
  if(reply==null && languageModel!=null && s.startsWith("/модель ")){
   final String question=s.substring(8).trim();
   append("Ты: "+question+"\nVladAI: Думаю локально…");
   send.setEnabled(false);
   new Thread(()->{
    String generated;
    try{generated=languageModel.generate("Вопрос: "+question+"\nОтвет:",96,0.72f,40);}
    catch(Exception e){generated="Локальная генерация завершилась ошибкой: "+e.getMessage();}
    final String answer=generated.isEmpty()?"Пока не смог сформировать ответ. Попробуй переформулировать вопрос.":generated;
    runOnUiThread(()->{dialogue.add(question,answer);append("VladAI: "+answer);send.setEnabled(true);});
   }).start();return;
  }
  if(reply==null)reply=new Reasoning(learned,knowledge,facts,answers).respond(query); if(reply==null)reply="Пока не знаю ответа. Можешь уточнить вопрос или отдельно запустить научный поиск.";
  dialogue.add(s,reply); }
 log+="\nТы: "+s+"\nVladAI: "+reply+"\n"; if(log.length()>30000)log=log.substring(log.length()-30000);
 history.setText(log); getSharedPreferences("chat",0).edit().putString("log",log).apply(); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
 }

 @Override
 protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
  super.onActivityResult(requestCode,resultCode,data);
  if(requestCode!=77||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
  try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
   if(out==null)throw new java.io.IOException("Не удалось открыть файл");
   distillation.exportTo(out);
   Toast.makeText(this,"Датасет экспортирован: "+distillation.count()+" примеров",Toast.LENGTH_LONG).show();
  }catch(Exception e){
   Toast.makeText(this,"Ошибка экспорта: "+e.getMessage(),Toast.LENGTH_LONG).show();
  }
 }

 boolean isSmallTalk(String s){
  String q=s.toLowerCase(java.util.Locale.ROOT).replace('ё','е').trim()
   .replaceAll("[!?,.]+$","").replaceAll("\\s+"," ");
  return q.matches("(привет|приветик|здравствуй|здравствуйте|здарова|хай|доброе утро|добрый день|добрый вечер|как дела|как ты|спасибо|благодарю|пока|до свидания|кто ты|как тебя зовут|ты кто|что ты умеешь|чем можешь помочь)");
 }
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 android.graphics.drawable.GradientDrawable round(int color){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(20));return d;}
 Button chip(String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(0xff202123);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(4),dp(4),dp(4),dp(4));b.setBackgroundTintList(null);b.setBackground(round(0xffeeeeee));return b;}
 void loadLanguageModel(){
  new Thread(()->{
   try{
    VladLM2 v2=new VladLM2(getApplicationContext());
    languageModelV2=v2;
    runOnUiThread(()->append("VladAI: Локальная BPE-модель v2 загружена ("+v2.vocabSize()+" токенов)."));
   }catch(Exception ignored){
    // The regular release may not yet include a v2 training artifact.
   }
   try{
    VladLM loaded=new VladLM(getApplicationContext());
    languageModel=loaded;
    if(languageModelV2==null)runOnUiThread(()->append("VladAI: Загружена экспериментальная модель v1."));
   }catch(Exception ignored){
    // Model assets are optional in development builds.
   }
  }).start();
 }
 void localModel(){
  String q=input.getText().toString().trim();
  if(q.isEmpty()){input.setError("Сначала введи текст");return;}
  input.setText("");append("Ты: "+q+"\nVladAI: Генерирую локально…");
  new Thread(()->{
   String result;
   try{if(languageModelV2!=null)result=languageModelV2.generate("Ты: "+q+"\nVladAI:",120,0.75f,40);else{VladLM model=languageModel!=null?languageModel:new VladLM(getApplicationContext());result=model.generate(q,100,0.72f,40);}}
   catch(Exception e){result="Модель недоступна: "+e.getMessage()+". Нужна сборка с весами.";}
   final String a=result;runOnUiThread(()->append("VladAI (экспериментальная модель): "+a));
  }).start();
 }
 void showMenu(Button research,Button teamButton,Button learn,Button send){
  new android.app.AlertDialog.Builder(this).setTitle("Меню VladAI")
   .setItems(new String[]{"Научный поиск","Совместная работа","Приложения","Автообучение","Команды","Локальная нейросеть"},(d,w)->{
    if(w==0)research.performClick();else if(w==1)teamButton.performClick();else if(w==2)appsMenu();else if(w==3)learn.performClick();else if(w==5)localModel();else{input.setText("/помощь");send.performClick();}
   }).show();
 }
 void appsMenu(){
  android.content.SharedPreferences p=getSharedPreferences("apps",0);
  String[] defaults={"GitHub","CapCut"};
  String[] names=new String[2+p.getInt("count",0)];
  for(int i=0;i<names.length;i++)names[i]=i<2?defaults[i]:p.getString("name"+i,"Приложение");
  new android.app.AlertDialog.Builder(this).setTitle("Приложения")
   .setItems(names,(d,i)->openApp(i,names[i]))
   .setPositiveButton("Добавить",(d,w)->addApp()).setNeutralButton("Удалить из списка",(d,w)->removeApp()).setNegativeButton("Закрыть",null).show();
 }
 void removeApp(){
  android.content.SharedPreferences p=getSharedPreferences("apps",0);
  int count=p.getInt("count",0);
  if(count==0){Toast.makeText(this,"Нет добавленных приложений",Toast.LENGTH_SHORT).show();appsMenu();return;}
  String[] names=new String[count];for(int i=0;i<count;i++)names[i]=p.getString("name"+(i+2),"Приложение");
  new android.app.AlertDialog.Builder(this).setTitle("Удалить из списка")
   .setItems(names,(d,w)->{
    int index=w+2;android.content.SharedPreferences.Editor e=p.edit();
    for(int j=index;j<count+1;j++){e.putString("name"+j,p.getString("name"+(j+1),""));e.putString("pkg"+j,p.getString("pkg"+(j+1),""));}
    e.remove("name"+(count+1)).remove("pkg"+(count+1)).putInt("count",count-1).apply();appsMenu();
   }).setNegativeButton("Отмена",(d,w)->appsMenu()).show();
 }
 void addApp(){
  android.content.Intent launch=new android.content.Intent(android.content.Intent.ACTION_MAIN);
  launch.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
  java.util.List<android.content.pm.ResolveInfo> list=getPackageManager().queryIntentActivities(launch,0);
  java.util.ArrayList<String> labels=new java.util.ArrayList<>(), packages=new java.util.ArrayList<>();
  android.content.SharedPreferences p=getSharedPreferences("apps",0);
  java.util.HashSet<String> seen=new java.util.HashSet<>();
  seen.add("com.github.android");seen.add("com.lemon.lvoverseas");
  for(int i=2;i<2+p.getInt("count",0);i++)seen.add(p.getString("pkg"+i,""));
  for(android.content.pm.ResolveInfo item:list){
   String pkg=item.activityInfo.packageName;
   if(pkg.equals(getPackageName())||!seen.add(pkg))continue;
   labels.add(item.loadLabel(getPackageManager()).toString());packages.add(pkg);
  }
  if(labels.isEmpty()){Toast.makeText(this,"Нет доступных приложений",Toast.LENGTH_SHORT).show();return;}
  new android.app.AlertDialog.Builder(this).setTitle("Выбери приложение")
   .setItems(labels.toArray(new String[0]),(d,w)->{
    int i=2+p.getInt("count",0);
    p.edit().putString("name"+i,labels.get(w)).putString("pkg"+i,packages.get(w)).putInt("count",i-1).apply();appsMenu();
   }).setNegativeButton("Отмена",null).show();
 }
 void openApp(int i,String name){
  String pkg=i==0?"com.github.android":i==1?"com.lemon.lvoverseas":getSharedPreferences("apps",0).getString("pkg"+i,"");
  new android.app.AlertDialog.Builder(this).setTitle(name)
   .setMessage("Можно открыть установленное приложение. Автоматическое управление пока не подключено.")
   .setNegativeButton("Отмена",null).setPositiveButton("Открыть",(d,w)->{
    android.content.Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);
    if(intent!=null)startActivity(intent);else Toast.makeText(this,"Приложение не найдено",Toast.LENGTH_SHORT).show();
   }).show();
 }
 // Curated search curriculum; retrieves sources, does not train a language model.
 static final String[] CURRICULUM={
  "computer programming",
  "software engineering testing debugging software",
  "Java programming language object oriented programming",
  "Python programming language fundamentals",
  "Android application development Java",
  "mathematics linear algebra probability statistics",
  "machine learning fundamentals neural networks",
  "natural language processing information retrieval",
  "scientific method research evaluation",
  "human computer interaction user interface design",
  "computer graphics rendering fundamentals",
  "database systems relational databases"
 };
 void autoMenu(){
  android.content.SharedPreferences p=getSharedPreferences("auto",0);
  new android.app.AlertDialog.Builder(this).setTitle("Автообучение")
   .setMessage("Раз в 6 часов команда подключённых ИИ будет создавать обучающий пример, проверять его в обсуждении и сохранять кандидата в датасет. Также собираются научные материалы. Это пополняет данные, но не меняет веса модели на телефоне: для этого нужен отдельный запуск обучения на GPU. Нужны минимум два API-ключа и интернет; запросы могут быть платными.")
   .setPositiveButton("Включить",(d,w)->{p.edit().putBoolean("enabled",true).putBoolean("automatic",true).apply();TeacherCycle.schedule(this);autoStart();})
   .setNegativeButton("Выключить",(d,w)->{p.edit().putBoolean("enabled",false).apply();TeacherCycle.cancel(this);})
   .setNeutralButton("Отмена",null).show();
 }
 void autoStart(){
  android.content.SharedPreferences p=getSharedPreferences("auto",0);
  if(!p.getBoolean("enabled",false))return;
  long now=System.currentTimeMillis();if(now-p.getLong("last",0)<21600000L)return;
  int index=p.getInt("index",0)%CURRICULUM.length;
  String q=CURRICULUM[index];
  p.edit().putLong("last",now).apply();
  android.util.Log.i("VladAI","Collecting learning material: "+q);
  new Thread(()->{
   String result;try{result=Research.run(q);if(!result.contains("Источники и аннотации:")){String fallback=Research.run("computer science "+q);if(fallback.contains("Источники и аннотации:"))result=fallback;}}catch(Exception e){result="Ошибка поиска: "+e.getMessage();}
   final String a=result;runOnUiThread(()->{
    if(a.contains("Источники и аннотации:")){
     if(!knowledge.contains(q))knowledge.put(q+" => "+a);
     p.edit().putInt("index",(index+1)%CURRICULUM.length).apply();
     android.util.Log.i("VladAI","Learning material saved for: "+q);
    }else{p.edit().remove("last").apply();android.util.Log.w("VladAI","Learning collection failed: "+a);}
   });
  }).start();
 }

 void teamMenu(){
  new android.app.AlertDialog.Builder(this).setTitle("Команда ИИ")
   .setItems(new String[]{"Запустить задачу","Настроить участников"},(d,w)->{if(w==0)startTeam();else configureTeam();}).show();
 }
 void configureTeam(){
  new android.app.AlertDialog.Builder(this).setTitle("Поставщик API")
   .setItems(TeamAI.NAMES,(d,w)->editProvider(w)).show();
 }
 void editProvider(int i){
  LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(24,8,24,8);
  EditText url=new EditText(this);url.setHint("HTTPS URL API");url.setText(team.endpoint(i));fields.addView(url);
  EditText model=new EditText(this);model.setHint("ID модели");model.setText(team.model(i));fields.addView(model);
  EditText key=new EditText(this);key.setHint("API-ключ");key.setInputType(129);key.setText(team.key(i));fields.addView(key);
  Button portal=new Button(this);portal.setText("Открыть кабинет API");fields.addView(portal);
  portal.setOnClickListener(v->{String[] links={"https://platform.openai.com/api-keys","https://platform.claude.com/keys/api-keys","https://platform.deepseek.com/api_keys","https://console.x.ai","https://aistudio.google.com/apikey","","","https://console.groq.com/keys"};
   if(links[i].isEmpty()){android.widget.Toast.makeText(this,"Укажи URL совместимого API вручную",0).show();return;}
   try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(links[i])));}catch(Exception e){android.widget.Toast.makeText(this,"Не удалось открыть браузер",0).show();}
  });
  new android.app.AlertDialog.Builder(this).setTitle(TeamAI.NAMES[i]).setMessage("Ключ хранится в данных приложения. Пустой ключ отключает участника. Для «Астра» и «Другой» нужен OpenAI-совместимый API.").setView(fields)
   .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{
    team.save(i,url.getText().toString(),model.getText().toString(),key.getText().toString());configureTeam();
   }).show();
 }
 void startTeam(){
  String task=input.getText().toString().trim();if(task.isEmpty()){input.setError("Сначала введи задачу");return;}
  boolean[] selected=new boolean[TeamAI.NAMES.length];StringBuilder names=new StringBuilder();int count=0;
  for(int i=0;i<selected.length;i++)if(!team.key(i).isEmpty()){selected[i]=true;count++;names.append(TeamAI.NAMES[i]).append(", ");}
  if(count<2){new android.app.AlertDialog.Builder(this).setMessage("Настрой минимум два API-ключа.").setPositiveButton("Настроить",(d,w)->configureTeam()).setNegativeButton("Отмена",null).show();return;}
  new android.app.AlertDialog.Builder(this).setTitle("Отправить задачу команде?")
   .setMessage("Задача будет отправлена: "+names+". Ответы будут переданы всем участникам для обсуждения, затем первому ответившему для итога. До 2 запросов на участника и ещё один на итог. API могут быть платными.")
   .setNegativeButton("Отмена",null).setPositiveButton("Запустить",(d,w)->{
    input.setText("");append("Ты: "+task+"\nVladAI: Команда работает…");
    new Thread(()->{String result;try{result=team.run(task,selected);}catch(Exception e){result="Ошибка: "+e.getMessage();}
     final boolean saved=distillation.add(task,result);final int total=distillation.count();final String a=result;runOnUiThread(()->append("VladAI: "+a+(saved?"\n\nКандидат для обучения сохранён. Всего примеров: "+total:"\n\nИтог не сохранён: недостаточно данных или нет общего ответа.")));}).start();
   }).show();
 }
}
