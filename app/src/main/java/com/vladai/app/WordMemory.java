package com.vladai.app;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.*;

public final class WordMemory {
 private final SharedPreferences prefs;
 private final Map<String,Map<String,Integer>> links=new HashMap<>();
 private final Random random=new Random();
 public WordMemory(SharedPreferences p){
  prefs=p;
  try{
   JSONObject all=new JSONObject(p.getString("links","{}"));
   Iterator<String> keys=all.keys();
   while(keys.hasNext()){
    String key=keys.next();JSONObject obj=all.getJSONObject(key);
    Map<String,Integer> m=new HashMap<>();Iterator<String> words=obj.keys();
    while(words.hasNext()){String w=words.next();m.put(w,obj.optInt(w,0));}
    links.put(key,m);
   }
  }catch(Exception ignored){}
 }
 private String[] words(String s){
  return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim().split("\\s+");
 }
 public int train(String s){
  String[] a=words(s);int count=0;String prev="^";
  for(String w:a){if(w.isEmpty())continue;
   Map<String,Integer> m=links.get(prev);if(m==null){m=new HashMap<>();links.put(prev,m);}
   m.put(w,Math.min(1000000,m.getOrDefault(w,0)+1));prev=w;count++;
  }
  if(count>0){Map<String,Integer> m=links.get(prev);if(m==null){m=new HashMap<>();links.put(prev,m);}m.put("$",Math.min(1000000,m.getOrDefault("$",0)+1));}
  JSONObject all=new JSONObject();
  try{for(Map.Entry<String,Map<String,Integer>> e:links.entrySet())all.put(e.getKey(),new JSONObject(e.getValue()));}catch(Exception ignored){}
  prefs.edit().putString("links",all.toString()).apply();return count;
 }
 public int size(){return links.size();}
 private String sample(String key){
  Map<String,Integer> m=links.get(key);if(m==null||m.isEmpty())return "$";
  long total=0;for(int n:m.values())total+=n;
  if(total<=0)return "$";long x=(long)(random.nextDouble()*total);
  for(Map.Entry<String,Integer> e:m.entrySet()){x-=e.getValue();if(x<0)return e.getKey();}return "$";
 }
 public String generate(String prompt){
  String[] a=words(prompt);String key=null;
  for(int i=a.length-1;i>=0;i--)if(links.containsKey(a[i])){key=a[i];break;}
  if(key==null)return "";
  StringBuilder out=new StringBuilder();
  for(int i=0;i<24;i++){
   String next=sample(key);if(next.equals("$"))break;
   if(out.length()>0)out.append(' ');out.append(next);key=next;
  }
  if(out.length()==0)return "";
  out.setCharAt(0,Character.toUpperCase(out.charAt(0)));return out.append('.').toString();
 }
}
