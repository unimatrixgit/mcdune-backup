package com.example.dunechest;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.world.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

final class Mooshroom implements Listener {
    static final NamespacedKey ID=new NamespacedKey("dunerealms","mooshroom_wood");
    static final String[] PARTS="log wood stripped_log stripped_wood planks stairs slab fence fence_gate door trapdoor sign hanging_sign pressure_plate button boat chest_boat sapling leaves".split(" ");
    private final DuneChest plugin;
    Mooshroom(DuneChest plugin){
        this.plugin=plugin;
        Bukkit.getPluginManager().registerEvents(this,plugin);
        recipes();
    }
    static Material material(String part){
        return Material.valueOf(part.startsWith("stripped_")?"STRIPPED_BIRCH_"+part.substring(9).toUpperCase(Locale.ROOT):"BIRCH_"+part.toUpperCase(Locale.ROOT));
    }
    static ItemStack item(String part){
        var stack=new ItemStack(material(part));
        stack.editMeta(m->{
            m.setItemModel(new NamespacedKey("dunerealms","mooshroom/"+part));
            m.setItemName("Mooshroom "+part.replace('_',' '));
            m.getPersistentDataContainer().set(ID,PersistentDataType.STRING,part);
        });
        return stack;
    }
    static String part(ItemStack item){
        if(item==null||!item.hasItemMeta())return null;
        return item.getItemMeta().getPersistentDataContainer().get(ID,PersistentDataType.STRING);
    }
    static NamespacedKey key(Block b){
        return new NamespacedKey("dunerealms","myco_"+(b.getX()&15)+"_"+b.getY()+"_"+(b.getZ()&15));
    }
    static boolean matches(Block b,String kind){
        return b.getType()==material(kind) || kind.equals("sign") && b.getType()==Material.BIRCH_WALL_SIGN
            || kind.equals("hanging_sign") && b.getType()==Material.BIRCH_WALL_HANGING_SIGN;
    }
    static String part(Block b){
        String value=b.getChunk().getPersistentDataContainer().get(key(b),PersistentDataType.STRING);
        return value!=null && matches(b,value)?value:null;
    }
    static void clear(Block b){
        var p=b.getChunk().getPersistentDataContainer();
        if(!p.has(key(b)))return;
        p.remove(key(b));
        for(var e:b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.35,.35,.35))
            if(e instanceof ItemDisplay && e.getPersistentDataContainer().has(ID))e.remove();
    }
    // Keep the existing entity IDs so clients receive metadata, never a despawn gap.
    private static ArrayDeque<ItemDisplay> existing(Block b){
        var pool=new ArrayDeque<ItemDisplay>();
        for(Entity e:b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.3,.3,.3))
            if(e instanceof ItemDisplay d && d.isValid() && d.getPersistentDataContainer().has(ID)) pool.add(d);
        return pool;
    }
    private static void paint(Block b, ArrayDeque<ItemDisplay> pool, java.util.function.Consumer<ItemDisplay> configure){
        if(pool.isEmpty()) b.getWorld().spawn(b.getLocation().add(.5,.5,.5),ItemDisplay.class,configure);
        else {
            var d=pool.removeFirst();
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),
                new org.joml.Vector3f(1f),new org.joml.Quaternionf()));
            d.setBillboard(Display.Billboard.FIXED);
            configure.accept(d);
        }
    }
    private static void timber(Block b, String entry, ArrayDeque<ItemDisplay> pool, double x,double y,double z,double w,double h,double depth,double yaw) {
        var plank=item("planks");
        paint(b,pool,d->{
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(plank);
            d.getPersistentDataContainer().set(ID,PersistentDataType.STRING,entry);
            var tr=d.getTransformation();
            var rot=tr.getLeftRotation().rotationY((float)yaw);
            tr.getTranslation().set((float)(x/16-.5),(float)(y/16-.5),(float)(z/16-.5)).rotate(rot);
            tr.getScale().set((float)(w/16+.004),(float)(h/16+.004),(float)(depth/16+.004));
            d.setTransformation(tr);
        });
    }

    private static boolean framing(Block b,String entry,ArrayDeque<ItemDisplay> pool){
        var state=b.getBlockData();
        if(state instanceof org.bukkit.block.data.type.Door door){
            var box=b.getBoundingBox();
            boolean alongX=box.getWidthX()>box.getWidthZ();
            var center=box.getCenter();
            double x=(center.getX()-b.getX())*16,z=(center.getZ()-b.getZ())*16;
            timber(b,entry,pool,x,8,z,alongX?16:3,16,alongX?3:16,0);
            for(int offset:new int[]{-7,7}){
                timber(b,entry,pool,x+(alongX?offset:0),8,z+(alongX?0:offset),alongX?2:3.5,16,alongX?3.5:2,0);
                timber(b,entry,pool,x,8+offset,z,alongX?12:3.5,2,alongX?3.5:12,0);
            }
        }else if(state instanceof org.bukkit.block.data.type.Fence fence){
            timber(b,entry,pool,8,8,8,4,16,4,0);
            for(var face:fence.getFaces())for(double height:new double[]{7.5,13.5})
                timber(b,entry,pool,8,height,13,2,3,6,Math.atan2(face.getModX(),face.getModZ()));
        }else if(state instanceof org.bukkit.block.data.type.Gate gate){
            double angle=Math.atan2(gate.getFacing().getModX(),gate.getFacing().getModZ());
            double dy=gate.isInWall()?-3:0;
            for(int side:new int[]{-1,1}){
                timber(b,entry,pool,8+7*side,10+dy,8,2,12,4,angle);
                if(gate.isOpen()){
                    timber(b,entry,pool,8+7*side,9+dy,15,2,6,2,angle);
                    for(double y:new double[]{7.5,13.5})timber(b,entry,pool,8+7*side,y+dy,13,2,3,6,angle);
                }else{
                    timber(b,entry,pool,8+side,10+dy,8,2,4,2,angle);
                    for(double y:new double[]{7.5,13.5})timber(b,entry,pool,8+3*side,y+dy,8,6,3,2,angle);
                }
            }
        }else if(state instanceof org.bukkit.block.data.type.Sign sign){
            var face=sign.getRotation();
            double angle=-Math.toRadians(new Location(null,0,0,0).setDirection(face.getDirection()).getYaw());
            timber(b,entry,pool,8,10.6667,8,16,8,1.33333,angle);
            timber(b,entry,pool,8,3.3333,8,1.33333,6.6667,1.33333,angle);
        }else if(state instanceof org.bukkit.block.data.type.WallSign sign){
            var face=sign.getFacing();
            timber(b,entry,pool,8,9.3333,.66667,16,8,1.33333,Math.atan2(face.getModX(),face.getModZ()));
        }else return false;

        return true;
    }

    private static void drawWood(Block b,String entry, ArrayDeque<ItemDisplay> pool){
        String model="mooshroom/"+entry;
        if(framing(b,entry,pool))return;
        if(model.endsWith("sign"))return; // Preserve native editable text on both faces.
        boolean cube=Set.of("mooshroom/log","mooshroom/wood","mooshroom/stripped_log",
            "mooshroom/stripped_wood","mooshroom/planks","mooshroom/leaves").contains(model);
        boolean plant=model.equals("mooshroom/sapling");
        ItemStack skin=item(cube||plant?entry:"planks");
        var boxes=new ArrayList<>(b.getCollisionShape().getBoundingBoxes());
        if(plant || boxes.isEmpty() || b.getType()==Material.BIRCH_PRESSURE_PLATE || b.getType()==Material.BIRCH_BUTTON){
            var bounds=b.getBoundingBox();
            boxes.clear();
            boxes.add(bounds.shift(-b.getX(),-b.getY(),-b.getZ()));
        }
        for(var box:boxes){
            var mid=box.getCenter();
            float height=(float)(Math.min(1,box.getMaxY())-box.getMinY());
            if(height<=0 || box.getWidthX()<=0 || box.getWidthZ()<=0)continue;
            paint(b,pool,d->{
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setItemStack(skin);
                d.getPersistentDataContainer().set(ID,PersistentDataType.STRING,entry);
                var tr=d.getTransformation();
                tr.getTranslation().set((float)mid.getX()-.5f,(float)box.getMinY()+height/2-.5f,(float)mid.getZ()-.5f);
                tr.getScale().set((float)box.getWidthX()+.004f,height+.004f,(float)box.getWidthZ()+.004f);
                if(plant){tr.getScale().set(1);d.setBillboard(Display.Billboard.VERTICAL);}
                if(b.getBlockData() instanceof org.bukkit.block.data.Orientable log){
                    if(log.getAxis()==Axis.X)tr.getLeftRotation().rotateZ(1.5707964f);
                    if(log.getAxis()==Axis.Z)tr.getLeftRotation().rotateX(1.5707964f);
                }
                d.setTransformation(tr);
                d.setBrightness(new Display.Brightness(12,15));
            });
        }

    }
    static void mark(Block b,String part){
        b.getChunk().getPersistentDataContainer().set(key(b),PersistentDataType.STRING,part);
        var pool=existing(b);
        try {drawWood(b,part,pool);} finally {pool.forEach(Entity::remove);}
    }
    private final Set<Block> pending=new LinkedHashSet<>();
    private final List<Runnable> placements=new ArrayList<>();
    private void near(Block b){
        pending.add(b);
        for(BlockFace face:List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.WEST,BlockFace.EAST,BlockFace.UP,BlockFace.DOWN))
            pending.add(b.getRelative(face));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void click(org.bukkit.event.player.PlayerInteractEvent e){
        if(e.getAction()==Action.RIGHT_CLICK_BLOCK && e.getClickedBlock()!=null && part(e.getClickedBlock())!=null)near(e.getClickedBlock());
    }
    @EventHandler public void power(BlockRedstoneEvent e){
        if(e.getBlock().getType().name().startsWith("BIRCH_"))near(e.getBlock());
    }
    @EventHandler public void loaded(org.bukkit.event.world.EntitiesLoadEvent e){
        for(Entity ent:e.getEntities())if(ent instanceof ItemDisplay && ent.getPersistentDataContainer().has(ID))
            pending.add(ent.getLocation().getBlock());
    }
    @EventHandler public void renderEnd(com.destroystokyo.paper.event.server.ServerTickEndEvent e){
        if(!placements.isEmpty()){
            var actions=List.copyOf(placements);placements.clear();actions.forEach(Runnable::run);
        }
        if(pending.isEmpty())return;
        var batch=List.copyOf(pending);pending.clear();
        for(Block b:batch){
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4))continue;
            if(b.getY()<b.getWorld().getMinHeight()||b.getY()>=b.getWorld().getMaxHeight())continue;
            if(!b.getType().name().contains("BIRCH_")){clear(b);continue;}
            String kind=part(b);
            if(kind!=null && !kind.equals("leaves") && !kind.endsWith("log") && !kind.endsWith("wood"))mark(b,kind);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void place(BlockPlaceEvent event){
        var b=event.getBlockPlaced();
        near(b);
        String kind=part(event.getItemInHand());
        if(kind==null){clear(b);return;}
        placements.add(()->{
            if(!event.isCancelled() && event.canBuild() && b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)
                && matches(b,kind) && !kind.endsWith("boat")){
                mark(b,kind);
                pending.remove(b);
                if(kind.equals("door") && b.getRelative(BlockFace.UP).getType()==Material.BIRCH_DOOR)
                    mark(b.getRelative(BlockFace.UP),kind);
            }
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent event){
        Block b=event.getBlock();
        near(b);
        String kind=part(b);
        if(kind==null)return;
        boolean drop=event.isDropItems()&&event.getPlayer().getGameMode()!=GameMode.CREATIVE;
        boolean shears=event.getPlayer().getInventory().getItemInMainHand().getType()==Material.SHEARS;
        if(drop)event.setDropItems(false);
        Bukkit.getScheduler().runTask(plugin,()->{
            if(event.isCancelled()||!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||matches(b,kind))return;
            clear(b);
            if(!drop)return;
            if(kind.equals("leaves")&&!shears){
                if(ThreadLocalRandom.current().nextInt(10)==0)b.getWorld().dropItemNaturally(b.getLocation(),item("sapling"));
            }else b.getWorld().dropItemNaturally(b.getLocation(),item(kind));
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void decay(LeavesDecayEvent event){
        Block b=event.getBlock();
        if(!"leaves".equals(part(b)))return;
        event.setCancelled(true);clear(b);b.setType(Material.AIR);
        if(ThreadLocalRandom.current().nextInt(10)==0)b.getWorld().dropItemNaturally(b.getLocation(),item("sapling"));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void lostSupport(BlockDropItemEvent e){
        Block b=e.getBlock();
        var key=key(b);
        var stored=b.getChunk().getPersistentDataContainer().get(key,PersistentDataType.STRING);
        if(stored==null||material(stored)!=e.getBlockState().getType())return;
        for(var drop:e.getItems())if(drop.getItemStack().getType()==material(stored))
            drop.setItemStack(item(stored).asQuantity(drop.getItemStack().getAmount()));
        clear(b);
    }
    @EventHandler(ignoreCancelled=true)
    public void extend(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(b->part(b)!=null))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void retract(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(b->part(b)!=null))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void burn(BlockBurnEvent e){if(part(e.getBlock())!=null)e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void blast(org.bukkit.event.entity.EntityExplodeEvent e){e.blockList().removeIf(b->part(b)!=null);}
    @EventHandler(ignoreCancelled=true)
    public void blast(BlockExplodeEvent e){e.blockList().removeIf(b->part(b)!=null);}

    // Compact caps with a cream-spotted skirt. Never extend beyond leaf support.
    record Cell(int x,int y,int z,int distance){}
    static Collection<Cell> tree(int height, boolean tall){
        Map<List<Integer>,Cell> shape=new LinkedHashMap<>();
        int w=tall?2:1;
        for(int x=0;x<w;x++)for(int z=0;z<w;z++)for(int y=0;y<height-1;y++)
            shape.put(List.of(x,y,z),new Cell(x,y,z,0));
        for(int tier=0;tier<(tall?3:2);tier++){
            int y=height-1-tier*(tall?5:3);
            int radius=tier==0?(tall?3:2):2;
            for(int x=-radius;x<w+radius;x++)for(int z=-radius;z<w+radius;z++){
                int dx=Math.max(-x,x-w+1),dz=Math.max(-z,z-w+1);
                if(dx*dx+dz*dz>radius*radius+1)continue;
                if(tier>0 && (tier==1?x>=0:x<w))continue;
                int h=y-(dx+dz>=radius?1:0);
                shape.putIfAbsent(List.of(x,h,z),new Cell(x,h,z,Math.max(1,dx+dz+(h==height-1?1:0))));
            }
        }
        return shape.values();
    }
    static boolean grow(StructureGrowEvent e){
        Block origin=e.getLocation().getBlock();
        Block base=GiantTrees.square(origin,Material.BIRCH_SAPLING);
        boolean tall=base!=null;
        if(tall)for(int x=0;x<2;x++)for(int z=0;z<2;z++)
            if(!"sapling".equals(part(base.getRelative(x,0,z))))tall=false;
        if(!tall)base=origin;
        int height=tall?ThreadLocalRandom.current().nextInt(20,29):ThreadLocalRandom.current().nextInt(7,11);
        var proposed=new ArrayList<BlockState>();
        if(base.getY()+height>base.getWorld().getMaxHeight()){e.setCancelled(true);return false;}
        for(var cell:tree(height,tall)){
            var b=base.getRelative(cell.x(),cell.y(),cell.z());
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||
                (cell.y()==0?!"sapling".equals(part(b)):!b.getType().isAir())){
                e.setCancelled(true);return false;
            }
            var state=b.getState();
            if(cell.distance()==0)state.setType(Material.BIRCH_LOG);
            else{
                var leaf=(Leaves)Material.BIRCH_LEAVES.createBlockData();
                leaf.setDistance(cell.distance());leaf.setPersistent(false);
                state.setBlockData(leaf);
            }
            proposed.add(state);
        }
        e.getBlocks().clear();e.getBlocks().addAll(proposed);return true;
    }
    static void finish(List<Block> blocks){
        for(Block b:blocks){
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4))continue;
            if(b.getType()==Material.BIRCH_LOG)mark(b,"log");
            if(b.getType()==Material.BIRCH_LEAVES)mark(b,"leaves");
        }
    }
    @EventHandler(ignoreCancelled=true)
    public void island(ChunkLoadEvent e){
        if(!e.isNewChunk()||!Set.of("sigma_draconis_iv","kaitain").contains(e.getWorld().getName()))return;
        int x=e.getChunk().getX(),z=e.getChunk().getZ();
        if(new Random(e.getWorld().getSeed()^341873128712L*x^132897987541L*z).nextInt(5)!=0)return;
        World world=e.getWorld();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!world.isChunkLoaded(x,z))return;
            var ground=world.getHighestBlockAt(x*16+8,z*16+8);
            var b=ground.getRelative(BlockFace.UP);
            if(!ground.getBiome().getKey().getKey().equals("mushroom_fields")||ground.getType()!=Material.MYCELIUM||!b.getType().isAir())return;
            b.setType(Material.BIRCH_SAPLING,false);
            mark(b,"sapling");
        });
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void strip(org.bukkit.event.player.PlayerInteractEvent e){
        Block b=e.getClickedBlock();
        if(b==null||e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getItem()==null||!e.getItem().getType().name().endsWith("_AXE"))return;
        String old=part(b);
        if(!"log".equals(old)&&!"wood".equals(old))return;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(b.getType()==material("stripped_"+old))mark(b,"stripped_"+old);
        });
    }
    void recipes(){
        recipe("planks",4,"L");
        recipe("wood",3,"LL","LL");
        recipe("stripped_wood",3,"SS","SS");
        recipe("stairs",4,"P  ","PP ","PPP");
        recipe("slab",6,"PPP");
        recipe("fence",3,"PIP","PIP");
        recipe("fence_gate",1,"IPI","IPI");
        recipe("door",3,"PP","PP","PP");
        recipe("trapdoor",2,"PPP","PPP");
        recipe("sign",3,"PPP","PPP"," I ");
        recipe("hanging_sign",6,"C C","SSS","SSS");
        recipe("pressure_plate",1,"PP");
        recipe("button",1,"P");
        recipe("boat",1,"P P","PPP");
        recipe("chest_boat",1,"B","H");
    }
    void recipe(String result,int amount,String... shape){
        var r=new ShapedRecipe(new NamespacedKey("dunerealms","mooshroom_"+result),item(result).asQuantity(amount));
        r.shape(shape);
        for(char symbol:String.join("",shape).chars().distinct().mapToObj(ch->(char)ch).toList()){
            if(symbol==' ')continue;
            switch(symbol){
                case 'I' -> r.setIngredient(symbol,Material.STICK);
                case 'H' -> r.setIngredient(symbol,Material.CHEST);
                case 'C' -> r.setIngredient(symbol,Material.getMaterial("IRON_CHAIN")!=null?Material.valueOf("IRON_CHAIN"):Material.valueOf("CHAIN"));
                default -> r.setIngredient(symbol,new RecipeChoice.ExactChoice(item(switch(symbol){
                    case 'S' -> "stripped_log";
                    case 'L' -> "log";
                    case 'B' -> "boat";
                    default -> "planks";
                })));
            }
        }
        Bukkit.addRecipe(r);
    }
}
