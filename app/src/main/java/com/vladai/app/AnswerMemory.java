package com.vladai.app;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.*;

public final class AnswerMemory {
 private final SharedPreferences prefs;
 private final Map<String,String> answers=new HashMap<>();
 public AnswerMemory(SharedPreferences p){
  prefs=p;
  try{JSONObject o=new JSONObject(p.getString("answers","{}"));Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();answers.put(k,o.getString(k));}}catch(Exception ignored){}
 }
 private String key(String s){return s.toLowerCase(Locale.ROOT).trim().replaceAll("[\\s?!.,]+$","").replaceAll("\\s+"," ");}
 public boolean teach(String pair){
  int i=pair.indexOf("=>");if(i<1)return false;
  String q=key(pair.substring(0,i)),a=pair.substring(i+2).trim();
  if(q.isEmpty()||a.isEmpty())return false;
  answers.put(q,a);JSONObject o=new JSONObject();
  try{for(Map.Entry<String,String> e:answers.entrySet())o.put(e.getKey(),e.getValue());}catch(Exception ignored){}
  prefs.edit().putString("answers",o.toString()).apply();return true;
 }
 public String find(String q){return answers.get(key(q));}
 public String match(String q){
  String k=key(q);if(answers.containsKey(k))return answers.get(k);
  Set<String> query=tokens(k);if(query.size()<2)return null;
  double best=0;String result=null;boolean tie=false;
  for(Map.Entry<String,String> e:answers.entrySet()){
   Set<String> candidate=tokens(e.getKey());int common=0;
   for(String w:query)if(candidate.contains(w))common++;
   double score=2.0*common/(query.size()+candidate.size());
   if(common>=2&&score>=0.8){if(score>best){best=score;result=e.getValue();tie=false;}else if(score==best&&!Objects.equals(result,e.getValue()))tie=true;}
  }
  return tie?null:result;
 }
 private Set<String> tokens(String s){return new HashSet<>(Arrays.asList(s.split("\\s+")));}
 public boolean forget(String q){if(answers.remove(key(q))==null)return false;save();return true;}
 private void save(){JSONObject o=new JSONObject();try{for(Map.Entry<String,String> e:answers.entrySet())o.put(e.getKey(),e.getValue());}catch(Exception ignored){}prefs.edit().putString("answers",o.toString()).apply();}
 public int size(){return answers.size();}
}
