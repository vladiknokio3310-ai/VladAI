package com.vladai.app;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

// Experimental local character-level language model. Learns transition counts,
// not a transformer; outputs are not verified facts.
public final class LocalLanguageModel {
 private final SharedPreferences prefs;
 private final Map<String,Map<String,Integer>> table=new HashMap<>();
 private static final int ORDER=3, LIMIT=12000;
 private static final String[] CORPUS={
 "Привет! Чем я могу помочь?",
 "Я VladAI, экспериментальный локальный помощник.",
 "Давай разберём задачу по шагам.",
 "Что должна делать программа?",
 "Для начала нужно определить цель задачи.",
 "Можно написать программу на Java или Python.",
 "Я могу искать материалы и сохранять знания.",
 "Мне не хватает данных для точного ответа.",
 "Проверь результат и сообщи об ошибке.",
 "Уточни, пожалуйста, что именно нужно сделать."
 };
 public LocalLanguageModel(SharedPreferences p){
  prefs=p;
  for(String s:CORPUS)learn(s);
  try{JSONArray a=new JSONArray(p.getString("texts","[]"));for(int i=0;i<a.length();i++)learn(a.getString(i));}catch(Exception ignored){}
 }
 private void learn(String text){
  String s="^^"+text.replace('^',' ').replace('$',' ')+"$";
  for(int i=2;i<s.length();i++){
   for(int n=1;n<=ORDER&&n<=i;n++){
    String key=s.substring(i-n,i),next=s.substring(i,i+1);
    Map<String,Integer> m=table.get(key);
    if(m==null){if(table.size()>=LIMIT)continue;m=new HashMap<>();table.put(key,m);}
    m.put(next,m.getOrDefault(next,0)+1);
   }
  }
 }
 public synchronized void remember(String text){
  if(text==null||text.trim().isEmpty())return;
  text=text.trim();if(text.length()>1200)text=text.substring(0,1200);
  try{JSONArray a=new JSONArray(prefs.getString("texts","[]"));
   if(a.length()>=40){JSONArray b=new JSONArray();for(int i=1;i<a.length();i++)b.put(a.get(i));a=b;}
   a.put(text);prefs.edit().putString("texts",a.toString()).apply();learn(text);
  }catch(Exception ignored){}
 }
 public synchronized String generate(String prompt){
  // Only generate if a context from the prompt is present in the model.
  if(prompt==null||prompt.trim().length()<4)return "";
  String seed=prompt.trim();int end=seed.length();
  Map<String,Integer> m=null;
  for(int n=Math.min(ORDER,end);n>=2;n--){m=table.get(seed.substring(end-n));if(m!=null)break;}
  if(m==null)return "";
  StringBuilder out=new StringBuilder();String context=seed;
  for(int step=0;step<120;step++){
   Map<String,Integer> choices=null;
   for(int n=Math.min(ORDER,context.length());n>=1;n--){
    choices=table.get(context.substring(context.length()-n));if(choices!=null)break;
   }
   if(choices==null)break;
   String best=null;int score=0;
   for(Map.Entry<String,Integer> e:choices.entrySet())if(e.getValue()>score){score=e.getValue();best=e.getKey();}
   if(best==null||best.equals("$"))break;
   out.append(best);context+=best;
  }
  return out.toString().trim();
 }
}
