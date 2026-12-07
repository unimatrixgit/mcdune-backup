package com.dunerealms.pack;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PackSessionProofTest {
    @Test void bindsVerifiedStatusToTheExactBackendChallenge() {
        var key = PackSessionProof.secret("12".repeat(32));
        var player = UUID.randomUUID();
        var pack = PackSessionProof.PACK_ID;
        byte[] nonce = new byte[16], hash = new byte[20];
        var positive = PackSessionProof.response(key, player, pack, hash, nonce, true);
        assertEquals(Boolean.TRUE, PackSessionProof.read(key, player, pack, hash, nonce, positive));
        assertNull(PackSessionProof.read(key, UUID.randomUUID(), pack, hash, nonce, positive));
        assertNull(PackSessionProof.read(key, player, UUID.randomUUID(), hash, nonce, positive));
        nonce[0]++;
        assertNull(PackSessionProof.read(key, player, pack, hash, nonce, positive));
        var revoked = PackSessionProof.response(key, player, pack, hash, nonce, false);
        assertEquals(Boolean.FALSE, PackSessionProof.read(key, player, pack, hash, nonce, revoked));
        revoked[revoked.length - 1]++;
        assertNull(PackSessionProof.read(key, player, pack, hash, nonce, revoked));
        nonce[0]--;
        var otherKey = PackSessionProof.secret("13".repeat(32));
        assertNull(PackSessionProof.read(otherKey, player, pack, hash, nonce, positive));
        hash[0]++;
        assertNull(PackSessionProof.read(key, player, pack, hash, nonce, positive));
    }
}
