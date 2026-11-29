package com.dunerealms.jarvis;
import com.google.gson.*;
import java.util.*;

/** Strict DTO for the authenticated existing JARVIS bridge; never treats a quote as payment. */
record ImperialRaidPermit(UUID id,UUID requestId,String inputHash,UUID nonce,long expiresAt,UUID actor,
                         UUID orderingClan,UUID targetClan,String orderingName,String targetName,
                         String sourceAccountId,long feeMinor,String server,UUID chainId,int retaliation,
                         UUID world,double x,double y,double z,long claimRevision,long noticeMs,long durationMs,
                         boolean accepted,long acceptedAt,UUID receiptKeyId,String bankOrderId,JsonObject binding){
 ImperialRaidPermit{binding=binding.deepCopy();}
 @Override public JsonObject binding(){return binding.deepCopy();}
 private static String text(JsonObject o,String k){JsonElement e=o.get(k);if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())throw new IllegalArgumentException("Invalid raid field: "+k);return e.getAsString();}
 private static long number(JsonObject o,String k){JsonElement e=o.get(k);if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber()||!e.getAsString().matches("-?[0-9]{1,16}"))throw new IllegalArgumentException("Invalid raid number: "+k);return e.getAsLong();}
 private static UUID id(JsonObject o,String k){String s=text(o,k);UUID id=UUID.fromString(s);if(!id.toString().equals(s.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Invalid raid identity");return id;}
 static ImperialRaidPermit parse(JsonObject response,String expectedServer,long now){
  if(!response.has("ok")||!response.get("ok").getAsBoolean()||number(response,"schema")!=1)throw new IllegalArgumentException("Invalid raid response");
  String state=text(response,"state");if(!Set.of("prepared","accepted").contains(state))throw new IllegalArgumentException("Invalid raid state");
  boolean accepted=state.equals("accepted");JsonObject o=response.getAsJsonObject("order");if(o==null)throw new IllegalArgumentException("Missing raid order");
  String server=text(o,"server"),hash=text(o,"inputHash"),currency=text(o,"currency"),account=text(o,"sourceAccountId"),money=text(o,"feeMinor");
  if(!server.equals(expectedServer)||!hash.matches("[a-f0-9]{64}")||!currency.equals("DM")||!account.matches("[1-9][0-9]{0,11}")||!money.matches("[0-9]{1,16}"))throw new IllegalArgumentException("Invalid raid binding");
  long level=number(o,"retaliationLevel"),fee=Long.parseLong(money),expires=number(o,"expiresAt");
  if(level<0||level>3||fee!=2_500_000+500_000*level||!accepted&&expires<=now)throw new IllegalArgumentException("Raid terms expired or changed");
  UUID ordering=id(o,"orderingClanId"),target=id(o,"targetClanId");if(ordering.equals(target))throw new IllegalArgumentException("Cannot raid same clan");
  JsonObject home=o.getAsJsonObject("home"),position=home.getAsJsonObject("position"),policy=o.getAsJsonObject("policy");
  double x=position.get("x").getAsDouble(),y=position.get("y").getAsDouble(),z=position.get("z").getAsDouble();
  if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||Math.abs(x)>30_000_000||Math.abs(z)>30_000_000||Math.abs(y)>2048)throw new IllegalArgumentException("Invalid raid home");
  long revision=number(home,"claimRevision"),notice=number(policy,"noticeMs"),duration=number(policy,"durationMs");
  if(revision<1||notice!=600_000||duration!=900_000||number(policy,"baseRaiders")!=4||number(policy,"perDefender")!=1||number(policy,"maxRaiders")!=14||number(policy,"minDefendersOnline")!=0)throw new IllegalArgumentException("Unsupported raid policy");
  String orderingName=text(o,"orderingClanName"),targetName=text(o,"targetClanName");
  if(orderingName.isBlank()||targetName.isBlank()||orderingName.length()>100||targetName.length()>100)throw new IllegalArgumentException("Invalid clan display name");
  long acceptedAt=accepted?number(o,"acceptedAt"):0;UUID receipt=accepted?id(o,"receiptKeyId"):null;
  String bankOrder=accepted?text(o,"bankOrderId"):null;
  if(accepted&&(acceptedAt<=0||acceptedAt>now+30_000||bankOrder.isBlank()||bankOrder.length()>100))throw new IllegalArgumentException("Invalid accepted receipt");
  UUID orderId=id(o,"id"),requestId=id(o,"requestId");JsonObject intent=new JsonObject();intent.addProperty("server",server);intent.addProperty("uuid",id(o,"actorUuid").toString());intent.addProperty("requestId",requestId.toString());intent.addProperty("orderingClanId",ordering.toString());intent.addProperty("targetClanId",target.toString());intent.addProperty("sourceAccountId",account);
  if(!orderId.equals(requestId)||!ImperialRaidRequests.intentHash(intent).equals(hash))throw new IllegalArgumentException("Raid intent hash changed");
  return new ImperialRaidPermit(orderId,requestId,hash,id(o,"preflightNonce"),expires,id(o,"actorUuid"),ordering,target,orderingName,targetName,
    account,fee,server,id(o,"chainId"),(int)level,id(home,"worldUuid"),x,y,z,revision,notice,duration,accepted,acceptedAt,receipt,bankOrder,o);
 }
 ImperialRaid.Order execution(){
  if(!accepted||receiptKeyId==null||bankOrderId==null)throw new IllegalStateException("Prepared order is unpaid");
  return new ImperialRaid.Order(id,orderingClan.toString(),targetClan.toString(),orderingName,targetName,world,x,y,z,acceptedAt+noticeMs,retaliation);
 }
}
