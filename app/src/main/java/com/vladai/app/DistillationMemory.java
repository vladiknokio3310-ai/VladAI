package com.vladai.app;

import android.content.Context;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Stores candidate teacher answers. Candidates are not verified facts and are not
 * automatically treated as training labels.
 */
public final class DistillationMemory {
 private static final long MAX_DATASET_BYTES = 50L * 1024L * 1024L;
 private final File dataset;

 public DistillationMemory(Context context) {
  dataset = new File(context.getFilesDir(), "teacher_dataset.jsonl");
 }

 public synchronized boolean add(String question, String teamReport) {
  if (question == null || teamReport == null) return false;
  String q = question.trim();
  if (q.length() < 8 || q.length() > 6000) return false;
  String marker = "=== Итог команды ===";
  int at = teamReport.lastIndexOf(marker);
  if (at < 0) return false;
  String answer = teamReport.substring(at + marker.length()).trim();
  if (answer.length() < 100 || answer.length() > 20000) return false;
  int qualityScore = EvolutionEngine.scoreCandidate(answer);
  if (qualityScore < 45) return false;
  String lower = answer.toLowerCase(Locale.ROOT);
  if (lower.contains("не удалось собрать общий итог") ||
      lower.contains("недостаточно ответов") ||
      lower.startsWith("ошибка") ||
      lower.contains("не могу помочь с этим запросом")) return false;

  String fingerprint = sha256(q.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ") +
          "\n" + answer.toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
  try {
   if (dataset.exists() && dataset.length() >= MAX_DATASET_BYTES) return false;
   if (containsFingerprint(fingerprint)) return false;
   JSONObject row = new JSONObject();
   row.put("question", q);
   row.put("answer", answer);
   row.put("source", "multi_model_consensus_candidate");
   row.put("verified", false);
   row.put("quality_score", qualityScore);
   row.put("quality_method", "structural_heuristic_not_fact_check");
   row.put("fingerprint", fingerprint);
   row.put("created_at", System.currentTimeMillis());
   try (FileOutputStream out = new FileOutputStream(dataset, true)) {
    out.write((row.toString() + "\n").getBytes(StandardCharsets.UTF_8));
    out.flush();
   }
   return true;
  } catch (Exception e) {
   return false;
  }
 }

 private boolean containsFingerprint(String fingerprint) {
  if (!dataset.exists()) return false;
  try (BufferedReader r = new BufferedReader(new InputStreamReader(
       new FileInputStream(dataset), StandardCharsets.UTF_8))) {
   String line;
   while ((line = r.readLine()) != null) {
    try {
     JSONObject row = new JSONObject(line);
     if (fingerprint.equals(row.optString("fingerprint"))) return true;
     // Compatibility with older records written before fingerprints existed.
     if (row.has("question") && row.has("answer")) {
      String old = sha256(row.optString("question").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ") +
              "\n" + row.optString("answer").toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
      if (fingerprint.equals(old)) return true;
     }
    } catch (Exception ignored) {}
   }
  } catch (Exception ignored) {}
  return false;
 }

 private String sha256(String value) {
  try {
   byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
   StringBuilder out = new StringBuilder();
   for (byte b : digest) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
   return out.toString();
  } catch (Exception e) {
   throw new IllegalStateException("SHA-256 unavailable", e);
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

 public synchronized void exportTo(java.io.OutputStream output) throws java.io.IOException {
  if (!dataset.exists()) return;
  try (java.io.InputStream input = new java.io.FileInputStream(dataset)) {
   byte[] buffer = new byte[8192];
   int n;
   while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
   output.flush();
  }
 }

 public File file() { return dataset; }
}
