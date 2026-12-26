package com.vladai.app;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

public final class NeuralCore {
 private static final String ALPH=" абвгдеёжзийклмнопрстуфхцчшщъыьэюяabcdefghijklmnopqrstuvwxyz0123456789.,!?-\n";
 private final int n=ALPH.length();
 private final float[][] w=new float[n][n];
 private final Map<Integer,int[]> context=new HashMap<>();
 private final SharedPreferences prefs;
 private int steps;
 public NeuralCore(SharedPreferences p){
  prefs=p;steps=p.getInt("steps",0);
  try{
   JSONArray a=new JSONArray(p.getString("weights","[]"));
   if(a.length()==n*n)for(int i=0;i<n;i++)for(int j=0;j<n;j++)w[i][j]=(float)a.getDouble(i*n+j);
   JSONObject obj=new JSONObject(p.getString("context","{}"));
   Iterator<String> keys=obj.keys();
   while(keys.hasNext()){String k=keys.next();JSONArray arr=obj.getJSONArray(k);int[] counts=new int[n];for(int j=0;j<n;j++)counts[j]=arr.optInt(j);context.put(Integer.parseInt(k),counts);}
  }catch(Exception ignored){}
 }
 private int idx(char c){return ALPH.indexOf(c);}
 private float[] probs(int i){
  float max=-Float.MAX_VALUE;for(float v:w[i])max=Math.max(max,v);
  float[] p=new float[n];float sum=0;
  for(int j=0;j<n;j++){p[j]=(float)Math.exp(w[i][j]-max);sum+=p[j];}
  for(int j=0;j<n;j++)p[j]/=sum;return p;
 }
 public int train(String text){
  String s=text.toLowerCase(Locale.ROOT);int count=0;
  for(int k=1;k<s.length();k++){
   int a=idx(s.charAt(k-1)),b=idx(s.charAt(k));if(a<0||b<0)continue;
   if(k>=2){int z=idx(s.charAt(k-2));if(z>=0){int key=z*n+a;int[] c=context.get(key);if(c==null){c=new int[n];context.put(key,c);}if(c[b]<1000000)c[b]++;}}
   for(int epoch=0;epoch<12;epoch++){float[] p=probs(a);for(int j=0;j<n;j++)w[a][j]+=0.12f*((j==b?1f:0f)-p[j]);if(steps<Integer.MAX_VALUE)steps++;count++;}
  }
  save();return count;
 }
 private void save(){
  JSONArray a=new JSONArray();try{for(float[] row:w)for(float v:row)a.put((double)v);}catch(org.json.JSONException e){return;}
  JSONObject obj=new JSONObject();
  try{for(Map.Entry<Integer,int[]> e:context.entrySet()){JSONArray arr=new JSONArray();for(int v:e.getValue())arr.put(v);obj.put(e.getKey().toString(),arr);}}catch(Exception ignored){}
  prefs.edit().putString("weights",a.toString()).putString("context",obj.toString()).putInt("steps",steps).apply();
 }
 public boolean trained(){return steps>0;}
 public int trainingSteps(){return steps;}
 public String generate(String prompt){
  if(!trained())return "Сначала обучи ядро: /учить текст.";
  String s=prompt.toLowerCase(Locale.ROOT);int a=0,z=-1;boolean found=false;
  for(int i=s.length()-1;i>=0;i--){int t=idx(s.charAt(i));if(t>=0){if(!found){a=t;found=true;}else{z=t;break;}}}
  Random r=new Random();StringBuilder out=new StringBuilder();
  for(int k=0;k<120;k++){
   float[] p=probs(a);int[] c=z>=0?context.get(z*n+a):null;
   if(c!=null){int total=0;for(int v:c)total+=v;if(total>0){for(int j=0;j<n;j++)p[j]=0.25f*p[j]+0.75f*c[j]/total;}}
   float x=r.nextFloat();int b=n-1;for(int j=0;j<n;j++){x-=p[j];if(x<=0){b=j;break;}}
   char ch=ALPH.charAt(b);out.append(ch);z=a;a=b;if(ch=='\n'&&k>20)break;
  }return out.toString().trim();
 }
}
