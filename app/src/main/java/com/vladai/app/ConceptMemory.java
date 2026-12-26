package com.vladai.app;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

public final class ConceptMemory {
 private final SharedPreferences prefs;
 private final LinkedHashMap<String,String> links=new LinkedHashMap<>();
 public ConceptMemory(SharedPreferences p){prefs=p;try{JSONObject o=new JSONObject(p.getString("links","{}"));Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();links.put(k,o.optString(k));}}catch(Exception ignored){}}
 private String norm(String s){return s.toLowerCase(Locale.ROOT).trim();}
 private void save(){JSONObject o=new JSONObject();try{for(Map.Entry<String,String> e:links.entrySet())o.put(e.getKey(),e.getValue());}catch(Exception ignored){}prefs.edit().putString("links",o.toString()).apply();}
 public boolean teach(String pair){int i=pair.indexOf("=>");if(i<1)return false;String a=norm(pair.substring(0,i)),b=pair.substring(i+2).trim();if(a.isEmpty()||b.isEmpty())return false;links.put(a,b);save();return true;}
 public String find(String q){return links.get(norm(q));}
 public boolean remove(String q){if(links.remove(norm(q))==null)return false;save();return true;}
 public String list(){if(links.isEmpty())return "Связей пока нет.";StringBuilder b=new StringBuilder();for(Map.Entry<String,String> e:links.entrySet())b.append(e.getKey()).append(" → ").append(e.getValue()).append("\n");return b.toString();}
}
