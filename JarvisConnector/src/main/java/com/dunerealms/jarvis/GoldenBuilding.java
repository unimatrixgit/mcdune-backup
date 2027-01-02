package com.dunerealms.jarvis;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.Keyed;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class GoldenBuilding implements Listener {
    private static final String PREFIX="gold_building_";
    private static final NamespacedKey DISPLAY=new NamespacedKey("dunerealms","gold_building_display");
    private static final NamespacedKey ID=new NamespacedKey("dunerealms","gold_building_item");
    private static final NamespacedKey PREVIEW=new NamespacedKey("dunerealms","preview_only");
    private static final Map<Material,String> TYPES=Map.of(Material.IRON_DOOR,"golden_door",
        Material.IRON_TRAPDOOR,"golden_trapdoor",Material.IRON_BARS,"golden_bars",
        Material.STONE_BRICK_STAIRS,"golden_stairs", Material.STONE_BRICK_SLAB,"golden_slab",
        Material.STONE_BRICK_WALL,"golden_wall",TinOre.RAW_CARRIER,"raw_tin_block");
    /** Golden building recipes. The vanilla iron recipes are untouched (different ingredient). */
    record Spec(Material material,String id,int count,List<String> shape) {
        int ingredients(){return shape.stream().mapToInt(row->row.replace(" ","").length()).sum();}
        Material input(){return material==Material.STONE_BRICK_WALL?Material.GOLD_BLOCK:Material.GOLD_INGOT;}
    }
    static final List<Spec> SPECS=List.of(
        new Spec(Material.IRON_DOOR,"golden_door",3,List.of("GG","GG","GG")),
        new Spec(Material.IRON_TRAPDOOR,"golden_trapdoor",1,List.of("GG","GG")),
        new Spec(Material.IRON_BARS,"golden_bars",16,List.of("GGG","GGG")),
        new Spec(Material.STONE_BRICK_STAIRS,"golden_stairs",4,List.of("G  ","GG ","GGG")),
        new Spec(Material.STONE_BRICK_SLAB,"golden_slab",6,List.of("GGG")),
        new Spec(Material.STONE_BRICK_WALL,"golden_wall",6,List.of("GGG","GGG")));
    private static final NamespacedKey ENGINE_ID=new NamespacedKey("executableitems","ei-id");
    private static final NamespacedKey LEGACY_ID=new NamespacedKey("dunerealms","item");
    static NamespacedKey recipeKey(Spec spec){return new NamespacedKey("dunerealms",spec.id());}
    private static Spec spec(Recipe recipe){
        if(!(recipe instanceof Keyed keyed)||!"dunerealms".equals(keyed.getKey().getNamespace()))return null;
        for(var spec:SPECS) if(spec.id().equals(keyed.getKey().getKey())) return spec;
        return null;
    }
    /** Only ordinary gold ingredients count: no custom/engine items, previews or currency-style metadata. */
    private static boolean plainGold(ItemStack item, Material input){
        if(item==null||item.isEmpty()||item.getType()!=input)return false;
        if(!item.hasItemMeta())return true;
        var data=item.getItemMeta().getPersistentDataContainer();
        return !data.has(ENGINE_ID)&&!data.has(LEGACY_ID)&&!data.has(PREVIEW);
    }
    private static boolean plainGold(ItemStack[] matrix, Spec spec){
        if(matrix==null)return false;
        boolean any=false;
        for(var item:matrix){
            if(item==null||item.isEmpty())continue;
            if(!plainGold(item,spec.input()))return false;
            any=true;
        }
        return any;
    }
    private static void register(){
        for(var spec:SPECS){
            var key=recipeKey(spec);
            Bukkit.removeRecipe(key);
            var recipe=new ShapedRecipe(key,item(spec.material(),spec.count()));
            recipe.shape(spec.shape().toArray(new String[0]));
            recipe.setIngredient('G',spec.input());
            recipe.setCategory(CraftingBookCategory.BUILDING);
            Bukkit.addRecipe(recipe);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepare(PrepareItemCraftEvent event){
        if(spec(event.getRecipe())!=null&&!plainGold(event.getInventory().getMatrix(),spec(event.getRecipe())))event.getInventory().setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void craft(CraftItemEvent event){
        if(spec(event.getRecipe())!=null&&!plainGold(event.getInventory().getMatrix(),spec(event.getRecipe())))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void crafter(CrafterCraftEvent event){
        if(spec(event.getRecipe())==null)return;
        var contents=event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter?crafter.getInventory().getContents():null;
        if(!plainGold(contents,spec(event.getRecipe())))event.setCancelled(true);
    }

    private record Pos(UUID world,int x,int y,int z) {
        static Pos from(Block b){return new Pos(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ());}
    }
    private record Visual(String state,List<ItemDisplay> entities) {}

    private final Map<Pos,Visual> visuals=new HashMap<>();
    private final ArrayDeque<Pos> queue=new ArrayDeque<>();
    private final ArrayDeque<Chunk> chunks=new ArrayDeque<>();

    static void start(Plugin plugin){
        var listener=new GoldenBuilding();
        register();
        Bukkit.getPluginManager().registerEvents(listener,plugin);
        for(var world:Bukkit.getWorlds()) for(var chunk:world.getLoadedChunks()) listener.chunks.addLast(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin,listener::tick,1,1);
    }

    private static ItemStack item(Material material,int count){
        if(material==TinOre.RAW_CARRIER)return TinOre.rawBlockItem(count);
        String id=TYPES.get(material);
        var result=new ItemStack(material,count);
        result.editMeta(meta->{
            String name=switch(material){
                case IRON_DOOR->"Golden Door";
                case IRON_TRAPDOOR->"Golden Trapdoor";
                case STONE_BRICK_STAIRS->"Golden Stairs";
                case STONE_BRICK_SLAB->"Golden Slab";
                case STONE_BRICK_WALL->"Golden Wall";
                default->"Golden Bars";
            };
            meta.displayName(net.kyori.adventure.text.Component.text(name,net.kyori.adventure.text.format.NamedTextColor.GOLD));
            meta.setItemModel(new NamespacedKey("dunerealms","building/"+id));
            meta.getPersistentDataContainer().set(ID,PersistentDataType.STRING,id);
        });
        return result;
    }
    private static NamespacedKey key(Block at){
        return new NamespacedKey("dunerealms",PREFIX+(at.getX()&15)+"_"+at.getY()+"_"+(at.getZ()&15));
    }
    private static boolean marked(Block at){
        return at.getWorld().isChunkLoaded(at.getX()>>4,at.getZ()>>4)
            &&at.getChunk().getPersistentDataContainer().has(key(at),PersistentDataType.STRING);
    }
    private static boolean gold(Block at){
        return TYPES.containsKey(at.getType())&&marked(at)&&TYPES.get(at.getType()).equals(
            at.getChunk().getPersistentDataContainer().get(key(at),PersistentDataType.STRING));
    }
    private static boolean authentic(ItemStack source){
        if(source.getType()==TinOre.RAW_CARRIER)return TinOre.rawBlock(source);
        String id=TYPES.get(source.getType());
        if(id==null||!source.hasItemMeta())return false;
        var meta=source.getItemMeta();
        return new NamespacedKey("dunerealms","building/"+id).equals(meta.getItemModel())
            &&!meta.getPersistentDataContainer().has(PREVIEW)
            &&id.equals(meta.getPersistentDataContainer().get(ID,PersistentDataType.STRING));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void slabPair(BlockPlaceEvent event){
        var b=event.getBlockPlaced();
        if(b.getType()==Material.STONE_BRICK_SLAB && event.getBlockReplacedState().getType()==b.getType()
                && b.getBlockData() instanceof Slab slab && slab.getType()==Slab.Type.DOUBLE
                && gold(b)!=authentic(event.getItemInHand()))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void place(BlockPlaceEvent event){
        var at=event.getBlockPlaced();
        if(authentic(event.getItemInHand())&&at.getType()==event.getItemInHand().getType()&&event.canBuild()){
            mark(at);
            if(at.getBlockData() instanceof Door door&&door.getHalf()==Bisected.Half.BOTTOM){
                var top=at.getRelative(BlockFace.UP);
                if(top.getBlockData() instanceof Door above&&above.getHalf()==Bisected.Half.TOP)mark(top);
            }
        }else if(marked(at)){
            clear(at);
            if(event instanceof BlockMultiPlaceEvent multi)
                for(var state:multi.getReplacedBlockStates()) if(marked(state.getBlock()))clear(state.getBlock());
        }
    }
    private void mark(Block at){
        at.getChunk().getPersistentDataContainer().set(key(at),PersistentDataType.STRING,TYPES.get(at.getType()));
        ensure(at);
    }
    private void clear(Block at){
        at.getChunk().getPersistentDataContainer().remove(key(at));
        remove(Pos.from(at));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void drops(BlockDropItemEvent event){
        var at=event.getBlock();
        var type=event.getBlockState().getType();
        if(!TYPES.containsKey(type)||!marked(at))return;
        if(!TYPES.get(type).equals(at.getChunk().getPersistentDataContainer().get(key(at),PersistentDataType.STRING)))return;
        for(var drop:event.getItems()){
            var old=drop.getItemStack();
            if(old.getType()!=type)continue;
            drop.setItemStack(item(type,old.getAmount()));
            break;
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void piston(BlockPistonExtendEvent event){if(event.getBlocks().stream().anyMatch(GoldenBuilding::gold))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void piston(BlockPistonRetractEvent event){if(event.getBlocks().stream().anyMatch(GoldenBuilding::gold))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void trapdoor(PlayerInteractEvent event){
        if(event.getAction()!=Action.RIGHT_CLICK_BLOCK||event.getHand()!=EquipmentSlot.HAND
            ||event.useInteractedBlock()==Event.Result.DENY||event.getPlayer().getGameMode()==GameMode.SPECTATOR)return;
        var at=event.getClickedBlock();
        if(at==null||!gold(at)||!(at.getBlockData() instanceof TrapDoor state))return;
        var player=event.getPlayer();
        if(player.isSneaking()&&(!player.getInventory().getItemInMainHand().isEmpty()
            ||!player.getInventory().getItemInOffHand().isEmpty()))return;
        state.setOpen(!state.isOpen());
        at.setBlockData(state,false);
        ensure(at);
        at.getWorld().playSound(at.getLocation().add(.5,.5,.5),"minecraft:block.iron_trapdoor."+(state.isOpen()?"open":"close"),1,1);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void bedrockCarrier(io.papermc.paper.event.player.PlayerTrackEntityEvent event){
        if(!event.getEntity().getPersistentDataContainer().has(DISPLAY))return;
        if(FloodgateViewer.bedrock(event.getPlayer()))event.setCancelled(true);
    }
    @EventHandler public void load(ChunkLoadEvent event){chunks.addLast(event.getChunk());}
    @EventHandler public void unload(ChunkUnloadEvent event){
        var chunk=event.getChunk();
        chunks.remove(chunk);
        visuals.keySet().stream().filter(pos->pos.world().equals(event.getWorld().getUID())
            &&pos.x()>>4==chunk.getX()&&pos.z()>>4==chunk.getZ()).toList().forEach(this::remove);
    }
    private final java.util.Set<Block> changed=new java.util.HashSet<>();
    private void schedule(Block b){
        if(!visuals.isEmpty() && visuals.containsKey(Pos.from(b)))changed.add(b);
    }
    private void adjacent(Block b){
        for (BlockFace face:List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.WEST,BlockFace.EAST,BlockFace.UP,BlockFace.DOWN))
            schedule(b.getRelative(face));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void placedNear(BlockPlaceEvent e){adjacent(e.getBlockPlaced());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void brokenNear(org.bukkit.event.block.BlockBreakEvent e){schedule(e.getBlock());adjacent(e.getBlock());}
    @EventHandler(priority=EventPriority.MONITOR)
    public void powered(org.bukkit.event.block.BlockRedstoneEvent e){
        if(TYPES.containsKey(e.getBlock().getType())){schedule(e.getBlock());adjacent(e.getBlock());}
    }
    @EventHandler public void synchronize(com.destroystokyo.paper.event.server.ServerTickEndEvent e){
        if(changed.isEmpty())return;
        var batch=List.copyOf(changed);changed.clear();
        for(var b:batch)if(b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4) && visuals.containsKey(Pos.from(b)) && gold(b))update(b);
    }
    private void tick(){
        for(int i=0;i<2&&!chunks.isEmpty();i++){
            var chunk=chunks.removeFirst();
            if(!chunk.isLoaded())continue;
            for(var key:chunk.getPersistentDataContainer().getKeys()){
                if(!key.getNamespace().equals("dunerealms")||!key.getKey().startsWith(PREFIX))continue;
                var parts=key.getKey().substring(PREFIX.length()).split("_");
                if(parts.length!=3)continue;
                try{
                    int x=Integer.parseInt(parts[0]), y=Integer.parseInt(parts[1]), z=Integer.parseInt(parts[2]);
                    if(x>=0&&x<16&&z>=0&&z<16&&y>=chunk.getWorld().getMinHeight()&&y<chunk.getWorld().getMaxHeight())
                        ensure(chunk.getBlock(x,y,z));
                }catch(NumberFormatException ignored){}
            }
        }
        for(int i=Math.min(32,queue.size());i>0;i--){
            Pos pos=queue.removeFirst();
            if(!visuals.containsKey(pos))continue;
            var world=Bukkit.getWorld(pos.world());
            if(world==null||!world.isChunkLoaded(pos.x()>>4,pos.z()>>4)){remove(pos);continue;}
            var at=world.getBlockAt(pos.x(),pos.y(),pos.z());
            if(!gold(at)){clear(at);continue;}
            update(at);
            queue.addLast(pos);
        }
    }
    private void ensure(Block at){
        if(!gold(at))return;
        var pos=Pos.from(at);
        if(!visuals.containsKey(pos)){
            visuals.put(pos,new Visual("",List.of()));
            queue.addLast(pos);
        }
        update(at);
    }
    private void remove(Pos pos){
        Visual prior=visuals.remove(pos);
        if(prior!=null)for(var entity:prior.entities())entity.remove();
        queue.remove(pos);
    }
    private void update(Block at){
        var pos=Pos.from(at);
        var data=at.getBlockData();
        String state=data.getAsString();
        Visual prior=visuals.get(pos);
        if(state.equals(prior.state())&&prior.entities().stream().allMatch(ItemDisplay::isValid))return;
        var available=new ArrayDeque<>(prior.entities());
        var displays=new java.util.ArrayList<ItemDisplay>();
        if(at.getType()==TinOre.RAW_CARRIER){
            displays.add(display(available,at,"raw_tin_block",new Quaternionf()));
        }else if(data instanceof Door door){
            displays.add(display(available,at,door.getHalf()==Bisected.Half.TOP?"golden_door_upper":"golden_door_lower",
                panelRotation(at)));
        }else if(data instanceof TrapDoor){
            displays.add(display(available,at,"golden_trapdoor_panel",panelRotation(at)));
        }else if(data instanceof Slab slab){
            displays.add(display(available,at,"golden_slab_"+slab.getType().name().toLowerCase(java.util.Locale.ROOT),new Quaternionf()));
        }else if(data instanceof Stairs stairs){
            String shape=stairs.getShape().name().toLowerCase(java.util.Locale.ROOT);
            var rot=new Quaternionf().rotateY(yaw(stairs.getFacing()));
            if(stairs.getHalf()==Bisected.Half.TOP){
                rot.rotateZ((float)Math.PI);
                shape=shape.replace("left","tmp").replace("right","left").replace("tmp","right");
            }
            displays.add(display(available,at,"golden_stairs_"+shape,rot));
        }else if(data instanceof Wall wall){
            if(wall.isUp())displays.add(display(available,at,"golden_wall_post",new Quaternionf()));
            for(var face:List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST)){
                var h=wall.getHeight(face);
                if(h!=Wall.Height.NONE)displays.add(display(available,at,h==Wall.Height.TALL?"golden_wall_tall":"golden_wall_low",new Quaternionf().rotateY(yaw(face))));
            }
        }else if(data instanceof MultipleFacing bars){
            displays.add(display(available,at,"golden_bars_post",new Quaternionf()));
            for(var face:List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST))
                if(bars.hasFace(face))displays.add(display(available,at,"golden_bars_arm",new Quaternionf().rotateY(yaw(face))));
        }
        visuals.put(pos,new Visual(state,List.copyOf(displays)));
        available.forEach(ItemDisplay::remove);
    }
    private static Quaternionf panelRotation(Block at){
        var rotation=new Quaternionf();
        var boxes=at.getCollisionShape().getBoundingBoxes();
        if(boxes.size()!=1)return rotation;
        var panel=boxes.iterator().next();
        var center=panel.getCenter();
        if(panel.getHeight()<.5)
            return rotation.rotateX(center.getY()>.5?(float)Math.PI/2:-(float)Math.PI/2);
        if(panel.getWidthX()<.5)
            return rotation.rotateY(yaw(center.getX()>.5?BlockFace.EAST:BlockFace.WEST));
        return rotation.rotateY(yaw(center.getZ()>.5?BlockFace.SOUTH:BlockFace.NORTH));
    }
    static float yaw(BlockFace face){
        return switch(face){case EAST->-(float)Math.PI/2;case SOUTH->(float)Math.PI;case WEST->(float)Math.PI/2;default->0;};
    }
    static Transformation goldTransform(Quaternionf rotation){
        // ItemDisplayRenderer applies a local half-turn even with display mode NONE.
        // Cancel it before orienting the north-facing skin, including horizontal panels.
        return new Transformation(new Vector3f(),rotation,new Vector3f(1.002f),
            new Quaternionf().rotationY((float)Math.PI));
    }

    private static ItemDisplay display(ArrayDeque<ItemDisplay> available,Block at,String model,Quaternionf rotation){
        var skin=new ItemStack(Material.PAPER);
        skin.editMeta(meta->meta.setItemModel(new NamespacedKey("dunerealms",model.equals("raw_tin_block")?"tin/raw_tin_block":"building/"+model)));
        while (!available.isEmpty()) {
            var current=available.removeFirst();
            if (!current.isValid()) continue;
            if (!current.getItemStack().isSimilar(skin)) current.setItemStack(skin);
            current.setTransformation(goldTransform(rotation));
            return current;
        }
        Location center=at.getLocation().add(.5,.5,.5);
        return at.getWorld().spawn(center,ItemDisplay.class,entity->{
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(DISPLAY,PersistentDataType.BYTE,(byte)1);
            entity.setItemStack(skin);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setTransformation(goldTransform(rotation));
            entity.setViewRange(1);
        });
    }
}
