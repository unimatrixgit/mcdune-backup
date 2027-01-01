package com.dunerealms.jarvis;

import com.google.gson.*;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/** Uses the existing private game bridge credential. Never logs it or returns codes. */
final class SharedGameApi implements AutoCloseable {
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
 private final File config;
 SharedGameApi(File config){this.config=config;}
 JsonObject exchange(JsonObject data)throws Exception{return post("/internal/game/exchange",data,1048576,true);}
 JsonObject spice(JsonObject data)throws Exception{return post("/internal/game/spice",data,16384,true);}
 JsonObject kitGrants(JsonObject data)throws Exception{
  JsonObject result=post("/internal/game/kit-grants",data,1048576,true);
  if(!result.has("rejectedStatus")||result.get("rejectedStatus").getAsInt()!=400||!data.has("itemGifts"))return result;
  JsonObject legacy=data.deepCopy();legacy.remove("itemGifts");return post("/internal/game/kit-grants",legacy,1048576);
 }
 JsonObject redeemItem(JsonObject data)throws Exception{return post("/internal/game/item-redeem",data,16384,true);}
 JsonObject rihla(JsonObject data)throws Exception{return post("/internal/game/rihla",data,262144,true);}
 JsonObject guild(JsonObject data)throws Exception{return post("/internal/game/guild",data);}
 JsonObject homeGuild(JsonObject data)throws Exception{return post("/internal/game/guild",data,262144,true);}
 JsonObject home(JsonObject data)throws Exception{return post("/internal/game/home",data,16384,true);}
 JsonObject warMuster(JsonObject data)throws Exception{return post("/internal/game/war-muster",data,2000000,true);}
 JsonObject wars(JsonObject data)throws Exception{return post("/internal/game/wars",data,2000000,true);}
 JsonObject imperialRaids(JsonObject data)throws Exception{return post("/internal/game/imperial-raids",data,262144,true);}
 JsonObject organisationBranding(JsonObject data)throws Exception{return post("/internal/game/organisations",data,131072);}
 JsonObject organisation(JsonObject data)throws Exception {return post("/internal/game/organisations",data);}
  JsonObject homeCleanup(JsonObject data)throws Exception{return post("/internal/game/home-relocation",data);}
 JsonObject quests(JsonObject data)throws Exception {return post("/internal/game/quests",data);}
 JsonObject decisions(JsonObject data)throws Exception {return post("/internal/game/decisions",data);}
 JsonObject questEvent(JsonObject data)throws Exception{return post("/internal/game/quest-events",data);}
 JsonObject itemPreview(JsonObject data)throws Exception {return post("/internal/game/item-designs",data);}
 static int responseLimit(String path) {
  return "/internal/game/quests".equals(path) ? 1048576 : 262144;
 }
 static byte[] readResponse(InputStream in,String path,int maximum)throws IOException {
  byte[] body=in.readNBytes(maximum+1);
  if(body.length>maximum)throw new IOException(switch(path){
   case "/internal/game/quests" -> "Quest view is too large";
   case "/internal/game/organisations" -> "Organisation view is too large";
   default -> "Game response is too large";
  });
  return body;
 }
 private JsonObject post(String path,JsonObject data)throws Exception{return post(path,data,responseLimit(path));}
 private JsonObject post(String path,JsonObject data,int maximum)throws Exception {return post(path,data,maximum,false);}
 private JsonObject post(String path,JsonObject data,int maximum,boolean exchange)throws Exception {
  if(org.bukkit.Bukkit.isPrimaryThread())throw new IllegalStateException("Website actions must run asynchronously");
  var settings=YamlConfiguration.loadConfiguration(config);String origin=settings.getString("origin",""),secret=settings.getString("secret","");
  if(!origin.equals("https://cp.dunerealms.com")||secret.length()<32)throw new IOException("Game bridge unavailable");
  var request=HttpRequest.newBuilder(URI.create(origin+path)).timeout(Duration.ofSeconds(15)).header("Authorization","Bearer "+secret).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(data.toString())).build();
  var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());byte[] body;try(var in=response.body()){body=readResponse(in,path,maximum);}
  JsonObject result=JsonParser.parseString(new String(body,StandardCharsets.UTF_8)).getAsJsonObject();
  if(exchange&&response.statusCode()>=400&&response.statusCode()<500){result.addProperty("rejectedStatus",response.statusCode());return result;}
  boolean successful=response.statusCode()==200||response.statusCode()==201&&path.equals("/internal/game/rihla");
  if(!successful||!result.has("ok")||!result.get("ok").getAsBoolean())throw new IOException(result.has("message")?result.get("message").getAsString():"Organisation service unavailable");return result;
 }
 JsonObject nativeState() throws Exception {
  return nativeState(null);
 }
 JsonObject nativeState(String server) throws Exception {
  if(org.bukkit.Bukkit.isPrimaryThread())throw new IllegalStateException("Website reads must run asynchronously");
  var settings=YamlConfiguration.loadConfiguration(config);
  String origin=settings.getString("origin",""),secret=settings.getString("secret","");
  if(!origin.equals("https://cp.dunerealms.com")||secret.length()<32)throw new IOException("Game bridge unavailable");
  var request=HttpRequest.newBuilder(URI.create(origin+"/internal/game/native-state")).timeout(Duration.ofSeconds(15))
   .header("Authorization","Bearer "+secret).header("Content-Type","application/json")
   .POST(HttpRequest.BodyPublishers.ofString(server==null?"{\"action\":\"read\"}":"{\"action\":\"read\",\"server\":\""+server+"\"}")).build();
  var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());byte[] body;
  try(var in=response.body()){body=in.readNBytes(2_000_001);}
  if(response.statusCode()!=200||body.length>2_000_000)throw new IOException("Native key view unavailable (HTTP "+response.statusCode()+")");
  var result=JsonParser.parseString(new String(body,StandardCharsets.UTF_8)).getAsJsonObject();
  if(!result.get("ok").getAsBoolean()||result.get("schema").getAsInt()!=1||Math.abs(System.currentTimeMillis()-result.get("observedAt").getAsLong())>90000)throw new IOException("Invalid native key view");
  if(server!=null&&(!result.has("server")||!server.equals(result.get("server").getAsString())))throw new IOException("Native server scope changed");
  return result;
 }
 boolean worldOnline(String world)throws Exception {
  if(org.bukkit.Bukkit.isPrimaryThread())throw new IllegalStateException("Website reads must run asynchronously");
  var request=HttpRequest.newBuilder(URI.create("https://cp.dunerealms.com/api/worlds")).timeout(Duration.ofSeconds(8)).GET().build();
  var response=http.send(request,HttpResponse.BodyHandlers.ofString());if(response.statusCode()!=200||response.body().length()>16384)return false;
  var data=JsonParser.parseString(response.body()).getAsJsonObject();if(!data.has("available")||!data.get("available").getAsBoolean()||!data.has("checkedAt")||data.get("checkedAt").isJsonNull()||Math.abs(System.currentTimeMillis()-data.get("checkedAt").getAsLong())>90000)return false;
  for(var row:data.getAsJsonArray("servers")){var server=row.getAsJsonObject();if(world.replace('_','-').equals(server.get("id").getAsString()))return "online".equals(server.get("state").getAsString());}return false;
 }
 JsonObject requestHouse(UUID player,String faction,int version,UUID requestId) throws Exception {
  if(org.bukkit.Bukkit.isPrimaryThread())throw new IllegalStateException("Website reads must run asynchronously");
  var settings=YamlConfiguration.loadConfiguration(config);
  String origin=settings.getString("origin",""),secret=settings.getString("secret","");
  if(!origin.equals("https://cp.dunerealms.com")||secret.length()<32)throw new IOException("House bridge unavailable");
  JsonObject data=new JsonObject();data.addProperty("action",faction==null?"read":"choose");data.addProperty("uuid",player.toString());
  if(faction!=null){data.addProperty("faction",faction);data.addProperty("version",version);data.addProperty("confirmed",true);data.addProperty("requestId",requestId.toString());}
  var req=HttpRequest.newBuilder(URI.create(origin+"/internal/game/house")).timeout(Duration.ofSeconds(10)).header("Authorization","Bearer "+secret).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(data.toString())).build();
  var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
  byte[] body;try(var in=response.body()){body=in.readNBytes(32769);}
  if(body.length>32768)throw new IOException("House response too large");
  JsonObject result=JsonParser.parseString(new String(body,StandardCharsets.UTF_8)).getAsJsonObject();
  if(response.statusCode()!=200)throw new IOException(response.statusCode()==403?"Link your personal Minecraft account at cp.dunerealms.com first.":response.statusCode()==409?"Your House record changed. Reopen the menu.":"The House register is temporarily unavailable. Please retry.");
  if(!result.has("ok")||!result.get("ok").getAsBoolean()||!result.has("choices")||result.getAsJsonArray("choices").size()!=5)throw new IOException("Invalid House response");
  return result;
 }
 @Override public void close(){http.shutdown();}
}
