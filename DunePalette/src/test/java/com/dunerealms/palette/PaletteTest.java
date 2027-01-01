package com.dunerealms.palette;

import java.util.*;
import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaletteTest {
    @Test void functionalWood() throws Exception {
        try(var in=new java.io.BufferedReader(new java.io.InputStreamReader(getClass().getResourceAsStream("/palette.tsv")))){
            var entries=in.lines().map(s->s.split("\t")[2]).filter(s->s.startsWith("mooshroom/")).toList();
            assertEquals(19,entries.size());
            for(var key:entries) assertTrue(Palette.wood(key).name().contains("BIRCH"),key);
        }
        assertEquals(org.bukkit.Material.BIRCH_CHEST_BOAT,Palette.wood("mooshroom/chest_boat"));
        assertEquals(org.bukkit.Material.BIRCH_SIGN,Palette.wood("mooshroom/sign"));
        assertNull(Palette.wood("building/golden_bars"));
    }
    @Test void accessIsScoped(){
        assertTrue(Palette.allowed("lobby_arrakis",GameMode.CREATIVE,true));
        assertFalse(Palette.allowed("guild_lobby",GameMode.CREATIVE,true));
        assertFalse(Palette.allowed("lobby_arrakis",GameMode.SURVIVAL,true));
        assertFalse(Palette.allowed("lobby_arrakis",GameMode.CREATIVE,false));
    }
    @Test void pagesAndSearch(){
        assertEquals(0,Palette.lastPage(0));
        assertEquals(0,Palette.lastPage(36));
        assertEquals(1,Palette.lastPage(37));
        var entry=new Palette.Entry("Blocks","Guild Station","tekkit/boxing_machine","display");
        assertTrue(entry.matches("All","boxing_machine"));
        assertTrue(entry.matches("Blocks","GUILD"));
        assertFalse(entry.matches("Kitchen","Guild"));
    }
    @Test void catalogIncludesPlantsAndBlocks() throws Exception {
        try(var stream=getClass().getResourceAsStream("/palette.tsv")){
            var rows=new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).lines().toList();
            var ids=new HashSet<String>();
            for(String line:rows){
                String[] r=line.split("\\t");
                assertEquals(4,r.length);
                assertTrue(Palette.TABS.contains(r[0]));
                assertTrue(ids.add(r[2]+"@"+r[3]),line);
            }
            for(String suffix:List.of("bars","door","trapdoor","stairs","slab","wall"))
                assertTrue(ids.contains("building/golden_"+suffix+"@gold"));
            assertEquals(19,ids.stream().filter(i->i.startsWith("mooshroom/")).count());
            assertEquals(61,rows.stream().filter(r->r.startsWith("Crops\t")).count());
            for(String key:List.of("tekkit/animal_breeder","tekkit/butcher_block","tekkit/milk_station","tekkit/sandtrout_breeder","tin/raw_tin_block","cooking/flour_mill","tekkit/boxing_machine"))
                assertTrue(ids.contains(key+"@display"),key);
        }
    }
}
