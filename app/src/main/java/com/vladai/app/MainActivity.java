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
 input=new EditText(this);input.setHint("Спроси что угодно…");input.setHintTextColor(0xff777777);input.setTextColor(0xff171717);input.setMaxLines(5);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);input.setBackground(round(0xffeeeeef));input.setPadding(dp(16),dp(13),dp(16),dp(13));input.setTextSize(16);composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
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
 // Offline mode: do not start external teacher cycles automatically.
 // Experimental language models are loaded only on explicit request to save RAM.
 send.setOnClickListener(v->sendMessage(send));
 input.setOnEditorActionListener((v,actionId,event)->{
  boolean enter=event!=null&&event.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER&&event.getAction()==android.view.KeyEvent.ACTION_DOWN;
  if(actionId==android.view.inputmethod.EditorInfo.IME_ACTION_SEND||actionId==android.view.inputmethod.EditorInfo.IME_ACTION_DONE||enter){sendMessage(send);return true;}
  return false;
 });
 }

 void sendMessage(Button send){
  String question=input.getText().toString().trim();
  if(question.isEmpty()||!send.isEnabled())return;
  input.setText("");
  append("Ты: "+question);
  send.setEnabled(false);
  send.setText("…");
  new Thread(()->{
   String answer=null;
   try{
    // Offline-first: ordinary chat never sends messages to external providers.
    answer=offlineTask(question);
    if(answer==null && isSmallTalk(question))answer=smallTalkReply(question);
    if(answer==null)answer=LocalMath.solve(question);
    if(answer==null)answer=facts.get(question);
    if(answer==null)answer=answers.match(question);
    if(answer==null)answer=learned.find(question);
    if(answer==null)answer=concepts.find(question);
    if(answer==null)answer=knowledge.search(question);
    // Prefer a configured main model for questions not answered by local knowledge.
    String providerError=null;
    if(answer==null && team.hasConfiguredProvider()){
     try{answer=team.askBest(question);}catch(Exception e){providerError=e.getMessage();}
    }
    if(answer==null){
     try{
      VladLM2 model=languageModelV2;
      if(model==null){model=new VladLM2(getApplicationContext());languageModelV2=model;}
      String generated=model.generate("Ты: "+question+"\nVladAI:",120,0.7f,40);
      if(generated!=null && generated.codePoints().filter(c->Character.isLetter(c)).count()>=3 && !generated.contains("\uFFFD"))answer="Локальная модель (экспериментально): "+generated.trim();
     }catch(Exception unavailable){
      if(providerError==null)providerError="Локальная модель недоступна: "+unavailable.getMessage();
     }
    }
    if(answer==null)answer=new Reasoning(learned,knowledge,facts,answers).respond(question);
    if(providerError!=null)answer=answer+"\n\nДиагностика: "+providerError;
   }catch(Exception e){
    answer="Не удалось получить ответ: "+e.getMessage();
   }
   final String result=answer==null||answer.trim().isEmpty()?"Не получилось сформировать ответ. Попробуй ещё раз.":answer.trim();
   runOnUiThread(()->{
    dialogue.add(question,result);
    append("VladAI: "+result);
    send.setEnabled(true);
    send.setText("↑");
   });
  }).start();
 }

 @Override
 protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
  super.onActivityResult(requestCode,resultCode,data);
  if(requestCode==78){
   if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;
   try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){
    if(in==null)throw new java.io.IOException("Файл недоступен");
    java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream();
    byte[] block=new byte[4096];int n;
    while((n=in.read(block))!=-1){if(buf.size()+n>24000)throw new java.io.IOException("Файл больше 24 КБ");buf.write(block,0,n);}
    String source=new String(buf.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
    if(source.trim().isEmpty())throw new java.io.IOException("Пустой файл");
    input.setText(input.getText().toString()+"\n\nИсходник для анализа:\n"+source);
    input.setSelection(input.length());
    Toast.makeText(this,"Исходник добавлен в задачу",Toast.LENGTH_SHORT).show();
   }catch(Exception e){Toast.makeText(this,"Ошибка чтения: "+e.getMessage(),Toast.LENGTH_LONG).show();}
   return;
  }
  if(requestCode!=77||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
  try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
   if(out==null)throw new java.io.IOException("Не удалось открыть файл");
   distillation.exportTo(out);
   Toast.makeText(this,"Датасет экспортирован: "+distillation.count()+" примеров",Toast.LENGTH_LONG).show();
  }catch(Exception e){
   Toast.makeText(this,"Ошибка экспорта: "+e.getMessage(),Toast.LENGTH_LONG).show();
  }
 }

 // Deterministic offline tasks: do not mistake a short follow-up for a new question.
 String offlineTask(String question){
  String q=question.toLowerCase(java.util.Locale.ROOT).replace('ё','е');
  boolean calculator=q.contains("калькулятор")||q.contains("канкулятор")||q.contains("калькулятр");
  if(!calculator && q.trim().matches("(питон|python|java|питоне|джава|на питоне|на python|на java|на джаве)")){
   String[] lines=log.split("\n");
   boolean skippedCurrent=false;
   for(int i=lines.length-1;i>=0;i--){
    if(lines[i].startsWith("Ты: ")){
     if(!skippedCurrent){skippedCurrent=true;continue;}
     String previous=lines[i].substring(4).toLowerCase(java.util.Locale.ROOT);
     calculator=previous.contains("калькулятор")||previous.contains("канкулятор");
     break;
    }
   }
  }
  if(!calculator || !(q.contains("скрипт")||q.contains("сделай")||q.contains("напиши")||q.contains("код")||q.trim().matches("(калькулятор|канкулятор|калькулятр|питон|python|java|питоне|джава|на питоне|на python|на java|на джаве)")))return null;
  if(q.contains("java")||q.contains("джава"))return "Калькулятор Java (Main.java):\npublic class Main {\n public static void main(String[] args) {\n  java.util.Scanner s = new java.util.Scanner(System.in);\n  double a=s.nextDouble(); String op=s.next(); double b=s.nextDouble();\n  switch(op){case \"+\": System.out.println(a+b); break; case \"-\": System.out.println(a-b); break; case \"*\": System.out.println(a*b); break; case \"/\": System.out.println(b==0?\"Деление на ноль\":Double.toString(a/b)); break; default: System.out.println(\"Неизвестная операция\");}\n }\n}";
  return "Калькулятор Python (ввод: 2 + 3):\ntry:\n a, op, b = input('Пример: ').split()\n a, b = float(a), float(b)\n if op == '+': print(a+b)\n elif op == '-': print(a-b)\n elif op == '*': print(a*b)\n elif op == '/': print(a/b)\n else: print('Неизвестная операция')\nexcept (ValueError, ZeroDivisionError):\n print('Ошибка ввода или деление на ноль')";
 }
 String smallTalkReply(String s){
  String q=s.toLowerCase(java.util.Locale.ROOT).replace('ё','е').trim();
  if(q.startsWith("как дела")||q.startsWith("как ты"))return "Я на связи. Чем помочь?";
  if(q.startsWith("спасибо")||q.startsWith("благодарю"))return "Пожалуйста!";
  if(q.startsWith("пока")||q.startsWith("до свидания"))return "До встречи!";
  if(q.startsWith("кто ты")||q.startsWith("ты кто")||q.startsWith("как тебя зовут"))return "Я VladAI, экспериментальный ассистент.";
  if(q.startsWith("что ты умеешь")||q.startsWith("чем можешь помочь"))return "Могу выполнять простые локальные задачи. Для сложных вопросов нужна обученная модель или подключённый ИИ.";
  return "Привет! Чем помочь?";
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
  input.setText("");append("Ты: "+q+"\nVladAI: Загружаю локальную нейросеть…");
  new Thread(()->{
   String result;
   try{
    VladLM2 model=languageModelV2;
    if(model==null){model=new VladLM2(getApplicationContext());languageModelV2=model;}
    result=model.generate("Ты: "+q+"\nVladAI:",120,0.75f,40);
    if(result==null||result.trim().isEmpty())result="Модель не смогла сгенерировать ответ. Проверь качество обученных весов.";
   }catch(Exception e){
    result="Локальная модель недоступна: "+e.getMessage()+". Нужна APK-сборка с assets/vladlm2.bin.";
   }
   final String answer=result;
   runOnUiThread(()->append("VladAI (локальная модель): "+answer));
  }).start();
 }
 void showMenu(Button research,Button teamButton,Button learn,Button send){
  new android.app.AlertDialog.Builder(this).setTitle("Меню VladAI")
   .setItems(new String[]{"Научный поиск","Совместная работа","Приложения","Автообучение","Локальная нейросеть"},(d,w)->{
    if(w==0)research.performClick();else if(w==1)teamButton.performClick();else if(w==2)appsMenu();else if(w==3)learn.performClick();else if(w==4)localModel();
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
   .setItems(new String[]{"Запустить задачу","Настроить участников","Команда разработчиков","Добавить исходник в задачу"},(d,w)->{if(w==0)startTeam();else if(w==1)configureTeam();else if(w==2)startDevelopment();else pickSource();}).show();
 }
 void configureTeam(){
  String[] choices={"Единый сервер VladAI (один раз)","Локальные ключи провайдеров"};
  new android.app.AlertDialog.Builder(this).setTitle("Подключение ИИ")
   .setItems(choices,(d,w)->{if(w==0)editGateway();else new android.app.AlertDialog.Builder(this).setTitle("Поставщик API").setItems(TeamAI.NAMES,(x,i)->editProvider(i)).show();}).show();
 }
 void editGateway(){
  android.content.SharedPreferences p=getSharedPreferences("team",0);
  LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(24,8,24,8);
  EditText url=new EditText(this);url.setHint("Адрес Worker, например https://vladai-gateway.xxx.workers.dev");url.setSingleLine(true);url.setText(p.getString("gateway_url",""));fields.addView(url);
  EditText token=new EditText(this);token.setHint("Единый секретный токен приложения");token.setSingleLine(true);token.setInputType(129);token.setText(p.getString("gateway_token",""));fields.addView(token);
  new android.app.AlertDialog.Builder(this).setTitle("Единый сервер VladAI")
   .setMessage("Введи адрес Cloudflare Worker и созданный тобой VLADAI_APP_TOKEN. Ключи OpenAI/DeepSeek/Groq и других провайдеров хранятся на сервере. После сохранения обычный чат будет обращаться к серверу автоматически.")
   .setView(fields).setNegativeButton("Отмена",null)
   .setNeutralButton("Отключить",(d,w)->{team.saveGateway("","");Toast.makeText(this,"Единый сервер отключён",Toast.LENGTH_SHORT).show();})
   .setPositiveButton("Сохранить",(d,w)->{team.saveGateway(url.getText().toString(),token.getText().toString());Toast.makeText(this,"Настройки сервера сохранены",Toast.LENGTH_SHORT).show();})
   .show();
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
 void pickSource(){
  android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
  i.addCategory(android.content.Intent.CATEGORY_OPENABLE);i.setType("*/*");
  try{startActivityForResult(i,78);}catch(Exception e){Toast.makeText(this,"Не удалось открыть файлы",Toast.LENGTH_SHORT).show();}
 }
 void startDevelopment(){
  String task=input.getText().toString().trim();if(task.isEmpty()){input.setError("Введи задачу для разработки");return;}
  boolean[] selected=new boolean[TeamAI.NAMES.length];StringBuilder names=new StringBuilder();int count=0;
  for(int i=0;i<selected.length;i++)if(!team.key(i).isEmpty()&&team.endpoint(i).startsWith("https://")&&!team.model(i).isEmpty()){selected[i]=true;count++;names.append(TeamAI.NAMES[i]).append(", ");}
  if(count<2){new android.app.AlertDialog.Builder(this).setMessage("Для команды разработчиков нужны минимум два настроенных API.").setPositiveButton("Настроить",(d,w)->configureTeam()).setNegativeButton("Отмена",null).show();return;}
  new android.app.AlertDialog.Builder(this).setTitle("Команда разработчиков")
   .setMessage("Задача будет отправлена: "+names+". Участники предложат изменения и проверят друг друга. До двух запросов на участника и один итоговый запрос. Возможна плата. Это план и код для проверки, не автоматическая запись в GitHub.")
   .setNegativeButton("Отмена",null).setPositiveButton("Запустить",(d,w)->{
    input.setText("");append("Ты: "+task+"\nVladAI: Команда разработчиков работает…");
    new Thread(()->{String result;try{result=team.develop(task,selected);}catch(Exception e){result="Ошибка: "+e.getMessage();}
     final String a=result;runOnUiThread(()->{append("VladAI: "+a);offerBridge(task,a);});}).start();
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
     final boolean saved=distillation.add(task,result);final int total=distillation.count();final String a=result;runOnUiThread(()->{append("VladAI: "+a+(saved?"\n\nКандидат для обучения сохранён. Всего примеров: "+total:"\n\nИтог не сохранён: недостаточно данных или нет общего ответа."));offerBridge(task,a);});}).start();
   }).show();
 }
 // Explicit, user-mediated handoff. No direct connection to ChatGPT.
 void offerBridge(String task,String result){
  if(isFinishing()||isDestroyed())return;
  new android.app.AlertDialog.Builder(this).setTitle("Передать в ChatGPT")
   .setMessage("Скопировать задачу и ответы команды? Вставь их в чат ChatGPT вручную. Не передавай секреты.")
   .setNegativeButton("Закрыть",null)
   .setNeutralButton("Копировать",(d,w)->{
    android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
    if(cb!=null){cb.setPrimaryClip(android.content.ClipData.newPlainText("Ответы команды", bridgeText(task,result)));Toast.makeText(this,"Скопировано",Toast.LENGTH_SHORT).show();}
   })
   .setPositiveButton("Поделиться",(d,w)->{
    android.content.Intent share=new android.content.Intent(android.content.Intent.ACTION_SEND);
    share.setType("text/plain");share.putExtra(android.content.Intent.EXTRA_TEXT,bridgeText(task,result));
    try{startActivity(android.content.Intent.createChooser(share,"Передать в ChatGPT или другое приложение"));}
    catch(Exception e){Toast.makeText(this,"Нет приложения для отправки",Toast.LENGTH_SHORT).show();}
   }).show();
 }

 String bridgeText(String task,String result){
  return "Задача: "+task+"\n\nОтветы команды ИИ:\n"+result+"\n\nПроверь ответы, найди ошибки и предложи итог.";
 }

}
