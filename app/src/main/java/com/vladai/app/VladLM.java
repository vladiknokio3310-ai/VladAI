package com.vladai.app;
import android.content.Context;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class VladLM {
 private final Map<String,float[]> w=new HashMap<>();
 private String[] chars;
 private int width,heads,layers,length,vocab;
 private int integer(DataInputStream in)throws IOException{return Integer.reverseBytes(in.readInt());}
 private String string(DataInputStream in)throws IOException{
  int n=integer(in);if(n<0||n>65536)throw new IOException("string");
  byte[] b=new byte[n];in.readFully(b);return new String(b,StandardCharsets.UTF_8);
 }
 public VladLM(Context context)throws IOException{
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(context.getAssets().open("vladlm.bin")))){
   byte[] magic=new byte[4];in.readFully(magic);
   if(!new String(magic,StandardCharsets.US_ASCII).equals("VLM1"))throw new IOException("format");
   vocab=integer(in);width=integer(in);heads=integer(in);layers=integer(in);length=integer(in);
   if(vocab<2||vocab>65536||width<1||width>1024||heads<1||width%heads!=0||layers<1||layers>24||length<1||length>2048)throw new IOException("config");
   chars=new String[vocab];for(int i=0;i<vocab;i++)chars[i]=string(in);
   int count=integer(in);if(count<1||count>1000)throw new IOException("weights");
   for(int i=0;i<count;i++){
    String key=string(in);int rank=integer(in);if(rank<1||rank>2)throw new IOException("rank");
    long size=1;for(int j=0;j<rank;j++){int d=integer(in);if(d<1)throw new IOException("shape");size*=d;}
    if(size>20000000)throw new IOException("size");
    float[] a=new float[(int)size];for(int j=0;j<a.length;j++)a[j]=Float.intBitsToFloat(integer(in));w.put(key,a);
   }
  }
 }
 private float[] weight(String key){float[] a=w.get(key);if(a==null)throw new IllegalStateException(key);return a;}
 private float[] linear(float[] x,String key,int out){
  float[] m=weight(key+".weight"),b=w.get(key+".bias"),y=new float[out];
  for(int i=0;i<out;i++){float s=b==null?0:b[i];int off=i*x.length;for(int j=0;j<x.length;j++)s+=m[off+j]*x[j];y[i]=s;}return y;
 }
 private float[] norm(float[] x,String key){
  float mean=0,var=0;for(float v:x)mean+=v;mean/=x.length;
  for(float v:x)var+=(v-mean)*(v-mean);float inv=(float)(1/Math.sqrt(var/x.length+1e-5));
  float[] g=weight(key+".weight"),b=weight(key+".bias"),y=new float[x.length];
  for(int i=0;i<x.length;i++)y[i]=(x[i]-mean)*inv*g[i]+b[i];return y;
 }
 private void add(float[] x,float[] y){for(int i=0;i<x.length;i++)x[i]+=y[i];}
 private float[] logits(List<Integer> ids){
  int t=Math.min(ids.size(),length),start=ids.size()-t,dim=width/heads;
  float[][] x=new float[t][width];float[] emb=weight("tokens.weight"),pos=weight("positions.weight");
  for(int i=0;i<t;i++)for(int j=0;j<width;j++)x[i][j]=emb[ids.get(start+i)*width+j]+pos[i*width+j];
  for(int l=0;l<layers;l++){
   String p="blocks."+l+".";float[][] qkv=new float[t][];
   for(int i=0;i<t;i++)qkv[i]=linear(norm(x[i],p+"norm1"),p+"qkv",3*width);
   for(int i=0;i<t;i++){
    float[] z=new float[width];
    for(int h=0;h<heads;h++){
     float[] scores=new float[i+1];float max=-Float.MAX_VALUE;
     for(int k=0;k<=i;k++){float s=0;for(int j=0;j<dim;j++)s+=qkv[i][h*dim+j]*qkv[k][width+h*dim+j];scores[k]=s/(float)Math.sqrt(dim);max=Math.max(max,scores[k]);}
     float sum=0;for(int k=0;k<=i;k++){scores[k]=(float)Math.exp(scores[k]-max);sum+=scores[k];}
     for(int k=0;k<=i;k++)for(int j=0;j<dim;j++)z[h*dim+j]+=scores[k]/sum*qkv[k][2*width+h*dim+j];
    }
    add(x[i],linear(z,p+"proj",width));
    float[] m=linear(norm(x[i],p+"norm2"),p+"mlp.0",4*width);
    for(int j=0;j<m.length;j++){double v=m[j];m[j]=(float)(0.5*v*(1+Math.tanh(0.7978845608*(v+0.044715*v*v*v))));}
    add(x[i],linear(m,p+"mlp.2",width));
   }
  }
  return linear(norm(x[t-1],"norm"),"output",vocab);
 }
 public String generate(String prompt,int count){return generate(prompt,count,0.75f,40);}
 public String generate(String prompt,int count,float temperature,int topK){
  Map<String,Integer> lookup=new HashMap<>();for(int i=0;i<vocab;i++)lookup.put(chars[i],i);
  ArrayList<Integer> ids=new ArrayList<>();prompt.codePoints().forEach(cp->{String s=new String(Character.toChars(cp));ids.add(lookup.containsKey(s)?lookup.get(s):0);});
  if(ids.isEmpty())ids.add(0);StringBuilder out=new StringBuilder();Random rng=new Random();
  for(int step=0;step<Math.min(count,160);step++){
   float[] a=logits(ids);float max=-Float.MAX_VALUE;for(float v:a)max=Math.max(max,v);
   int k=Math.max(1,Math.min(topK,vocab));float[] sorted=a.clone();Arrays.sort(sorted);float cutoff=sorted[vocab-k];
   double sum=0;double[] prob=new double[vocab];
   for(int i=0;i<vocab;i++){if(a[i]<cutoff){prob[i]=0;continue;}prob[i]=Math.exp((a[i]-max)/Math.max(0.1f,temperature));sum+=prob[i];}
   if(sum<=0)break;double r=rng.nextDouble()*sum;int next=vocab-1;
   for(int i=0;i<vocab;i++){r-=prob[i];if(r<=0){next=i;break;}}
   ids.add(next);out.append(chars[next]);if(chars[next].equals("\n")&&step>12)break;
  }return out.toString().trim();
 }
}
