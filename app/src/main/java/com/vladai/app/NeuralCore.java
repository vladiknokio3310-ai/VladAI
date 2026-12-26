package com.vladai.app;
import android.content.SharedPreferences;
import org.json.JSONArray;
import java.util.Random;
import java.util.Locale;

// Small character-level neural language model: one-hot input, softmax output.
public final class NeuralCore {
 private static final String ALPH=" абвгдеёжзийклмнопрстуфхцчшщъыьэюяabcdefghijklmnopqrstuvwxyz0123456789.,!?-\n";
 private final int n=ALPH.length();
 private final float[][] w=new float[n][n];
 private final SharedPreferences prefs;
 private int steps;
 public NeuralCore(SharedPreferences p){
  prefs=p; steps=p.getInt("steps",0);
  try { JSONArray a=new JSONArray(p.getString("weights","[]"));
   if(a.length()==n*n) for(int i=0;i<n;i++) for(int j=0;j<n;j++) w[i][j]=(float)a.getDouble(i*n+j);
  } catch(Exception ignored){}
 }
 private int idx(char c){return ALPH.indexOf(c);}
 private float[] probs(int i){
  float max=-Float.MAX_VALUE; for(float v:w[i])max=Math.max(max,v);
  float[] p=new float[n]; float sum=0;
  for(int j=0;j<n;j++){p[j]=(float)Math.exp(w[i][j]-max);sum+=p[j];}
  for(int j=0;j<n;j++)p[j]/=sum; return p;
 }
 public int train(String text){
  String s=text.toLowerCase(Locale.ROOT); int count=0;
  for(int epoch=0;epoch<12;epoch++) for(int k=1;k<s.length();k++){
   int a=idx(s.charAt(k-1)), b=idx(s.charAt(k)); if(a<0||b<0)continue;
   float[] p=probs(a); for(int j=0;j<n;j++)w[a][j]+=0.12f*((j==b?1f:0f)-p[j]);
   steps++;count++;
  }
  save();return count;
 }
 private void save(){JSONArray a=new JSONArray();for(float[] row:w)for(float v:row)a.put((double)v);
  prefs.edit().putString("weights",a.toString()).putInt("steps",steps).apply();}
 public boolean trained(){return steps>0;}
 public String generate(String prompt){
  if(!trained())return "Сначала обучи ядро: /учить текст.";
  String s=prompt.toLowerCase(Locale.ROOT); int a=0;
  for(int i=s.length()-1;i>=0;i--){int t=idx(s.charAt(i));if(t>=0){a=t;break;}}
  Random r=new Random();StringBuilder out=new StringBuilder();
  for(int k=0;k<100;k++){float[] p=probs(a);float x=r.nextFloat();int b=n-1;
   for(int j=0;j<n;j++){x-=p[j];if(x<=0){b=j;break;}}
   char c=ALPH.charAt(b);out.append(c);a=b;
  }return out.toString().trim();
 }
}
