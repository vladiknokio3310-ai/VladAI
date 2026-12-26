package com.vladai.app;
import java.net.*;
import java.io.*;
import java.util.*;
import org.json.*;
import android.text.Html;
import android.text.Spanned;

public final class Research {
 private static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
 private static JSONObject get(String url)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
  c.setConnectTimeout(12000);c.setReadTimeout(18000);
  c.setRequestProperty("User-Agent","VladAI/1.0 (Android research client)");
  c.setRequestProperty("Accept","application/json");
  try{
   int code=c.getResponseCode();if(code!=200)throw new IOException("HTTP "+code);
   try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
    StringBuilder b=new StringBuilder();String line;
    while((line=r.readLine())!=null){b.append(line);if(b.length()>4000000)throw new IOException("Слишком большой ответ");}
    return new JSONObject(b.toString());
   }
  }finally{c.disconnect();}
 }
 private static String clean(String s){return Html.fromHtml(s,Html.FROM_HTML_MODE_COMPACT).toString().trim().replaceAll("\\s+"," ");}
 private static String cut(String s,int n){return s.length()>n?s.substring(0,n)+"…":s;}
 private static String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 private static Set<String> tokens(String s){Set<String> a=new HashSet<>();for(String w:norm(s).split(" "))if(w.length()>3)a.add(w);return a;}
 private static class Paper{
  String title,abstractText,url,source;int year;double score;
  Paper(String t,String a,String u,String s,int y){title=t;abstractText=a;url=u;source=s;year=y;}
 }
 private static String plainAbstract(JSONObject obj){
  if(obj==null)return "";
  TreeMap<Integer,String> words=new TreeMap<>();
  Iterator<String> it=obj.keys();while(it.hasNext()){String word=it.next();JSONArray pos=obj.optJSONArray(word);if(pos!=null)for(int i=0;i<pos.length();i++)words.put(pos.optInt(i),word);}
  StringBuilder b=new StringBuilder();for(String w:words.values())b.append(w).append(' ');return b.toString().trim();
 }
 private static void add(List<Paper> out,Set<String> seen,Paper p){
  if(p.title.isEmpty()||!p.url.startsWith("https://"))return;
  String k=norm(p.title);if(!seen.add(k))return;out.add(p);
 }
 private static void openAlex(String q,List<Paper> out,Set<String> seen)throws Exception{
  JSONObject root=get("https://api.openalex.org/works?per-page=12&search="+enc(q));
  JSONArray arr=root.getJSONArray("results");
  for(int i=0;i<arr.length();i++){
   JSONObject x=arr.getJSONObject(i);String title=clean(x.optString("display_name",""));
   String url=x.optString("doi","");if(url.isEmpty()||url.equals("null"))url=x.optString("id","");
   add(out,seen,new Paper(title,plainAbstract(x.optJSONObject("abstract_inverted_index")),url,"OpenAlex",x.optInt("publication_year",0)));
  }
 }
 private static void europePMC(String q,List<Paper> out,Set<String> seen)throws Exception{
  JSONObject root=get("https://www.ebi.ac.uk/europepmc/webservices/rest/search?format=json&resultType=core&pageSize=12&query="+enc(q));
  JSONArray arr=root.getJSONObject("resultList").optJSONArray("result");if(arr==null)return;
  for(int i=0;i<arr.length();i++){
   JSONObject x=arr.getJSONObject(i);String title=clean(x.optString("title",""));
   String doi=x.optString("doi",""),id=x.optString("id",""),src=x.optString("source","");
   String url=!doi.isEmpty()?"https://doi.org/"+doi:(!id.isEmpty()&&!src.isEmpty()?"https://europepmc.org/article/"+src+"/"+id:"");
   add(out,seen,new Paper(title,clean(x.optString("abstractText","")),url,"Europe PMC",x.optInt("pubYear",0)));
  }
 }
 private static void crossref(String q,List<Paper> out,Set<String> seen)throws Exception{
  JSONObject root=get("https://api.crossref.org/works?rows=12&query.bibliographic="+enc(q));
  JSONArray arr=root.getJSONObject("message").getJSONArray("items");
  for(int i=0;i<arr.length();i++){
   JSONObject x=arr.getJSONObject(i);JSONArray t=x.optJSONArray("title");if(t==null)continue;
   String doi=x.optString("DOI","");if(doi.isEmpty())continue;
   int year=0;JSONObject date=x.optJSONObject("published");if(date!=null){JSONArray parts=date.optJSONArray("date-parts");if(parts!=null&&parts.length()>0&&parts.optJSONArray(0)!=null)year=parts.optJSONArray(0).optInt(0);}
   add(out,seen,new Paper(clean(t.optString(0)),clean(x.optString("abstract","")),"https://doi.org/"+doi,"Crossref",year));
  }
 }
 public static String run(String query){
  List<Paper> papers=new ArrayList<>();Set<String> seen=new HashSet<>();List<String> errors=new ArrayList<>();
  try{openAlex(query,papers,seen);}catch(Exception e){errors.add("OpenAlex");}
  try{europePMC(query,papers,seen);}catch(Exception e){errors.add("Europe PMC");}
  try{crossref(query,papers,seen);}catch(Exception e){errors.add("Crossref");}
  if(papers.isEmpty())return "Публикации не найдены. Проверь интернет или измени запрос."+(errors.isEmpty()?"":" Недоступны: "+String.join(", ",errors));
  Set<String> q=tokens(query);
  for(Paper p:papers){
   Set<String> t=tokens(p.title);int hits=0;for(String w:q)if(t.contains(w))hits++;
   p.score=q.isEmpty()?0:(double)hits/q.size();
   if(!p.abstractText.isEmpty())p.score+=0.1;
   if(p.year>0){int age=java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)-p.year;if(age>=0&&age<=5)p.score+=0.03;}
  }
  Collections.sort(papers,(a,b)->Double.compare(b.score,a.score));
  StringBuilder b=new StringBuilder("Научный поиск: ").append(query).append("\nНайдено уникальных публикаций: ").append(papers.size()).append("\n");
  int shown=Math.min(8,papers.size()),abstracts=0;
  b.append("\nКраткая подборка фрагментов аннотаций (не вывод о доказанности):\n");
  int excerpts=0;
  for(int i=0;i<shown&&excerpts<4;i++){
   Paper p=papers.get(i);if(p.abstractText.isEmpty())continue;
   String[] sentences=p.abstractText.split("(?<=[.!?])\\s+");
   String bestSentence="";int bestHits=-1;
   for(String sentence:sentences){if(sentence.length()<35)continue;Set<String> st=tokens(sentence);int hits=0;for(String w:q)if(st.contains(w))hits++;if(hits>bestHits){bestHits=hits;bestSentence=sentence;}}
   if(bestSentence.isEmpty())bestSentence=p.abstractText;
   b.append("[").append(i+1).append("] ").append(cut(bestSentence,320)).append("\n");excerpts++;
  }
  if(excerpts==0)b.append("Аннотаций для сводки нет.\n");
  b.append("\nИсточники и аннотации:\n");
  for(int i=0;i<shown;i++){
   Paper p=papers.get(i);b.append("\n").append(i+1).append(". ").append(p.title).append(" (").append(p.source);
   if(p.year>0)b.append(", ").append(p.year);b.append(")\n");
   if(!p.abstractText.isEmpty()){abstracts++;b.append("Аннотация: ").append(cut(p.abstractText,550)).append("\n");}
   else b.append("Аннотация недоступна.\n");
   b.append(p.url).append("\n");
  }
  b.append("\nСводка: показаны ").append(shown).append(" наиболее близких по словам публикаций; с аннотациями: ").append(abstracts).append(". Это подборка источников, не доказательство гипотезы.");
  if(!errors.isEmpty())b.append("\nНе ответили: ").append(String.join(", ",errors));
  return b.toString();
 }
}
