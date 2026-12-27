package com.vladai.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.util.Locale;

/** Local evolution ledger. Structural scores are not proof of factual correctness. */
public final class EvolutionEngine {
 private static final String PREFS="evolution";
 private EvolutionEngine(){}

 public static int scoreCandidate(String answer) {
  if(answer==null)return 0;
  String s=answer.trim();
  if(s.length()<100)return 0;
  int score=35;
  if(s.length()>=250)score+=10;
  if(s.length()>=600)score+=10;
  if(s.length()>=1200)score+=5;
  String lower=s.toLowerCase(Locale.ROOT);
  if(s.contains("\n"))score+=8;
  if(s.split("\n\\s*\n").length>=2)score+=7;
  if(lower.contains("например")||lower.contains("пример"))score+=8;
  if(lower.contains("однако")||lower.contains("ограничен")||lower.contains("важно"))score+=5;
  if(lower.contains("шаг 1")||lower.contains("1."))score+=5;
  if(lower.contains("не удалось")||lower.contains("недостаточно данных")||
     lower.contains("как языковая модель")||lower.contains("я не могу выполнить"))score-=25;
  if(lower.contains("[встав")||lower.contains("[укаж")||lower.contains("todo"))score-=15;
  String[] lines=s.split("\n");
  int nonEmpty=0, repeated=0; String previous="";
  for(String line:lines){
   String t=line.trim();
   if(t.isEmpty())continue;
   nonEmpty++;
   if(t.equalsIgnoreCase(previous))repeated++;
   previous=t;
  }
  if(nonEmpty>0)score-=Math.min(20,repeated*8);
  return Math.max(0,Math.min(100,score));
 }

 public static void recordCycle(Context context,String topic,int score,int candidates) {
  SharedPreferences p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
  p.edit().putLong("last_success",System.currentTimeMillis())
   .putString("last_topic",topic).putInt("last_score",score)
   .putInt("cycles",p.getInt("cycles",0)+1)
   .putInt("last_candidates",candidates).apply();
 }

 public static String report(Context context,DistillationMemory memory) {
  SharedPreferences p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
  File f=memory.file();
  long bytes=f.exists()?f.length():0L;
  long last=p.getLong("last_success",0L);
  String when=last==0?"ещё не запускался":new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.getDefault()).format(new java.util.Date(last));
  return "VLADAI EVOLUTION\n"+
   "Циклов успешно завершено: "+p.getInt("cycles",0)+"\n"+
   "Кандидатов в датасете: "+memory.count()+"\n"+
   "Размер датасета: "+String.format(Locale.ROOT,"%.2f",bytes/1048576.0)+" МБ\n"+
   "Последняя тема: "+p.getString("last_topic","нет данных")+"\n"+
   "Последний структурный балл: "+p.getInt("last_score",0)+"/100\n"+
   "Последний успешный цикл: "+when+"\n\n"+
   "Важно: балл оценивает полноту и структуру, а не истинность. Примеры пока не проверены человеком и не меняют веса нейросети. Для настоящего обучения нужны GPU-цикл и независимый тест качества.";
 }
}
