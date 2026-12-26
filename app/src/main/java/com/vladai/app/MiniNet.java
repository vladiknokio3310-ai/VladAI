package com.vladai.app;
import java.util.*;

// Small, locally trained neural intent classifier. No external model or API.
public final class MiniNet {
 private static final String[][] DATA={
 {"greet","привет","здравствуй","добрый день","привет как дела"},
 {"code","напиши скрипт","сделай программу","помоги написать код","создай приложение","напиши код"},
 {"thanks","спасибо","благодарю","спасибо большое"},
 {"identity","кто ты","как тебя зовут","твое имя"},
 {"learn","как ты учишься","чему ты научился","как тебя обучить"},
 {"help","что ты умеешь","чем можешь помочь","твои возможности"}
 };
 private static final Map<String,Integer> vocab=new LinkedHashMap<>();
 private static final int H=24,K=DATA.length;
 private static double[][] a,b;
 private static double[] c,d;
 private static boolean ready;
 private static String[] tok(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim().split("\\s+");}
 private static double[] vec(String s){double[] x=new double[vocab.size()];int n=0;for(String t:tok(s)){Integer i=vocab.get(t);if(i!=null){x[i]++;n++;}}if(n>0)for(int i=0;i<x.length;i++)x[i]/=n;return x;}
 private static double[] hidden(double[] x){double[] h=c.clone();for(int j=0;j<H;j++){for(int i=0;i<x.length;i++)h[j]+=a[j][i]*x[i];h[j]=Math.tanh(h[j]);}return h;}
 private static double[] probs(double[] h){double[] p=d.clone();double max=-1e30;for(int k=0;k<K;k++){for(int j=0;j<H;j++)p[k]+=b[k][j]*h[j];max=Math.max(max,p[k]);}double sum=0;for(int k=0;k<K;k++){p[k]=Math.exp(p[k]-max);sum+=p[k];}for(int k=0;k<K;k++)p[k]/=sum;return p;}
 private static synchronized void train(){
  if(ready)return;
  for(String[] row:DATA)for(int i=1;i<row.length;i++)for(String t:tok(row[i]))if(!vocab.containsKey(t))vocab.put(t,vocab.size());
  a=new double[H][vocab.size()];b=new double[K][H];c=new double[H];d=new double[K];Random r=new Random(42);
  for(double[] row:a)for(int i=0;i<row.length;i++)row[i]=(r.nextDouble()-.5)*.2;
  for(double[] row:b)for(int i=0;i<row.length;i++)row[i]=(r.nextDouble()-.5)*.2;
  double lr=.04;
  for(int epoch=0;epoch<120;epoch++)for(int target=0;target<K;target++)for(int e=1;e<DATA[target].length;e++){
   double[] x=vec(DATA[target][e]),h=hidden(x),p=probs(h),dh=new double[H];p[target]-=1;
   for(int j=0;j<H;j++){for(int k=0;k<K;k++)dh[j]+=b[k][j]*p[k];dh[j]*=1-h[j]*h[j];}
   for(int k=0;k<K;k++){d[k]-=lr*p[k];for(int j=0;j<H;j++)b[k][j]-=lr*p[k]*h[j];}
   for(int j=0;j<H;j++){c[j]-=lr*dh[j];for(int i=0;i<x.length;i++)a[j][i]-=lr*dh[j]*x[i];}
  }ready=true;
 }
 public static String predict(String s){
  train();double[] x=vec(s);int known=0;for(double v:x)if(v>0)known++;if(known==0)return "";
  double[] p=probs(hidden(x));int best=0;for(int i=1;i<K;i++)if(p[i]>p[best])best=i;
  return p[best]>=.72?DATA[best][0]:"";
 }
}
