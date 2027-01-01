package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class HQExchangeItem {
    static JsonObject verified(String payload, String secret) {
        String[] parts = payload.split("\\.", -1);
        if (parts.length != 3 || !parts[0].equals("HQ1") || secret.length() < 32
            || !parts[2].matches("[a-f0-9]{64}")) {
            throw new IllegalArgumentException("Invalid HQ item definition.");
        }
        try {
            var hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = hmac.doFinal(("HQ1." + parts[1]).getBytes(StandardCharsets.UTF_8));
            if (!MessageDigest.isEqual(expected, HexFormat.of().parseHex(parts[2]))) {
                throw new IllegalArgumentException("Invalid HQ item signature.");
            }
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("HQ item verification unavailable.", failure);
        }
        return JsonParser.parseString(new String(Base64.getDecoder().decode(parts[1]), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
