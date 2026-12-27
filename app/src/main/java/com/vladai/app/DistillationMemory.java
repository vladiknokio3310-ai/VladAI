package com.vladai.app;

import android.content.Context;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Stores candidate teacher answers from the multi-model team.
 * These are training examples, not verified facts or copied model weights.
 */
public final class DistillationMemory {
 private final File dataset;
 public DistillationMemory(Context context) {
  dataset = new File(context.getFilesDir(), "teacher_dataset.jsonl");
 }
 public synchronized boolean add(String question, String teamReport) {
  if (question == null || teamReport == null) return false;
  String marker = "=== Итог команды ===";
  int at = teamReport.lastIndexOf(marker);
  if (at < 0) return false;
  String answer = teamReport.substring(at + marker.length()).trim();
  if (answer.length() < 80 || answer.length() > 20000) return false;
  String lower = answer.toLowerCase(Locale.ROOT);
  if (lower.contains("не удалось собрать общий итог") ||
      lower.contains("недостаточно ответов") ||
      lower.startsWith("ошибка")) return false;
  try {
   JSONObject row = new JSONObject();
   row.put("question", question.trim());
   row.put("answer", answer);
   row.put("source", "multi_model_consensus_candidate");
   row.put("verified", false);
   row.put("created_at", System.currentTimeMillis());
   try (FileOutputStream out = new FileOutputStream(dataset, true)) {
    out.write((row.toString() + "\\n").getBytes(StandardCharsets.UTF_8));
    out.flush();
   }
   return true;
  } catch (Exception e) {
   return false;
  }
 }
 public synchronized int count() {
  if (!dataset.exists()) return 0;
  int n = 0;
  try (BufferedReader r = new BufferedReader(new InputStreamReader(
       new FileInputStream(dataset), StandardCharsets.UTF_8))) {
   while (r.readLine() != null) n++;
  } catch (Exception ignored) {}
  return n;
 }
 public File file() { return dataset; }
}
