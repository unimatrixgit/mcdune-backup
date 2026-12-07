package com.example.duneterrain;
import org.bukkit.Material;
/** Ordinary dune columns; deposits/structures remain separate generation features. */
final class ArrakisStrata {
 static Material material(int depth){if(depth<0)throw new IllegalArgumentException("Negative surface depth");return depth<4?Material.SAND:depth<7?Material.SANDSTONE:Material.STONE;}
 static boolean air(Material material){return material==Material.AIR||material==Material.CAVE_AIR||material==Material.VOID_AIR;}
}
