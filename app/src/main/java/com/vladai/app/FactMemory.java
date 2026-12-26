package com.vladai.app;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.*;

public final class FactMemory {
 private final SharedPreferences prefs;
 private final LinkedHashMap<String,String> facts=new LinkedHashMap<>();
 public FactMemory(SharedPreferences p){
  prefs=p;
  try{JSONObject o=new JSONObject(p.getString("facts","{}"));Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();facts.put(k,o.getString(k));}}catch(Exception ignored){}
 }
 private String key(String s){return s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
 private void save(){JSONObject o=new JSONObject();try{for(Map.Entry<String,String> e:facts.entrySet())o.put(e.getKey(),e.getValue());}catch(Exception ignored){}prefs.edit().putString("facts",o.toString()).apply();}
 public boolean put(String pair){int i=pair.indexOf("=>");if(i<1)return false;String k=key(pair.substring(0,i)),v=pair.substring(i+2).trim();if(k.isEmpty()||v.isEmpty())return false;facts.put(k,v);save();return true;}
 public String get(String k){return facts.get(key(k));}
 public boolean remove(String k){if(facts.remove(key(k))==null)return false;save();return true;}
 public int size(){return facts.size();}
 public String list(){if(facts.isEmpty())return "Фактов пока нет.";StringBuilder b=new StringBuilder();for(Map.Entry<String,String> e:facts.entrySet())b.append(e.getKey()).append(" => ").append(e.getValue()).append("\n");return b.toString();}
}
