package com.vladai.app;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

public final class KnowledgeBase {
 private final SharedPreferences prefs;
 private final LinkedHashMap<String,String> docs=new LinkedHashMap<>();
 private static final Set<String> STOP=new HashSet<>(Arrays.asList("и","в","на","а","но","это","что","как","к","с","по","о","у","я","ты","ли","для","из","не","the","a","is","what"));
 public KnowledgeBase(SharedPreferences p){
  prefs=p;
  try{JSONObject o=new JSONObject(p.getString("docs","{}"));Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();docs.put(k,o.getString(k));}}catch(Exception ignored){}
 }
 private String norm(String s){return s.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");}
 private Set<String> tokens(String s){
  Set<String> t=new HashSet<>();
  for(String w:norm(s).split("[^\\p{L}\\p{N}]+"))if(w.length()>1&&!STOP.contains(w))t.add(stem(w));
  return t;
 }
 // Conservative Russian suffix normalization for matching inflected queries.
 private String stem(String w){
  if(w.length()<6||!w.matches("[а-яё]+"))return w;
  String[] endings={"иями","ями","ами","ого","ему","ому","ыми","ими","иях","иях","ение","ения","ений","ов","ев","ам","ям","ах","ях","ом","ем","ой","ей","ую","юю","ая","яя","ое","ее","ые","ие","ый","ий","ым","им","ых","их","а","я","ы","и","у","ю","е"};
  for(String e:endings)if(w.endsWith(e)&&w.length()-e.length()>=4)return w.substring(0,w.length()-e.length());
  return w;
 }
 private void save(){JSONObject o=new JSONObject();try{for(Map.Entry<String,String> e:docs.entrySet())o.put(e.getKey(),e.getValue());}catch(Exception ignored){}prefs.edit().putString("docs",o.toString()).apply();}
 public boolean put(String pair){int i=pair.indexOf("=>");if(i<1)return false;String k=norm(pair.substring(0,i)),v=pair.substring(i+2).trim();if(k.isEmpty()||v.isEmpty())return false;docs.put(k,v);save();return true;}
 public boolean remove(String k){if(docs.remove(norm(k))==null)return false;save();return true;}
 public boolean contains(String key){return docs.containsKey(norm(key));}
 public int size(){return docs.size();}
 public String list(){if(docs.isEmpty())return "База знаний пуста.";StringBuilder b=new StringBuilder();for(Map.Entry<String,String> e:docs.entrySet())b.append(e.getKey()).append(" => ").append(e.getValue()).append("\n");return b.toString();}
 public String search(String q){
  String key=norm(q);if(docs.containsKey(key))return docs.get(key);
  Set<String> query=tokens(q);if(query.size()<2)return null;
  double best=0,second=0;String result=null;
  for(Map.Entry<String,String> e:docs.entrySet()){
   Set<String> ts=tokens(e.getKey());int overlap=0;for(String w:query)if(ts.contains(w))overlap++;
   if(overlap<2)continue;
   double score=2.0*overlap/(query.size()+ts.size());
   if(score>best){second=best;best=score;result=e.getValue();}else if(score>second)second=score;
  }
  return best>=0.65&&best-second>=0.12?result:null;
 }
}
