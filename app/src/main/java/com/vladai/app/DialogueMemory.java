package com.vladai.app;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

public final class DialogueMemory {
 private final SharedPreferences prefs;
 private final ArrayList<String> turns=new ArrayList<>();
 public DialogueMemory(SharedPreferences p){
  prefs=p;
  try{JSONArray a=new JSONArray(p.getString("turns","[]"));for(int i=0;i<a.length();i++)turns.add(a.getString(i));}catch(Exception ignored){}
 }
 public void add(String user,String answer){
  turns.add(user);turns.add(answer);
  while(turns.size()>12)turns.remove(0);
  JSONArray a=new JSONArray();for(String t:turns)a.put(t);
  prefs.edit().putString("turns",a.toString()).apply();
 }
 public String previousQuestion(){for(int i=turns.size()-2;i>=0;i-=2)if(!isFollowUp(turns.get(i)))return turns.get(i);return "";}
 public String recentContext(){
  if(turns.isEmpty())return "История диалога пуста.";
  StringBuilder b=new StringBuilder();
  for(int i=0;i+1<turns.size();i+=2)b.append("Ты: ").append(turns.get(i)).append("\nVladAI: ").append(turns.get(i+1)).append("\n");
  return b.toString();
 }
 public String expandPrevious(){
  String answer=previousAnswer();
  if(answer.isEmpty())return "Сначала задай вопрос.";
  if(answer.startsWith("Пока не знаю")||answer.startsWith("У меня пока недостаточно"))return "У меня пока нет дополнительных знаний. Уточни вопрос или запусти научный поиск.";
  return "Вот что у меня уже есть по этой теме:\n"+answer+"\nДля новых подробностей запусти научный поиск или добавь урок.";
 }
 public String previousAnswer(){return turns.size()>=2?turns.get(turns.size()-1):"";}
 public boolean isFollowUp(String s){
  String t=s.toLowerCase(Locale.ROOT).trim().replaceAll("[?!.,]+$","");
  return t.equals("поясни")||t.equals("объясни подробнее")||t.equals("а почему")||t.equals("почему")||t.equals("продолжи")||t.equals("можно подробнее")||t.equals("расскажи ещё")||t.equals("расскажи еще")||t.equals("подробнее")||t.equals("расскажи подробнее")||t.equals("продолжай")||t.equals("а подробнее");
 }
 public void clear(){turns.clear();prefs.edit().remove("turns").apply();}
}
