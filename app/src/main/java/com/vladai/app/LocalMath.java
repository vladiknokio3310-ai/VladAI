package com.vladai.app;
import java.math.*;
import java.util.regex.*;

/** Offline arithmetic with precedence, parentheses and decimal numbers. */
public final class LocalMath {
 private final String s; private int p;
 private LocalMath(String s){this.s=s;}
 public static String solve(String q){
  if(q==null||q.length()>256)return null;
  String s=q.toLowerCase(java.util.Locale.ROOT).trim()
   .replaceFirst("^(сколько будет|посчитай|вычисли|реши)\\s*[: ]*","")
   .replace('×','*').replace('÷','/').replace(',','.')
   .replaceAll("[?=\\s]+$","").replaceAll("\\s+","");
  if(s.isEmpty()||!s.matches("[0-9.+*/()^%\\-]+")||!s.matches(".*[0-9].*"))return null;
  try{LocalMath m=new LocalMath(s);BigDecimal v=m.expr();if(m.p!=s.length())return null;
   return s+" = "+v.stripTrailingZeros().toPlainString();
  }catch(ArithmeticException e){return "Ошибка вычисления: "+(e.getMessage()==null?"недопустимая операция":e.getMessage());}
  catch(RuntimeException e){return null;}
 }
 private boolean eat(char c){if(p<s.length()&&s.charAt(p)==c){p++;return true;}return false;}
 private BigDecimal expr(){BigDecimal v=term();while(p<s.length()){if(eat('+'))v=v.add(term());else if(eat('-'))v=v.subtract(term());else break;}return v;}
 private BigDecimal term(){BigDecimal v=unary();while(p<s.length()){if(eat('*'))v=v.multiply(unary(),MathContext.DECIMAL64);else if(eat('/'))v=v.divide(unary(),MathContext.DECIMAL64);else if(eat('%'))v=v.remainder(unary(),MathContext.DECIMAL64);else break;}return v;}
 private BigDecimal unary(){if(eat('+'))return unary();if(eat('-'))return unary().negate();return power();}
 private BigDecimal power(){BigDecimal v=atom();if(eat('^')){BigDecimal exp=unary();int n=exp.intValueExact();if(Math.abs((long)n)>100)throw new ArithmeticException("слишком большая степень");if(n<0)return BigDecimal.ONE.divide(v.pow(-n,MathContext.DECIMAL64),MathContext.DECIMAL64);return v.pow(n,MathContext.DECIMAL64);}return v;}
 private BigDecimal atom(){if(eat('(')){BigDecimal v=expr();if(!eat(')'))throw new IllegalArgumentException();return v;}int start=p;while(p<s.length()&&(Character.isDigit(s.charAt(p))||s.charAt(p)=='.'))p++;if(start==p)throw new IllegalArgumentException();return new BigDecimal(s.substring(start,p));}
}
