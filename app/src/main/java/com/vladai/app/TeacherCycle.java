package com.vladai.app;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.util.concurrent.TimeUnit;

/** Periodically gathers reviewed teacher answers. It does not modify model weights. */
public final class TeacherCycle extends Worker {
 private static final String UNIQUE="vladai_teacher_distillation";
 private static final String[] TOPICS={"Основы Python и надёжный код","Java и архитектура Android","Линейная алгебра для ML","Вероятность и статистика","Transformer и механизм внимания","Обучение языковых моделей","Алгоритмы и структуры данных","Информационная безопасность","Научный метод и проверка фактов","Отладка и тестирование","Базы данных","Обработка естественного языка"};
 public TeacherCycle(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
 public static void schedule(Context c){
  Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
  PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(TeacherCycle.class,6,TimeUnit.HOURS).setConstraints(constraints).build();
  WorkManager.getInstance(c.getApplicationContext()).enqueueUniquePeriodicWork(UNIQUE,ExistingPeriodicWorkPolicy.UPDATE,request);
 }
 public static void cancel(Context c){WorkManager.getInstance(c.getApplicationContext()).cancelUniqueWork(UNIQUE);}
 @NonNull @Override public Result doWork(){
  Context c=getApplicationContext(); SharedPreferences prefs=c.getSharedPreferences("auto",Context.MODE_PRIVATE);
  if(!prefs.getBoolean("enabled",false))return Result.success();
  TeamAI team=new TeamAI(c.getSharedPreferences("team",Context.MODE_PRIVATE));
  boolean[] selected=new boolean[TeamAI.NAMES.length]; int count=0;
  for(int i=0;i<selected.length;i++){selected[i]=!team.key(i).isEmpty()&&!team.model(i).isEmpty()&&team.endpoint(i).startsWith("https://");if(selected[i])count++;}
  if(count<2)return Result.retry();
  int index=prefs.getInt("teacher_index",0)%TOPICS.length; String topic=TOPICS[index];
  String task="Подготовь точный учебный материал на русском по теме: "+topic+". Объясни понятие, приведи пример и ограничения. Не выдумывай факты и источники; отмечай неопределённость.";
  try{String report=team.run(task,selected); DistillationMemory memory=new DistillationMemory(c);
   if(memory.add(task,report)){
    int marker=report.lastIndexOf("=== Итог команды ===");
    String finalAnswer=marker>=0?report.substring(marker+"=== Итог команды ===".length()).trim():"";
    int quality=EvolutionEngine.scoreCandidate(finalAnswer);
    prefs.edit().putInt("teacher_index",(index+1)%TOPICS.length).apply();
    EvolutionEngine.recordCycle(c,topic,quality,memory.count());
    android.util.Log.i("VladAI","Evolution cycle saved; score="+quality+"; total="+memory.count());
    return Result.success();
   }
   return Result.retry();
  }catch(Exception e){android.util.Log.e("VladAI","Teacher cycle failed",e);return Result.retry();}
 }
}
