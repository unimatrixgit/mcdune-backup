package com.dunerealms.ban;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.*;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.time.Duration;

public enum Custody {
 FREE, PRISONER, RESELECT;
 private static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
 public static CompletableFuture<Custody> query(UUID target,UUID actor,String reason){
  if(!Boolean.parseBoolean(System.getenv("DUNE_JAIL_ENABLED"))){
   if(actor==null)return CompletableFuture.completedFuture(FREE);
   return CompletableFuture.failedFuture(new IllegalStateException("Jail disabled"));
  }
  URI endpoint;
  try{
   endpoint=URI.create(System.getenv("DUNE_JAIL_ENDPOINT"));
   if(endpoint.getHost()==null||!("https".equalsIgnoreCase(endpoint.getScheme())||("http".equalsIgnoreCase(endpoint.getScheme())&&"127.0.0.1".equals(endpoint.getHost()))))throw new IllegalArgumentException();
  }catch(RuntimeException invalid){return CompletableFuture.failedFuture(new IllegalStateException("Invalid custody endpoint"));}
  String key=System.getenv("DUNE_JAIL_SECRET");
  if(key==null||key.length()<32)return CompletableFuture.failedFuture(new IllegalStateException("Missing custody configuration"));
  var data=new JsonObject();
  data.addProperty("uuid",target.toString());
  data.addProperty("action",actor==null?"status":"sentence");
  if(actor!=null){data.addProperty("actor",actor.toString());data.addProperty("reason",reason);}
  var request=HttpRequest.newBuilder(endpoint)
   .timeout(Duration.ofSeconds(5)).header("Authorization","Bearer "+key).header("Content-Type","application/json")
   .POST(HttpRequest.BodyPublishers.ofString(data.toString())).build();
  return CLIENT.sendAsync(request,HttpResponse.BodyHandlers.ofString()).thenApply(response->{
   if(response.statusCode()!=200)throw new IllegalStateException("Custody service unavailable");
   return valueOf(JsonParser.parseString(response.body()).getAsJsonObject().get("state").getAsString());
  });
 }
 public String backend(){return this==PRISONER?"kaitain":this==RESELECT?"lobby":null;}
}
