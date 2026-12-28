package com.vladai.app;

import android.content.Context;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Experimental CPU runtime for the native VladAI v2 BPE Transformer. */
public final class VladLM2 {
    private final Map<String,float[]> w=new HashMap<>();
    private final Map<String,byte[]> qw=new HashMap<>();
    private final Map<String,float[]> residuals=new HashMap<>();
    private final Set<String> sparse=new HashSet<>();
    private final Set<String> packed4=new HashSet<>(),binary=new HashSet<>();
    private final Map<String,Float> scales=new HashMap<>();
    private final byte[][] tokens;
    private final int[][] merges;
    private final HashMap<Long,Integer> mergeRanks=new HashMap<>();
    private final int width,heads,layers,length,vocab;

    private static int readInt(DataInputStream in)throws IOException{return Integer.reverseBytes(in.readInt());}
    private static String readString(DataInputStream in)throws IOException{
        int n=readInt(in);if(n<0||n>100000)throw new IOException("invalid tensor name");
        byte[] b=new byte[n];in.readFully(b);return new String(b,StandardCharsets.UTF_8);
    }
    public VladLM2(Context context)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(context.getAssets().open("vladlm2.bin")))){
            byte[] magic=new byte[4];in.readFully(magic);
            boolean six="VLM6".equals(new String(magic,StandardCharsets.US_ASCII));
            boolean one="VLM5".equals(new String(magic,StandardCharsets.US_ASCII));
            boolean four=one||"VLM4".equals(new String(magic,StandardCharsets.US_ASCII));
            boolean quant=six||four||"VLM3".equals(new String(magic,StandardCharsets.US_ASCII));
            if(!quant&&!"VLM2".equals(new String(magic,StandardCharsets.US_ASCII)))throw new IOException("VLM2 magic mismatch");
            vocab=readInt(in);width=readInt(in);heads=readInt(in);layers=readInt(in);length=readInt(in);
            if(vocab<256||vocab>8192||width<1||width>512||heads<1||width%heads!=0||layers<1||layers>12||length<1||length>1024)throw new IOException("unsupported model config");
            int m=readInt(in);if(m!=vocab-256)throw new IOException("BPE merge count mismatch");
            merges=new int[m][2];tokens=new byte[vocab][];
            for(int i=0;i<256;i++)tokens[i]=new byte[]{(byte)i};
            for(int i=0;i<m;i++){
                int a=readInt(in),b=readInt(in),id=256+i;
                if(a<0||b<0||a>=id||b>=id)throw new IOException("invalid BPE merge");
                merges[i][0]=a;merges[i][1]=b;mergeRanks.put((((long)a)<<32)|(b&0xffffffffL),256+i);
                byte[] x=tokens[a],y=tokens[b],z=Arrays.copyOf(x,x.length+y.length);
                System.arraycopy(y,0,z,x.length,y.length);tokens[id]=z;
            }
            int count=readInt(in);if(count<1||count>1000)throw new IOException("invalid tensor count");
            for(int i=0;i<count;i++){
                String name=readString(in);int rank=readInt(in);
                if(rank<1||rank>2)throw new IOException("invalid tensor rank");
                long size=1;int[] shape=new int[rank];
                for(int j=0;j<rank;j++){shape[j]=readInt(in);if(shape[j]<1)throw new IOException("invalid tensor shape");size*=shape[j];}
                if(size>30000000)throw new IOException("tensor too large");
                int kind=quant?in.readUnsignedByte():0;
                if(kind==4&&six){
                    if(rank!=2||!name.startsWith("blocks."))throw new IOException("invalid sparse tensor");
                    float scale=Float.intBitsToFloat(readInt(in));if(!Float.isFinite(scale)||scale<=0)throw new IOException("invalid sparse scale");
                    float[] residual=new float[shape[0]];
                    for(int j=0;j<residual.length;j++){residual[j]=Float.intBitsToFloat(readInt(in));if(!Float.isFinite(residual[j]))throw new IOException("invalid residual");}
                    byte[] codes=new byte[(int)((size+63)/64)];in.readFully(codes);
                    qw.put(name,codes);scales.put(name,scale);residuals.put(name,residual);sparse.add(name);continue;
                }
                if(kind==3&&one){float scale=Float.intBitsToFloat(readInt(in));if(!Float.isFinite(scale)||scale<=0||rank!=2)throw new IOException("invalid binary");byte[] a=new byte[(int)((size+7)/8)];in.readFully(a);qw.put(name,a);scales.put(name,scale);binary.add(name);continue;}
                if(kind==2&&four){float scale=Float.intBitsToFloat(readInt(in));if(!Float.isFinite(scale)||scale<=0||rank!=2)throw new IOException("invalid int4");byte[] a=new byte[(int)((size+1)/2)];in.readFully(a);qw.put(name,a);scales.put(name,scale);packed4.add(name);continue;}
                if(kind==1){float scale=Float.intBitsToFloat(readInt(in));if(!Float.isFinite(scale)||scale<=0||rank!=2)throw new IOException("invalid quantization");byte[] a=new byte[(int)size];in.readFully(a);qw.put(name,a);scales.put(name,scale);continue;}
                if(kind!=0)throw new IOException("invalid tensor encoding");
                float[] a=new float[(int)size];
                for(int j=0;j<a.length;j++)a[j]=Float.intBitsToFloat(readInt(in));
                w.put(name,a);
            }
            if(in.read()!=-1)throw new IOException("trailing model bytes");
        }
    }
    public int vocabSize(){return vocab;}
    public int contextLength(){return length;}
    private float[] weight(String key){float[] a=w.get(key);if(a==null)throw new IllegalStateException("missing "+key);return a;}
    private int qvalue(String name,byte[] q,int i){if(binary.contains(name))return ((q[i>>>3]>>>(i&7))&1)==1?1:-1;if(!packed4.contains(name))return q[i];int v=q[i>>>1]&255;return ((i&1)==0?v&15:v>>>4)-8;}
    private float[] linear(float[] x,String key,int out){
        String name=key+".weight";byte[] q=qw.get(name);float scale=q==null?1f:scales.get(name);
        float[] m=q==null?weight(name):null,b=w.get(key+".bias"),y=new float[out];
        if(sparse.contains(name)){
            float sum=0;for(float v:x)sum+=v;
            float[] correction=residuals.get(name);
            for(int i=0;i<out;i++){
                float s=(b==null?0:b[i])+correction[i]*sum;
                int begin=i*x.length,end=begin+x.length;
                for(int block=begin/64;block<=(end-1)/64;block++){
                    int code=q[block]&255, pos=block*64+(code&63);
                    if(pos>=begin&&pos<end)s+=((code&64)!=0?scale:-scale)*x[pos-begin];
                }
                y[i]=s;
            }
            return y;
        }
        for(int i=0;i<out;i++){float s=b==null?0:b[i];int off=i*x.length;if(q!=null){float dot=0;for(int j=0;j<x.length;j++)dot+=qvalue(name,q,off+j)*x[j];s+=dot*scale;}else for(int j=0;j<x.length;j++)s+=m[off+j]*x[j];y[i]=s;}return y;
    }
    private float[] norm(float[] x,String key){
        float[] g=weight(key+".scale"),y=new float[x.length];float meanSquare=0;
        for(float v:x)meanSquare+=v*v;meanSquare/=x.length;
        float inv=(float)(1.0/Math.sqrt(meanSquare+1e-6));
        for(int i=0;i<x.length;i++)y[i]=x[i]*inv*g[i];return y;
    }
    private static void add(float[] x,float[] y){for(int i=0;i<x.length;i++)x[i]+=y[i];}
    private float[] forward(List<Integer> ids){
        int t=Math.min(ids.size(),length),start=ids.size()-t,dim=width/heads;
        float[][] x=new float[t][width];float[] emb=w.get("embed.weight"),pos=w.get("pos.weight");
        byte[] qe=qw.get("embed.weight"),qp=qw.get("pos.weight");float se=qe==null?1f:scales.get("embed.weight"),sp=qp==null?1f:scales.get("pos.weight");
        for(int i=0;i<t;i++)for(int j=0;j<width;j++){int e=ids.get(start+i)*width+j,p=i*width+j;x[i][j]=(qe==null?emb[e]:qvalue("embed.weight",qe,e)*se)+(qp==null?pos[p]:qvalue("pos.weight",qp,p)*sp);}
        for(int l=0;l<layers;l++){
            String p="blocks."+l+".";float[][] qkv=new float[t][];
            for(int i=0;i<t;i++)qkv[i]=linear(norm(x[i],p+"norm1"),p+"qkv",3*width);
            for(int i=0;i<t;i++){
                float[] attended=new float[width];
                for(int h=0;h<heads;h++){
                    float[] score=new float[i+1];float max=-Float.MAX_VALUE;
                    for(int k=0;k<=i;k++){float dot=0;for(int j=0;j<dim;j++)dot+=qkv[i][h*dim+j]*qkv[k][width+h*dim+j];score[k]=dot/(float)Math.sqrt(dim);max=Math.max(max,score[k]);}
                    double sum=0;for(int k=0;k<=i;k++){score[k]=(float)Math.exp(score[k]-max);sum+=score[k];}
                    for(int k=0;k<=i;k++){float a=(float)(score[k]/sum);for(int j=0;j<dim;j++)attended[h*dim+j]+=a*qkv[k][2*width+h*dim+j];}
                }
                add(x[i],linear(attended,p+"proj",width));
                float[] hidden=linear(norm(x[i],p+"norm2"),p+"fc1",4*width);
                for(int j=0;j<hidden.length;j++){double v=hidden[j];hidden[j]=(float)(0.5*v*(1+Math.tanh(0.7978845608*(v+0.044715*v*v*v))));}
                add(x[i],linear(hidden,p+"fc2",width));
            }
        }
        return linear(norm(x[t-1],"norm"),"lm_head",vocab);
    }
    private List<Integer> encode(String text){
        byte[] raw=text.getBytes(StandardCharsets.UTF_8);ArrayList<Integer> ids=new ArrayList<>(raw.length);
        for(byte b:raw)ids.add(b&255);
        while(ids.size()>1){
            int best=-1,rank=Integer.MAX_VALUE;
            for(int i=0;i<ids.size()-1;i++){int a=ids.get(i),b=ids.get(i+1);
                Integer id=mergeRanks.get((((long)a)<<32)|(b&0xffffffffL));if(id!=null&&id-256<rank){rank=id-256;best=i;}}
            if(best<0)break;ids.set(best,256+rank);ids.remove(best+1);
        }
        return ids;
    }
    private String decode(List<Integer> ids){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int id:ids)if(id>=0&&id<tokens.length)try{out.write(tokens[id]);}catch(IOException ignored){}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    public String generate(String prompt,int maxNewTokens,float temperature,int topK){
        List<Integer> ids=encode(prompt);int initial=ids.size();Random random=new Random();
        String text="";
        for(int step=0;step<Math.min(maxNewTokens,256);step++){
            float[] logits=forward(ids);float max=-Float.MAX_VALUE;
            for(float v:logits)if(Float.isFinite(v))max=Math.max(max,v);
            int k=Math.max(1,Math.min(topK,vocab));float[] sorted=logits.clone();Arrays.sort(sorted);float cutoff=sorted[vocab-k];
            double[] probs=new double[vocab];double sum=0;
            for(int i=0;i<vocab;i++)if(logits[i]>=cutoff&&Float.isFinite(logits[i])){probs[i]=Math.exp((logits[i]-max)/Math.max(.05f,temperature));sum+=probs[i];}
            if(!(sum>0))break;double pick=random.nextDouble()*sum;int next=vocab-1;
            for(int i=0;i<vocab;i++){pick-=probs[i];if(pick<=0){next=i;break;}}
            ids.add(next);String decoded=decode(ids);text=decoded.startsWith(prompt)?decoded.substring(prompt.length()):decoded;
            if(text.contains("<|end|>")){text=text.substring(0,text.indexOf("<|end|>"));break;}
        }
        return text.trim();
    }
}
