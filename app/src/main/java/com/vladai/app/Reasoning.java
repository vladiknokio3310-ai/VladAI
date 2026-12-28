package com.vladai.app;
import java.util.*;

// VladAI Mini: a small local, supervised multinomial Naive Bayes intent model.
// This is not a generative LLM. Training examples are bundled with the app.
public final class Reasoning {
 private final LearningMemory lessons;
 private final KnowledgeBase knowledge;
 private final FactMemory facts;
 private final AnswerMemory answers;
 private static final String[][] EXAMPLES={
  {"greeting","привет","здравствуй","добрый день","привет как дела","здарова"},
  {"capabilities","что ты умеешь","твои возможности","чем можешь помочь","расскажи о себе"},
  {"code","напиши скрипт","сделаешь скрипт","помоги написать код","создай программу","напиши код","сделай приложение"},
  {"thanks","спасибо","благодарю","спасибо большое","круто спасибо"},
  {"identity","кто ты","как тебя зовут","ты кто","твое имя"},
  {"learn","как ты учишься","чему ты научился","что ты изучаешь","как тебя обучить"}
 };
 private static final Map<String,Map<String,Integer>> counts=new HashMap<>();
 private static final Map<String,Integer> totals=new HashMap<>();
 private static final Set<String> vocab=new HashSet<>();
 private static String[] tokens(String s){
  return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim().split("\\s+");
 }
 static {
  for(String[] row:EXAMPLES){
   Map<String,Integer> m=new HashMap<>();int n=0;
   for(int i=1;i<row.length;i++)for(String t:tokens(row[i])){
    m.put(t,m.getOrDefault(t,0)+1);vocab.add(t);n++;
   }
   counts.put(row[0],m);totals.put(row[0],n);
  }
 }
 private static String intent(String s){
  String[] ts=tokens(s);int known=0;for(String t:ts)if(vocab.contains(t))known++;
  if(known==0)return "";
  String best="";double top=-1e30,second=-1e30;
  for(String[] row:EXAMPLES){
   String label=row[0];Map<String,Integer> m=counts.get(label);
   double score=0;for(String t:ts)if(vocab.contains(t))
    score+=Math.log((m.getOrDefault(t,0)+1.0)/(totals.get(label)+vocab.size()));
   if(score>top){second=top;top=score;best=label;}else if(score>second)second=score;
  }
  return top-second>=0.7?best:"";
 }
 public Reasoning(LearningMemory l,KnowledgeBase k,FactMemory f,AnswerMemory a){lessons=l;knowledge=k;facts=f;answers=a;}
 public String respond(String question){
  String social=question.toLowerCase(Locale.ROOT).replace('ё','е').trim().replaceAll("[!?,.]+$","");
  if(social.matches("(привет|приветик|здравствуй|здравствуйте|здарова|хай)"))return "Привет! Рад тебя видеть. Чем займёмся?";
  if(social.matches("(доброе утро|добрый день|добрый вечер)"))return "И тебе добрый день! Чем могу помочь?";
  if(social.matches("(спасибо|благодарю|спасибо большое)"))return "Пожалуйста! Обращайся.";
  if(social.matches("(пока|до свидания)"))return "Пока! Увидимся.";
  if(social.matches("(кто ты|как тебя зовут|ты кто)"))return "Я VladAI — твой экспериментальный локальный ИИ-помощник.";
  if(social.equals("как дела")||social.equals("как ты"))return "Всё хорошо! Чем могу помочь?";
  if(social.matches("(что ты умеешь|чем можешь помочь|твои возможности)"))return "Я VladAI. Могу отвечать на простые вопросы, искать научные материалы и использовать подключённые ИИ через API.";
  if(social.matches("(сколько будет |посчитай |реши )?[0-9]+\\s*[+*×/÷-]\\s*[0-9]+[=? ]*")){
   try{
    String expr=social.replaceFirst("^(сколько будет |посчитай |реши )","").replaceAll("[=? ]+$","").replaceAll("\\s+","");
    java.util.regex.Matcher m=java.util.regex.Pattern.compile("([0-9]+)([+*×/÷-])([0-9]+)").matcher(expr);
    if(m.matches()){
     java.math.BigDecimal a=new java.math.BigDecimal(m.group(1)),b=new java.math.BigDecimal(m.group(3)),v;
     switch(m.group(2)){
      case "+":v=a.add(b);break;
      case "-":v=a.subtract(b);break;
      case "*":case "×":v=a.multiply(b);break;
      default:if(b.signum()==0)return "На ноль делить нельзя.";v=a.divide(b,java.math.MathContext.DECIMAL64);
     }
     return expr+" = "+v.stripTrailingZeros().toPlainString();
    }
   }catch(ArithmeticException ignored){}
  }
  String result=knowledge.search(question);
  if(result==null)result=facts.get(question);
  if(result==null)result=answers.match(question);
  if(result==null)result=lessons.find(question);
  if(result!=null&&!result.trim().isEmpty())return result;
  String q=question.toLowerCase(Locale.ROOT).trim();
  if(q.contains("как дела"))return "Всё хорошо, я готов помочь. А ты чем занимаешься?";
  if(q.contains("напиши")||q.contains("сделай")||q.contains("создай")){
   if(q.contains("скрипт")||q.contains("код")||q.contains("программ"))return "Давай напишем. Что программа должна делать?";
  }
  String neural=MiniNet.predict(question);
  if(!neural.isEmpty()){
   switch(neural){
    case "greet":return "Привет! Чем помочь?";
    case "code":return "Давай напишем. Что программа должна делать?";
    case "thanks":return "Пожалуйста!";
    case "identity":return "Я VladAI, локальный экспериментальный помощник.";
    case "learn":return "Я собираю материалы из научных источников. Моя локальная сеть пока обучается на небольшом наборе примеров.";
    case "help":return "Могу искать материалы, сохранять знания и помогать с простыми запросами.";
   }
  }
  switch(intent(question)){
   case "greeting":return "Привет! Чем помочь?";
   case "thanks":return "Пожалуйста!";
   case "identity":return "Я VladAI — локальный экспериментальный помощник.";
   case "capabilities":return "Я могу искать научные материалы, сохранять знания и распознавать простые запросы. Для сложного диалога моя локальная модель пока слишком мала.";
   case "code":return "Да, давай попробуем. Что должен делать скрипт и на каком языке?";
   case "learn":return "Я автоматически собираю научные материалы при открытии приложения. Это ещё не полноценное обучение языковой модели.";
  }
  return "Пока не знаю достоверного ответа. Могу поискать материалы по этому вопросу.";
 }
}
