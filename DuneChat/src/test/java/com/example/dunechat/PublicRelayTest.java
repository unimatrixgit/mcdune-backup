package com.example.dunechat;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PublicRelayTest {
    @Test void acrossBackends(@TempDir Path root) throws Exception {
        var a = new PublicRelay(root);
        var b = new PublicRelay(root);
        var lobby = new PublicRelay(root);
        var line = new PublicRelay.Line(UUID.randomUUID(),"Traveler","Hello 🌍");
        a.publish(line);
        var late = new PublicRelay(root);
        var got = new ArrayList<PublicRelay.Line>();
        a.poll(got::add);
        late.poll(got::add);
        assertTrue(got.isEmpty());
        b.poll(got::add);
        b.poll(got::add);
        lobby.poll(got::add);
        assertEquals(List.of(line,line),got);
        lobby.publish(line);
        a.poll(got::add);
        assertEquals(3,got.size());
    }
}
