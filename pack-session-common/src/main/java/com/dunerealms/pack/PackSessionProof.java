package com.dunerealms.pack;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class PackSessionProof {
    public static final UUID PACK_ID = UUID.fromString("c24c7cf5-a292-539d-971f-a96d8b838162");
    public static final String CHANNEL = "dunerealms:pack_session";
    private static final byte VERSION = 1;
    private static final int NONCE_BYTES = 16;
    private static final int CONTENT_BYTES = 70;
    private static final int SIGNATURE_BYTES = 32;

    private PackSessionProof() {}

    public static byte[] secret(String hex) {
        byte[] key = HexFormat.of().parseHex(hex.trim());
        if (key.length != SIGNATURE_BYTES) throw new IllegalArgumentException("Expected 32-byte pack-session key");
        return key;
    }

    public static boolean validChallenge(byte[] nonce) {
        return nonce.length == NONCE_BYTES;
    }

    public static byte[] response(byte[] key, UUID player, UUID pack, byte[] hash, byte[] nonce, boolean loaded) {
        if (!validChallenge(nonce) || hash.length != 20) throw new IllegalArgumentException("Invalid pack proof fields");
        var packet = ByteBuffer.allocate(CONTENT_BYTES + SIGNATURE_BYTES).put(VERSION);
        uuid(packet, player);
        uuid(packet, pack);
        packet.put(hash).put(nonce).put((byte)(loaded ? 1 : 0));
        packet.put(signature(key, packet.array()));
        return packet.array();
    }

    public static Boolean read(byte[] key, UUID player, UUID pack, byte[] hash, byte[] nonce, byte[] packet) {
        if (packet.length != CONTENT_BYTES + SIGNATURE_BYTES || !validChallenge(nonce) || hash.length != 20) return null;
        byte state = packet[CONTENT_BYTES - 1];
        if (state != 0 && state != 1) return null;
        byte[] expected = response(key, player, pack, hash, nonce, state == 1);
        return MessageDigest.isEqual(expected, packet) ? state == 1 : null;
    }

    private static void uuid(ByteBuffer packet, UUID id) {
        packet.putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
    }

    private static byte[] signature(byte[] key, byte[] wire) {
        try {
            var hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(key, "HmacSHA256"));
            return hmac.doFinal(Arrays.copyOf(wire, CONTENT_BYTES));
        } catch (GeneralSecurityException unavailable) {
            throw new IllegalStateException("Pack session verification is unavailable", unavailable);
        }
    }
}
