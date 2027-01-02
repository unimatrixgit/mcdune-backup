package com.example.duneterrain;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.generator.*;
import org.bukkit.persistence.PersistentDataType;

/** Marks only coordinates actually emitted by our spice generator or authenticated bloom. */
final class SpiceDepositProvenance extends BlockPopulator {
 static final NamespacedKey KEY=new NamespacedKey("dunerealms","generated_spice_deposit");
 record Position(int x,int y,int z){}
 private record ChunkKey(UUID world,int x,int z){}
 private final Map<ChunkKey,Set<Position>> pending=new ConcurrentHashMap<>();
 private final Map<ChunkKey,Position> blooms=new ConcurrentHashMap<>();
 void bloom(WorldInfo world,int cx,int cz,Position position){if(world.getUID()!=null&&blooms.size()<4096)blooms.put(new ChunkKey(world.getUID(),cx,cz),position);}
 private static final NamespacedKey BUDGET = new NamespacedKey("dunerealms","arrakis_blooms_v1");
 private static final PersistentDataType<long[],long[]> ROWS = PersistentDataType.LONG_ARRAY;
 static boolean reserve(Block b, boolean armed) {
  if (!Bukkit.isPrimaryThread() || !"arrakis".equals(b.getWorld().getName())) return false;
  var data=b.getWorld().getPersistentDataContainer();
  long[] next=BloomBudget.reserve(data.getOrDefault(BUDGET,ROWS,new long[0]),b.getX(),b.getZ(),System.currentTimeMillis(),armed);
  if(next==null)return false;
  data.set(BUDGET,ROWS,next);
  return true;
 }
 static boolean finishOrReserve(Block b) {
  var data=b.getWorld().getPersistentDataContainer();
  long[] rows=data.getOrDefault(BUDGET,ROWS,new long[0]);
  if(!BloomBudget.finish(rows,b.getX(),b.getZ(),System.currentTimeMillis()))return reserve(b,false);
  data.set(BUDGET,ROWS,rows);
  return true;
 }
 static void observe(Block b) {
  if(b.getChunk().getPersistentDataContainer().has(bloomKey(b.getX(),b.getY(),b.getZ()),PersistentDataType.BYTE))
  {
   var data=b.getWorld().getPersistentDataContainer();
   long[] rows=data.getOrDefault(BUDGET,ROWS,new long[0]);
   long[] next=BloomBudget.observe(rows,b.getX(),b.getZ());
   if(rows!=next)data.set(BUDGET,ROWS,next);
  }
 }
 void placeBloom(Chunk chunk, DuneTerrain plugin) {
  Position p=blooms.remove(new ChunkKey(chunk.getWorld().getUID(),chunk.getX(),chunk.getZ()));
  if(p==null)return;
  Block top=chunk.getBlock(p.x()&15,p.y(),p.z()&15);
  if(!top.getType().isAir())return;
  for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
   if(top.getRelative(dx,-1,dz).getType()!=Material.SAND)return;
  if(!reserve(top,true))return;
  for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
   top.getRelative(dx,-1,dz).setType(Material.MAGMA_BLOCK,false);
  top.setType(Material.MAGMA_BLOCK,false);
  chunk.getPersistentDataContainer().set(bloomKey(p.x(),p.y(),p.z()),PersistentDataType.BYTE,(byte)1);
  plugin.announceSpiceBloom(top.getLocation());
 }
 void commitBloom(Chunk chunk){
  Position p=blooms.remove(new ChunkKey(chunk.getWorld().getUID(),chunk.getX(),chunk.getZ()));if(p==null)return;
  if(chunk.getBlock(p.x()&15,p.y(),p.z()&15).getType()==Material.MAGMA_BLOCK)chunk.getPersistentDataContainer().set(bloomKey(p.x(),p.y(),p.z()),PersistentDataType.BYTE,(byte)1);
 }
 private static NamespacedKey bloomKey(int x,int y,int z){return new NamespacedKey("dunerealms","generated_spice_bloom_"+(x&15)+"_"+y+"_"+(z&15));}
 static boolean takeBloom(Block center){
  var data=center.getChunk().getPersistentDataContainer();var key=bloomKey(center.getX(),center.getY(),center.getZ());
  boolean authentic=Byte.valueOf((byte)1).equals(data.get(key,PersistentDataType.BYTE));data.remove(key);return authentic;
 }
 static void invalidateBloom(Block changed){
  World world=changed.getWorld();for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++){
   int x=changed.getX()+dx,z=changed.getZ()+dz;if(!world.isChunkLoaded(x>>4,z>>4))continue;
   var tags=world.getChunkAt(x>>4,z>>4).getPersistentDataContainer();
   var key=bloomKey(x,changed.getY()+dy,z);
   if(!tags.has(key,PersistentDataType.BYTE))continue;
   tags.remove(key);
   var data=world.getPersistentDataContainer();
   long[] rows=data.getOrDefault(BUDGET,ROWS,new long[0]);
   if(BloomBudget.finish(rows,x,z,System.currentTimeMillis()))data.set(BUDGET,ROWS,rows);
  }
 }
 void capture(WorldInfo world,int cx,int cz,Collection<Position> positions,ChunkGenerator.ChunkData data){
  if(world.getUID()==null||pending.size()>=4096)return; // Fail closed; never grow an unbounded generation cache.
  Set<Position> actual=new HashSet<>();
  for(Position p:positions)if(hostSand(data.getType(p.x(),p.y(),p.z())))actual.add(new Position(cx*16+p.x(),p.y(),cz*16+p.z()));
  if(!actual.isEmpty())pending.put(new ChunkKey(world.getUID(),cx,cz),Set.copyOf(actual));
 }
 @Override public void populate(WorldInfo world,Random random,int cx,int cz,LimitedRegion region){
  Set<Position> positions=pending.remove(new ChunkKey(world.getUID(),cx,cz));if(positions==null)return;
  for(Position p:positions)if(region.isInRegion(p.x(),p.y(),p.z())){
   Material host=region.getType(p.x(),p.y(),p.z());
   if(!hostSand(host))continue;
   // Materialize the block entity only after native carving and structure population.
   region.setType(p.x(),p.y(),p.z(),Material.SUSPICIOUS_SAND);
   if(!mark(region.getBlockState(p.x(),p.y(),p.z())))region.setType(p.x(),p.y(),p.z(),host);
  }
 }
 static boolean hostSand(Material type){return type==Material.SAND||type==Material.RED_SAND;}
 static boolean mark(BlockState state){
  if(state.getType()!=Material.SUSPICIOUS_SAND||!(state instanceof BrushableBlock tile)||tile.getLootTable()!=null||tile.getItem()!=null&&!tile.getItem().isEmpty())return false;
  tile.getPersistentDataContainer().set(KEY,PersistentDataType.BYTE,(byte)1);
  // Each authoritative creation is a separate deposit, even when a later bloom reuses its coordinates.
  tile.getPersistentDataContainer().set(new NamespacedKey("dunerealms","machine_deposit_generation"),PersistentDataType.STRING,UUID.randomUUID().toString());
  return tile.update(true,false);
 }
 static boolean authentic(Block block){
  if(block.getType()!=Material.SUSPICIOUS_SAND||!(block.getState() instanceof BrushableBlock tile)||tile.getLootTable()!=null||tile.getItem()!=null&&!tile.getItem().isEmpty())return false;
  return Byte.valueOf((byte)1).equals(tile.getPersistentDataContainer().get(KEY,PersistentDataType.BYTE));
 }
 static void forget(Block block){if(block.getState() instanceof TileState tile){tile.getPersistentDataContainer().remove(KEY);tile.update(false,false);}}
}
