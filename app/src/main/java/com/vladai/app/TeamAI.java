package com.vladai.app;
import android.content.SharedPreferences;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

public class TeamAI {
 public static final String[] NAMES={"OpenAI","Claude","DeepSeek","Grok","Gemini","Astra","Другой"};
 private final SharedPreferences p;
 public TeamAI(SharedPreferences p){this.p=p;}
 public String endpoint(int i){return p.getString("url"+i,new String[]{"https://api.openai.com/v1/chat/completions","https://api.anthropic.com/v1/messages","https://api.deepseek.com/chat/completions","https://api.x.ai/v1/chat/completions","https://generativelanguage.googleapis.com/v1beta/openai/chat/completions","",""}[i]);}
 public String model(int i){return p.getString("model"+i,new String[]{"gpt-4o-mini","claude-sonnet-4-5","deepseek-chat","grok-3-mini","gemini-2.5-flash","",""}[i]);}
 public String key(int i){return p.getString("key"+i,"");}
 public void save(int i,String url,String model,String key){p.edit().putString("url"+i,url.trim()).putString("model"+i,model.trim()).putString("key"+i,key.trim()).apply();}
 private String ask(int i,String prompt)throws Exception{
  String url=endpoint(i),key=key(i),model=model(i);
  if(!url.startsWith("https://")||key.isEmpty()||model.isEmpty())throw new Exception("Нет настроек");
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
  c.setConnectTimeout(20000);c.setReadTimeout(90000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
  boolean anthropic=i==1;
  if(anthropic){c.setRequestProperty("x-api-key",key);c.setRequestProperty("anthropic-version","2023-06-01");}else c.setRequestProperty("Authorization","Bearer "+key);
  JSONObject body=new JSONObject();body.put("model",model);body.put("max_tokens",1200);
  JSONArray messages=new JSONArray();messages.put(new JSONObject().put("role","user").put("content",prompt));body.put("messages",messages);
  try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
  try{int status=c.getResponseCode();if(status<200||status>=300)throw new Exception("HTTP "+status);
   StringBuilder b=new StringBuilder();try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null)b.append(line);}
   JSONObject j=new JSONObject(b.toString());
   if(anthropic){JSONArray a=j.getJSONArray("content");StringBuilder t=new StringBuilder();for(int k=0;k<a.length();k++)t.append(a.getJSONObject(k).optString("text"));return t.toString();}
   return j.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
  }finally{c.disconnect();}
 }
 public String run(String task,boolean[] selected)throws Exception{
  ExecutorService pool=Executors.newFixedThreadPool(3);
  LinkedHashMap<Integer,Future<String>> jobs=new LinkedHashMap<>();
  try{
   for(int i=0;i<NAMES.length;i++)if(selected[i]){final int n=i;jobs.put(i,pool.submit(()->ask(n,"Реши задачу независимо. Дай обоснованный ответ, отмечай неопределённость.\\n"+task)));}
   StringBuilder all=new StringBuilder(),report=new StringBuilder();int first=-1,count=0;
   for(Map.Entry<Integer,Future<String>> e:jobs.entrySet()){int i=e.getKey();try{String a=e.getValue().get();if(a.trim().isEmpty())throw new Exception("Пустой ответ");if(first<0)first=i;count++;all.append(NAMES[i]).append(": ").append(a).append("\n\n");report.append(NAMES[i]).append(":\n").append(a).append("\n\n");}catch(Exception ex){Throwable cause=ex.getCause();report.append(NAMES[i]).append(": ошибка ").append(cause==null?"запроса":cause.getMessage()).append("\n\n");}}
   if(count>=2){try{String result=ask(first,"Сведи ответы команды в один ответ на задачу. Сравни разногласия, не выдумывай факты.\\nЗадача: "+task+"\\nОтветы:\\n"+all);report.append("Итог команды:\n").append(result);}catch(Exception e){report.append("Не удалось собрать общий итог: ").append(e.getMessage());}}
   else if(count==1)report.append("Ответил только один участник; совместный итог не сформирован.");
   return report.toString();
  }finally{pool.shutdownNow();}
 }
}
