package com.example.dunegui;
import java.util.Map;
/** Presentation only; callers retain canonical faction/world keys for persistence and commands. */
public final class PublicNames {
 private static final Map<String,String> LABELS=Map.ofEntries(
     Map.entry("vaerkring routekeepers","Guild Navigators"),
     Map.entry("vaerkring routekeeper","Guild Navigator"),
     Map.entry("vaerkring navigator","Guild Navigator"),
     Map.entry("aerdrecht","Atreides"),
     Map.entry("harkveen","Harkonnen"),
     Map.entry("korenholt","Corrino"),
     Map.entry("oordwijk","Ordos"),
     Map.entry("vrijduin","Fremen"),
     Map.entry("vaerkring","Spacing Guild"),
     Map.entry("routekeepers","Navigators"),
     Map.entry("routekeeper","Navigator"),
     Map.entry("koopkring","CHOAM"),
     Map.entry("dunemarks","Solaris"),
     Map.entry("dunemark","Solaris"),
     Map.entry("specerhuis","Steward of Dune"),
     Map.entry("welvaart house","House of Water"),
     Map.entry("arrakduin","Arrakis"),
     Map.entry("kaladam","Caladan"),
     Map.entry("giedermark","Giedi Prime"),
     Map.entry("kaiterhof","Kaitain"),
     Map.entry("sigmadraken iv","Sigma Draconis IV"),
     Map.entry("reclaimer suits","Stillsuits"),
     Map.entry("reclaimer suit","Stillsuit"),
     Map.entry("rockhavens","Sietches"),
     Map.entry("rockhaven","Sietch"),
     Map.entry("dune maw","Shai-Hulud"),
     Map.entry("artreides","Atreides"),
     Map.entry("harkonen","Harkonnen"),
     Map.entry("corinno","Corrino"),
     Map.entry("corino","Corrino"),
     Map.entry("guidi prime","Giedi Prime"),
     Map.entry("salusa secunda","Salusa Secundus"),
     Map.entry("serevan","Arrakis"),
     Map.entry("pelareth","Caladan"),
     Map.entry("varkesh","Giedi Prime"),
     Map.entry("orivane","Kaitain"),
     Map.entry("nivareth","Sigma Draconis IV")
 );
 private static final java.util.regex.Pattern NAME=java.util.regex.Pattern.compile(
     "(?i)\\b(?:"+LABELS.keySet().stream().sorted(java.util.Comparator.comparingInt(String::length).reversed())
         .map(java.util.regex.Pattern::quote).collect(java.util.stream.Collectors.joining("|"))+")\\b");
 public static String text(String text){
     if(text==null)return null;
     return NAME.matcher(text).replaceAll(m -> LABELS.get(m.group().toLowerCase(java.util.Locale.ROOT)));
 }
 @SuppressWarnings("unchecked") public static <T>T text(T value){return value instanceof String string?(T)text(string):value;}
 private PublicNames(){}
}
