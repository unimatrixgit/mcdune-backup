package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NativeKitGrantTest {
 static final UUID REQUEST=UUID.fromString("1fa03954-62cf-440a-b762-8b45924c3061");static final String SECRET="a".repeat(64);
 JsonObject data(){return JsonParser.parseString("{\"action\":\"items.kitset-grant\",\"requestId\":\""+REQUEST+"\",\"serverKey\":\"lobby\",\"issuedAt\":1000,\"expiresAt\":2000,\"recipients\":[{\"uuid\":\"96d2f3d6-aa99-4f61-aa82-dc1920983422\",\"receiptId\":\"4c20d066-2795-4939-a12b-b7372dd9a31a\"}],\"items\":[{}]}").getAsJsonObject();}
 JsonObject envelope(JsonObject data)throws Exception{String payload=Base64.getEncoder().encodeToString(data.toString().getBytes(StandardCharsets.UTF_8));var m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));var e=new JsonObject();e.addProperty("schema",1);e.addProperty("payload",payload);e.addProperty("signature",HexFormat.of().formatHex(m.doFinal(payload.getBytes(StandardCharsets.UTF_8))));return e;}
 @Test void acceptsAnExactCurrentSignedGrant()throws Exception{assertEquals("lobby",NativeKitGrant.verified(envelope(data()),SECRET,"lobby",REQUEST,1500).get("serverKey").getAsString());}
 @Test void paidKitsUseTheSameBoundSignedInventoryProtocol()throws Exception{var d=data();d.addProperty("action","items.kitset-purchase");assertEquals("items.kitset-purchase",NativeKitGrant.verified(envelope(d),SECRET,"lobby",REQUEST,1500).get("action").getAsString());d.addProperty("action","arbitrary-command");assertThrows(Exception.class,()->NativeKitGrant.verified(envelope(d),SECRET,"lobby",REQUEST,1500));}
 @Test void expiryAndWrongWorldReject()throws Exception{var e=envelope(data());assertThrows(Exception.class,()->NativeKitGrant.verified(e,SECRET,"arrakis",REQUEST,1500));assertThrows(Exception.class,()->NativeKitGrant.verified(e,SECRET,"lobby",REQUEST,2000));}
 @Test void modifiedPayloadRejects()throws Exception{var e=envelope(data());e.addProperty("payload",e.get("payload").getAsString()+"A");assertThrows(Exception.class,()->NativeKitGrant.verified(e,SECRET,"lobby",REQUEST,1500));}
 @Test void duplicateRecipientsReject()throws Exception{var d=data();d.getAsJsonArray("recipients").add(d.getAsJsonArray("recipients").get(0).deepCopy());assertThrows(Exception.class,()->NativeKitGrant.verified(envelope(d),SECRET,"lobby",REQUEST,1500));}
 @Test void anotherRequestCannotReplayTheManifest()throws Exception{assertThrows(Exception.class,()->NativeKitGrant.verified(envelope(data()),SECRET,"lobby",UUID.randomUUID(),1500));}
}
