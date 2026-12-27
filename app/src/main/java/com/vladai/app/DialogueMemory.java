package com.vladai.app;

import android.content.SharedPreferences;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Persistent short-term dialogue memory.
 * Stores complete user/assistant turns and builds a bounded context
 * without cutting a conversation in the middle of a turn.
 */
public final class DialogueMemory {
    private static final int MAX_TURNS = 12;
    private static final int MAX_CONTEXT_CHARS = 10000;
    private static final int MAX_USER_CHARS = 1800;
    private static final int MAX_ANSWER_CHARS = 7600;

    private final SharedPreferences prefs;
    private final ArrayList<Turn> turns = new ArrayList<>();

    private static final class Turn {
        final String user;
        final String answer;

        Turn(String user, String answer) {
            this.user = user == null ? "" : user;
            this.answer = answer == null ? "" : answer;
        }
    }

    public DialogueMemory(SharedPreferences preferences) {
        prefs = preferences;
        load();
    }

    private void load() {
        try {
            JSONArray array = new JSONArray(prefs.getString("turns", "[]"));
            // Older versions stored a flat array: user, answer, user, answer...
            // Ignore a trailing unmatched message rather than pairing it incorrectly.
            for (int i = 0; i + 1 < array.length(); i += 2) {
                String user = array.optString(i, "");
                String answer = array.optString(i + 1, "");
                if (!user.trim().isEmpty() || !answer.trim().isEmpty()) {
                    turns.add(new Turn(user, answer));
                }
            }
            trimTurns();
            if (turns.size() * 2 != array.length()) save();
        } catch (Exception ignored) {
            turns.clear();
        }
    }

    public synchronized void add(String user, String answer) {
        turns.add(new Turn(user, answer));
        trimTurns();
        save();
    }

    private void trimTurns() {
        while (turns.size() > MAX_TURNS) turns.remove(0);
    }

    private void save() {
        JSONArray array = new JSONArray();
        for (Turn turn : turns) {
            array.put(turn.user);
            array.put(turn.answer);
        }
        prefs.edit().putString("turns", array.toString()).apply();
    }

    public synchronized String previousQuestion() {
        for (int i = turns.size() - 1; i >= 0; i--) {
            String question = turns.get(i).user;
            if (!isFollowUp(question)) return question;
        }
        return "";
    }

    public synchronized String recentContext() {
        if (turns.isEmpty()) return "История диалога пуста.";

        List<String> selected = new ArrayList<>();
        int used = 0;

        // Build from newest to oldest, then restore chronological order.
        for (int i = turns.size() - 1; i >= 0; i--) {
            Turn turn = turns.get(i);
            String user = clip(turn.user, MAX_USER_CHARS, false);
            String answer = clip(turn.answer, MAX_ANSWER_CHARS, true);
            String block = "Ты: " + user + "\nVladAI: " + answer + "\n";
            if (used + block.length() > MAX_CONTEXT_CHARS) {
                int remaining = MAX_CONTEXT_CHARS - used;
                if (selected.isEmpty() && remaining > 200) {
                    int answerBudget = Math.max(100, remaining - user.length() - 24);
                    answer = clip(turn.answer, answerBudget, true);
                    block = "Ты: " + user + "\nVladAI: " + answer + "\n";
                    if (block.length() <= remaining) selected.add(block);
                }
                break;
            }
            selected.add(block);
            used += block.length();
        }

        StringBuilder context = new StringBuilder();
        for (int i = selected.size() - 1; i >= 0; i--) context.append(selected.get(i));
        return context.length() == 0 ? "История диалога пуста." : context.toString();
    }

    private String clip(String value, int limit, boolean keepEnd) {
        if (value == null) return "";
        String text = value.trim();
        if (text.length() <= limit) return text;
        if (limit <= 24) return text.substring(text.length() - limit);
        String marker = keepEnd ? "[начало ответа сокращено] ...\n" : "... [вопрос сокращён]";
        if (keepEnd) return marker + text.substring(text.length() - (limit - marker.length()));
        return text.substring(0, limit - marker.length()) + marker;
    }

    public synchronized String expandPrevious() {
        String answer = previousAnswer();
        if (answer.isEmpty()) return "Сначала задай вопрос.";
        if (answer.startsWith("Пока не знаю") ||
                answer.startsWith("У меня пока недостаточно")) {
            return "У меня пока нет дополнительных знаний. Уточни вопрос или запусти научный поиск.";
        }
        return "Вот что у меня уже есть по этой теме:\n" + answer +
                "\nДля новых подробностей запусти научный поиск или добавь урок.";
    }

    public synchronized String previousAnswer() {
        return turns.isEmpty() ? "" : turns.get(turns.size() - 1).answer;
    }

    public boolean isFollowUp(String value) {
        String text = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replace('ё', 'е').trim().replaceAll("[?!.,]+$", "")
                .replaceAll("\\s+", " ");
        return text.equals("поясни") ||
                text.equals("объясни подробнее") ||
                text.equals("а почему") ||
                text.equals("почему") ||
                text.equals("продолжи") ||
                text.equals("можно подробнее") ||
                text.equals("расскажи еще") ||
                text.equals("подробнее") ||
                text.equals("расскажи подробнее") ||
                text.equals("продолжай") ||
                text.equals("а подробнее");
    }

    public synchronized void clear() {
        turns.clear();
        prefs.edit().remove("turns").apply();
    }
}
