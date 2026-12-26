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
 public String find(String q){
  String key=norm(q);if(lessons.containsKey(key))return lessons.get(key);
  Set<String> a=tokens(q);if(a.size()<2)return null;double best=0,second=0;String answer=null;
  for(Map.Entry<String,String> e:lessons.entrySet()){Set<String> b=tokens(e.getKey());int n=0;for(String t:a)if(b.contains(t))n++;if(n<2)continue;double score=2.0*n/(a.size()+b.size());if(score>best){second=best;best=score;answer=e.getValue();}else if(score>second)second=score;}
  return best>=0.72&&best-second>=0.15?answer:null;
 }
}
