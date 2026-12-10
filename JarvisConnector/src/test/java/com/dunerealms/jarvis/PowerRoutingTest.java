package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dunerealms.jarvis.PowerRouting.Dir;
import com.dunerealms.jarvis.PowerRouting.Kind;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PowerRoutingTest {
    private record Pos(int x, int y, int z) {}

    private record Cell(Kind kind, Dir front) {}

    /** A tiny world: BatBoxes face EAST unless a test says otherwise, so +x is their output side. */
    private static final class World implements PowerRouting.Layout<Pos> {
        final Map<Pos, Cell> cells = new HashMap<>();
        final Set<Pos> unloaded = new java.util.HashSet<>();

        Pos put(int x, int y, int z, Kind kind) { return put(x, y, z, kind, Dir.EAST); }

        Pos put(int x, int y, int z, Kind kind, Dir front) {
            var pos = new Pos(x, y, z);
            cells.put(pos, new Cell(kind, front));
            return pos;
        }

        @Override public Kind kind(Pos node) { return cells.getOrDefault(node, new Cell(Kind.NONE, Dir.NORTH)).kind(); }
        @Override public Dir front(Pos node) { return cells.get(node).front(); }
        @Override public boolean loaded(Pos node) { return !unloaded.contains(node); }

        @Override public Pos step(Pos node, Dir dir) {
            return switch (dir) {
                case EAST -> new Pos(node.x() + 1, node.y(), node.z());
                case WEST -> new Pos(node.x() - 1, node.y(), node.z());
                case UP -> new Pos(node.x(), node.y() + 1, node.z());
                case DOWN -> new Pos(node.x(), node.y() - 1, node.z());
                case SOUTH -> new Pos(node.x(), node.y(), node.z() + 1);
                case NORTH -> new Pos(node.x(), node.y(), node.z() - 1);
            };
        }
    }

    @Test
    void aBatBoxTakesPowerOnEverySideButTheFrontAndTheTopIsNoLongerReserved() {
        var world = new World();
        var box = world.put(0, 0, 0, Kind.BUFFER);              // front = EAST
        var back = world.put(-1, 0, 0, Kind.SOURCE);
        var top = world.put(0, 1, 0, Kind.SOURCE);
        var bottom = world.put(0, -1, 0, Kind.SOURCE);
        var left = world.put(0, 0, -1, Kind.SOURCE);
        var right = world.put(0, 0, 1, Kind.SOURCE);
        var front = world.put(1, 0, 0, Kind.SOURCE);
        var feeders = PowerRouting.upstream(world, box);
        assertEquals(Set.of(back, top, bottom, left, right), feeders);
        assertFalse(feeders.contains(front));
    }

    @Test
    void aBatBoxGivesPowerOnlyThroughItsFront() {
        var world = new World();
        var box = world.put(0, 0, 0, Kind.BUFFER);
        world.put(-1, 0, 0, Kind.CONSUMER);
        world.put(0, 1, 0, Kind.CONSUMER);
        var front = world.put(1, 0, 0, Kind.CONSUMER);
        assertEquals(Set.of(front), PowerRouting.downstream(world, box));
    }

    @Test
    void externalMachinesCanRequestPowerWithoutBecomingCableSegments() {
        var world = new World();
        var box = world.put(0, 0, 0, Kind.BUFFER);
        var external = new Pos(1, 0, 0);
        var unreachable = new Pos(2, 0, 0);
        assertEquals(Set.of(box), PowerRouting.upstream(world, external));
        assertTrue(PowerRouting.upstream(world, unreachable).isEmpty());
        world.put(0, 0, 0, Kind.BUFFER, Dir.WEST);
        assertTrue(PowerRouting.upstream(world, external).isEmpty());
    }

    @Test
    void cablesCarryPowerBothWays() {
        var world = new World();
        var generator = world.put(0, 0, 0, Kind.SOURCE);
        for (int x = 1; x <= 3; x++) world.put(x, 0, 0, Kind.CABLE);
        var box = world.put(4, 0, 0, Kind.BUFFER, Dir.SOUTH);   // the generator end of the cable enters its WEST side
        assertEquals(Set.of(box), PowerRouting.downstream(world, generator));
        assertEquals(Set.of(generator), PowerRouting.upstream(world, box));

        // the same cable also carries a box's output the other way along it
        var other = new World();
        var out = other.put(4, 0, 0, Kind.BUFFER, Dir.WEST);
        for (int x = 1; x <= 3; x++) other.put(x, 0, 0, Kind.CABLE);
        var machine = other.put(0, 0, 0, Kind.CONSUMER);
        assertEquals(Set.of(machine), PowerRouting.downstream(other, out));
        assertEquals(Set.of(out), PowerRouting.upstream(other, machine));
    }

    @Test
    void aStorageBoxFeedsABatBoxFromItsFrontOnly() {
        var world = new World();
        var storage = world.put(0, 0, 0, Kind.BUFFER);          // front = EAST
        world.put(1, 0, 0, Kind.CABLE);
        var box = world.put(2, 0, 0, Kind.BUFFER, Dir.UP);
        assertEquals(Set.of(storage), PowerRouting.upstream(world, box));

        var sideways = new World();
        var side = sideways.put(0, 0, 0, Kind.BUFFER, Dir.NORTH);   // front points away from the cable
        sideways.put(1, 0, 0, Kind.CABLE);
        var target = sideways.put(2, 0, 0, Kind.BUFFER, Dir.UP);
        assertTrue(PowerRouting.upstream(sideways, target).isEmpty());
        assertTrue(PowerRouting.downstream(sideways, side).isEmpty());
    }

    @Test
    void aGeneratorFillsStorageThroughAnInputSide() {
        var world = new World();
        var generator = world.put(0, 0, 0, Kind.SOURCE);
        var storage = world.put(1, 0, 0, Kind.BUFFER, Dir.EAST); // generator touches its WEST side
        assertEquals(Set.of(storage), PowerRouting.downstream(world, generator));

        var wrong = new World();
        var source = wrong.put(0, 0, 0, Kind.SOURCE);
        wrong.put(1, 0, 0, Kind.BUFFER, Dir.WEST);               // generator touches its front
        assertTrue(PowerRouting.downstream(wrong, source).isEmpty());
    }

    @Test
    void aTransformerTakesPowerOnItsInputSidesAndStartsANewSegmentAtItsFront() {
        var world = new World();
        var generator = world.put(0, 0, 0, Kind.SOURCE);
        for (int x = 1; x <= 20; x++) world.put(x, 0, 0, Kind.CABLE);
        var transformer = world.put(21, 0, 0, Kind.RELAY);        // front EAST: the cable enters its WEST side
        for (int x = 22; x <= 41; x++) world.put(x, 0, 0, Kind.CABLE);
        var machine = world.put(42, 0, 0, Kind.CONSUMER);
        assertEquals(Set.of(transformer, machine), PowerRouting.downstream(world, generator));
        assertTrue(PowerRouting.upstream(world, machine).contains(transformer));
        assertTrue(PowerRouting.upstream(world, machine).contains(generator));

        var blocked = new World();
        var source = blocked.put(0, 0, 0, Kind.SOURCE);
        for (int x = 1; x <= 5; x++) blocked.put(x, 0, 0, Kind.CABLE);
        blocked.put(6, 0, 0, Kind.RELAY, Dir.WEST);               // its front faces the generator side: no input there
        assertTrue(PowerRouting.downstream(blocked, source).isEmpty());
    }

    @Test
    void aSegmentOfCableIsLimitedToTwentyAndUnloadedChunksAreSkipped() {
        var world = new World();
        var generator = world.put(0, 0, 0, Kind.SOURCE);
        for (int x = 1; x <= 20; x++) world.put(x, 0, 0, Kind.CABLE);
        var machine = world.put(21, 0, 0, Kind.CONSUMER);
        assertEquals(Set.of(machine), PowerRouting.downstream(world, generator));
        world.put(21, 0, 0, Kind.CABLE);
        world.put(22, 0, 0, Kind.CONSUMER);
        assertTrue(PowerRouting.downstream(world, generator).isEmpty());

        var gap = new World();
        var start = gap.put(0, 0, 0, Kind.SOURCE);
        var cable = gap.put(1, 0, 0, Kind.CABLE);
        gap.put(2, 0, 0, Kind.CONSUMER);
        gap.unloaded.add(cable);
        assertTrue(PowerRouting.downstream(gap, start).isEmpty());
    }

    @Test
    void aMachineTakesPowerFromABatBoxFrontOnEverySide() {
        var world = new World();
        var machine = world.put(0, 0, 0, Kind.CONSUMER);
        var box = world.put(1, 0, 0, Kind.BUFFER, Dir.WEST);     // its front faces the machine
        var wrongWay = world.put(0, 1, 0, Kind.BUFFER, Dir.EAST); // its front faces away from the machine
        var feeders = PowerRouting.upstream(world, machine);
        assertTrue(feeders.contains(box));
        assertFalse(feeders.contains(wrongWay));
    }

    @Test
    void routesAreWalkedOncePerUpdateNoMatterHowManyGeneratorsAndMachinesAsk() {
        var world = new World();
        var box = world.put(0, 0, 0, Kind.BUFFER);
        for (int x = 1; x <= 15; x++) world.put(x, 0, 0, Kind.CABLE);
        for (int z = 1; z <= 6; z++) world.put(-1, 0, z, Kind.SOURCE);
        var counting = new PowerRouting.Layout<Pos>() {
            int walks;
            @Override public Kind kind(Pos node) { walks++; return world.kind(node); }
            @Override public Dir front(Pos node) { return world.front(node); }
            @Override public Pos step(Pos node, Dir dir) { return world.step(node, dir); }
            @Override public boolean loaded(Pos node) { return true; }
        };
        var cache = new RouteCache<>(counting);
        var first = cache.reaches(box);
        var feeders = cache.feeders(box);
        int afterFirst = counting.walks;
        for (int asks = 0; asks < 200; asks++) {
            assertEquals(first, cache.reaches(box));
            assertEquals(feeders, cache.feeders(box));
        }
        assertEquals(afterFirst, counting.walks); // 200 repeat questions cost no further cable walking
    }

    @Test
    void whenThereIsNoMarkedFrontEverySideOfABatBoxTakesInAndGivesOut() {
        var world = new World();
        var box = world.put(0, 0, 0, Kind.BUFFER, null);
        var in = Set.of(world.put(-1, 0, 0, Kind.SOURCE), world.put(1, 0, 0, Kind.SOURCE), world.put(0, 1, 0, Kind.SOURCE),
            world.put(0, -1, 0, Kind.SOURCE), world.put(0, 0, 1, Kind.SOURCE), world.put(0, 0, -1, Kind.SOURCE));
        assertEquals(in, PowerRouting.upstream(world, box));

        var out = new World();
        var source = out.put(0, 0, 0, Kind.BUFFER, null);
        var machines = Set.of(out.put(-1, 0, 0, Kind.CONSUMER), out.put(1, 0, 0, Kind.CONSUMER), out.put(0, 1, 0, Kind.CONSUMER),
            out.put(0, -1, 0, Kind.CONSUMER), out.put(0, 0, 1, Kind.CONSUMER), out.put(0, 0, -1, Kind.CONSUMER));
        assertEquals(machines, PowerRouting.downstream(out, source));
    }

    @Test
    void storageAndTransformersPassPowerBothWaysAlongACable() {
        var world = new World();
        var generator = world.put(0, 0, 0, Kind.SOURCE);
        var storage = world.put(1, 0, 0, Kind.BUFFER, null);
        world.put(2, 0, 0, Kind.CABLE);
        var box = world.put(3, 0, 0, Kind.BUFFER, null);
        var transformer = world.put(0, 0, 3, Kind.RELAY, null);
        world.put(0, 0, 1, Kind.CABLE);
        world.put(0, 0, 2, Kind.CABLE);
        assertTrue(PowerRouting.downstream(world, generator).containsAll(Set.of(storage, transformer)));
        assertTrue(PowerRouting.upstream(world, box).contains(storage));
        assertTrue(PowerRouting.downstream(world, storage).contains(box));
        assertTrue(PowerRouting.upstream(world, storage).contains(generator));
    }

    @Test
    void powerPassesThroughTheBatBoxStorageAndTransformerWithTwentyCablesBetweenEach() {
        var world = new World();
        var generator = world.put(0, 0, 0, Kind.SOURCE);
        var batBox = world.put(21, 0, 0, Kind.RELAY, null);
        var storage = world.put(42, 0, 0, Kind.RELAY, null);
        var transformer = world.put(63, 0, 0, Kind.RELAY, null);
        var machine = world.put(84, 0, 0, Kind.CONSUMER);
        for (int x = 1; x < 84; x++) {
            if (x % 21 != 0) world.put(x, 0, 0, Kind.CABLE);
        }
        assertEquals(Set.of(batBox, storage, transformer, machine), PowerRouting.downstream(world, generator));
        assertEquals(Set.of(generator, batBox, storage, transformer), PowerRouting.upstream(world, machine));
    }
}
