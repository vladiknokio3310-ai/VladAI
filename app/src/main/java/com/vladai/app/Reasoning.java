package com.vladai.app;
import java.util.*;

public final class Reasoning {
 private final LearningMemory lessons;
 private final KnowledgeBase knowledge;
 private final FactMemory facts;
 private final AnswerMemory answers;
 public Reasoning(LearningMemory l,KnowledgeBase k,FactMemory f,AnswerMemory a){lessons=l;knowledge=k;facts=f;answers=a;}
 public String respond(String question){
  String result=knowledge.search(question);
  if(result==null)result=facts.get(question);
  if(result==null)result=answers.match(question);
  if(result==null)result=lessons.find(question);
  if(result!=null&&!result.trim().isEmpty())return result;
  String q=question.toLowerCase(Locale.ROOT).trim();
  if(q.equals("привет")||q.equals("здравствуй")||q.equals("привет!"))return "Привет! Чем помочь?";
  if(q.contains("что ты умеешь"))return "Я могу искать научные публикации, хранить уроки и факты, обсуждать задачи с подключёнными ИИ. Используй /помощь.";
  if(q.startsWith("почему")||q.startsWith("зачем"))return "У меня пока недостаточно проверенных знаний, чтобы объяснить причину. Уточни вопрос или используй научный поиск.";
  return "Пока не знаю достоверного ответа. Можешь запустить научный поиск или научить меня командой /урок вопрос => ответ.";
 }
}
