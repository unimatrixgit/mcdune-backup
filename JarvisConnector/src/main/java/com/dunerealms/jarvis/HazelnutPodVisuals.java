package com.dunerealms.jarvis;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Match the three native cocoa body bounds rather than drawing a full-block inventory sprite. */
final class HazelnutPodVisuals {
    private HazelnutPodVisuals() {}
    static Vector3f size(int age){
        if(age<0||age>2)throw new IllegalArgumentException("Invalid pod age");
        return new Vector3f((4+2*age)/16f+.03f,(5+2*age)/16f+.03f,.05f);
    }
    static Location position(Block block,BlockFace support,int age){
        size(age);
        double towardLog=.5-((5+2*age)/16d+.01);
        var at=block.getLocation().add(.5+towardLog*support.getModX(),(19-2*age)/32d,.5+towardLog*support.getModZ());
        at.setDirection(support.getOppositeFace().getDirection());
        return at;
    }
    static void configure(ItemDisplay display,int age){
        display.setTransformation(new Transformation(new Vector3f(),new Quaternionf(),size(age),new Quaternionf()));
    }
    static void removeLater(Plugin plugin,ItemDisplay display){
        Bukkit.getScheduler().runTask(plugin,()->{if(display.isValid())display.remove();});
    }
}
