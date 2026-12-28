package com.vladai.app;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

public final class LearningMemory {
 private final SharedPreferences prefs;
 private final LinkedHashMap<String,String> lessons=new LinkedHashMap<>();
 public LearningMemory(SharedPreferences p){
  prefs=p;
  try{JSONObject o=new JSONObject(p.getString("lessons","{}"));Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();lessons.put(k,o.optString(k));}}catch(Exception ignored){}
 }
 private String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 private Set<String> tokens(String s){Set<String> out=new HashSet<>();for(String t:norm(s).split(" "))if(t.length()>2&&!Arrays.asList("это","что","как","для","или","the","and","why").contains(t))out.add(t);return out;}
 private void save(){JSONObject o=new JSONObject();try{for(Map.Entry<String,String> e:lessons.entrySet())o.put(e.getKey(),e.getValue());}catch(Exception ignored){}prefs.edit().putString("lessons",o.toString()).apply();}
 public boolean learn(String pair){int i=pair.indexOf("=>");if(i<1)return false;String k=norm(pair.substring(0,i)),v=pair.substring(i+2).trim();if(k.isEmpty()||v.isEmpty())return false;lessons.put(k,v);save();return true;}
 public boolean remove(String q){if(lessons.remove(norm(q))==null)return false;save();return true;}
 public String list(){if(lessons.isEmpty())return "Уроков пока нет.";StringBuilder b=new StringBuilder();for(Map.Entry<String,String> e:lessons.entrySet())b.append(e.getKey()).append(" => ").append(e.getValue()).append("\n");return b.toString();}
 // Retrieval uses word and character features so inflections and minor typos
 // can match without treating every vaguely similar question as identical.
 private Map<String,Double> features(String s){
  Map<String,Double> f=new HashMap<>();
  for(String word:norm(s).split(" ")){
   if(word.length()<3||Arrays.asList("это","что","как","для","или","the","and","why").contains(word))continue;
   f.put("w:"+word,1.0);
   String w="^"+word+"$";
   for(int i=0;i+3<=w.length();i++)f.put("c:"+w.substring(i,i+3),0.35);
  }
  return f;
 }
 private double similarity(Map<String,Double> a,Map<String,Double> b,Map<String,Double> idf){
  double dot=0,aa=0,bb=0;
  for(Map.Entry<String,Double> e:a.entrySet()){
   double v=e.getValue()*idf.getOrDefault(e.getKey(),1.0);aa+=v*v;
   double u=b.getOrDefault(e.getKey(),0.0)*idf.getOrDefault(e.getKey(),1.0);dot+=v*u;
  }
  for(Map.Entry<String,Double> e:b.entrySet()){
   double v=e.getValue()*idf.getOrDefault(e.getKey(),1.0);bb+=v*v;
  }
  return aa==0||bb==0?0:dot/Math.sqrt(aa*bb);
 }
 public String find(String q){
  String key=norm(q);if(lessons.containsKey(key))return lessons.get(key);
  Map<String,Double> query=features(q);if(query.isEmpty())return null;
  Map<String,Map<String,Double>> docs=new LinkedHashMap<>();
  Map<String,Integer> df=new HashMap<>();
  for(String k:lessons.keySet()){
   Map<String,Double> f=features(k);docs.put(k,f);
   for(String t:f.keySet())df.put(t,df.getOrDefault(t,0)+1);
  }
  Map<String,Double> idf=new HashMap<>();
  for(Map.Entry<String,Integer> e:df.entrySet())
   idf.put(e.getKey(),1.0+Math.log((1.0+docs.size())/(1.0+e.getValue())));
  double best=0,second=0;String answer=null;
  for(Map.Entry<String,Map<String,Double>> e:docs.entrySet()){
   double score=similarity(query,e.getValue(),idf);
   if(score>best){second=best;best=score;answer=lessons.get(e.getKey());}
   else if(score>second)second=score;
  }
  return best>=0.78&&best-second>=0.12?answer:null;
 }
}
