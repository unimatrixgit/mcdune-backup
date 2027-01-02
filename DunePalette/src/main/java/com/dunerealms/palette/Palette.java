package com.dunerealms.palette;

import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class Palette extends JavaPlugin implements Listener {
    static final List<String> TABS = List.of("All","Blocks","Crops","Plants","Materials","Freight","Kitchen","Gear","Extras");
    private static final Material[] ICON = {Material.NETHER_STAR,Material.BLAST_FURNACE,Material.WHEAT,
        Material.OAK_SAPLING,Material.BRICKS,Material.BARREL,Material.CAKE,Material.DIAMOND_CHESTPLATE,Material.AMETHYST_SHARD};
    private final Map<String,Entry> catalog = new LinkedHashMap<>();
    private NamespacedKey tag;
    record Entry(String group,String label,String model,String kind) {
        String id(){return model+"@"+kind;}
        boolean matches(String tab,String search){
            return (tab.equals("All") || group.equals(tab)) &&
                (label+" "+model.replace('_',' ')).toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT).replace('_',' '));
        }
    }
    static int lastPage(int size){return Math.max(0,(size-1)/36);}
    static boolean allowed(String world,GameMode mode,boolean permission){
        return "lobby_arrakis".equals(world) && mode==GameMode.CREATIVE && permission;
    }
    boolean builder(Player p){
        return allowed(p.getWorld().getName(),p.getGameMode(),p.hasPermission("dune.buildtransfer"));
    }
    @Override public void onEnable(){
        tag=new NamespacedKey(this,"sample");
        hullKey=new NamespacedKey(this,"mooshroom_hull");
        try(var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(getResource("palette.tsv")),StandardCharsets.UTF_8))){
            for(String line:in.lines().toList()){
                String[] row=line.split("\\t");
                Entry e=new Entry(row[0],row[1],row[2],row[3]);
                if(e.kind.equals("native")){
                    Material m=Material.matchMaterial(e.model);
                    if(m==null || !m.isBlock() || !m.isItem() || m.isAir() || m.name().contains("COMMAND_BLOCK"))continue;
                }
                if(e.kind.startsWith("tripwire"))Bukkit.createBlockData("minecraft:"+e.kind);
                catalog.put(e.id(),e);
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getScheduler().runTaskTimer(this,this::refreshWood,10,5);
        Bukkit.getScheduler().runTaskTimer(this,this::moveHulls,1,1);
        getCommand("buildblocks").setExecutor((sender,cmd,label,args)->{
            if(sender instanceof Player p && builder(p))open(p,"All",String.join(" ",args),0);
            else sender.sendMessage("Enter the Guild build world in Creative first.");
            return true;
        });
        getLogger().info("Guild palette ready with "+catalog.size()+" entries.");
    }
    // DuneBuilder restricts commands at HIGHEST. Handle this exact shortcut only.
    @EventHandler(priority=EventPriority.LOW,ignoreCancelled=true)
    public void command(PlayerCommandPreprocessEvent e){
        String[] parts=e.getMessage().split(" ",2);
        if(!parts[0].equalsIgnoreCase("/buildblocks") || !builder(e.getPlayer()))return;
        e.setCancelled(true);
        open(e.getPlayer(),"All",parts.length==2?parts[1].trim():"",0);
    }
    @EventHandler(ignoreCancelled=true)
    public void swap(PlayerSwapHandItemsEvent e){
        Player p=e.getPlayer();
        if(!builder(p)||!p.isSneaking())return;
        e.setCancelled(true);
        open(p,"All","",0);
    }
    private static ItemStack named(Material material,String text,NamedTextColor color){
        ItemStack stack=new ItemStack(material);
        stack.editMeta(m->m.displayName(Component.text(text,color)));
        return stack;
    }
    static Material wood(String model){
        if(!model.startsWith("mooshroom/"))return null;
        String suffix=model.substring("mooshroom/".length()).toUpperCase(Locale.ROOT);
        return Material.valueOf(suffix.startsWith("STRIPPED_")?"STRIPPED_BIRCH_"+suffix.substring(9):"BIRCH_"+suffix);
    }

    private final Map<Block,String> skins=new LinkedHashMap<>();
    private boolean matches(Block b,Entry entry){
        Material expected=wood(entry.model);
        return expected!=null && (b.getType()==expected ||
            expected==Material.BIRCH_SIGN && b.getType()==Material.BIRCH_WALL_SIGN ||
            expected==Material.BIRCH_HANGING_SIGN && b.getType()==Material.BIRCH_WALL_HANGING_SIGN);
    }
    private boolean woodDirty;
    @EventHandler public void woodInput(org.bukkit.event.player.PlayerInteractEvent event){
        if(event.getClickedBlock()!=null && skins.containsKey(event.getClickedBlock()))woodDirty=true;
    }
    private final List<Runnable> pendingSkins=new ArrayList<>();
    @EventHandler public void renderEnd(com.destroystokyo.paper.event.server.ServerTickEndEvent e) {
        if(woodDirty){woodDirty=false;refreshWood();}
        if(pendingSkins.isEmpty())return;
        var batch=List.copyOf(pendingSkins);pendingSkins.clear();batch.forEach(Runnable::run);
    }
    private void refreshWood(){
        var repaint=new LinkedHashMap<Block,Entry>();
        for(var it=skins.entrySet().iterator();it.hasNext();){
            var row=it.next();
            Block b=row.getKey();
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)){it.remove();continue;}
            if(b.getBlockData().getAsString().equals(row.getValue()))continue;
            it.remove();
            for(Entity e:b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.3,.3,.3)){
                if(!(e instanceof ItemDisplay display))continue;
                String id=e.getPersistentDataContainer().get(tag,PersistentDataType.STRING);
                if(id==null || !id.startsWith("mooshroom/"))continue;
                Entry entry=catalog.get(id);
                if(entry!=null && matches(b,entry)) repaint.put(b,entry);
                else clear(b);
                break;
            }
        }
        repaint.forEach(this::skinWood);
    }

    // Native collision boxes for fences and gates extend to 1.5 blocks and fill the rail gaps.
    // Draw the visible timbers separately, retaining the native interaction and pathfinding.
    // Keep the existing entity IDs so clients receive metadata, never a despawn gap.
    private ArrayDeque<ItemDisplay> existing(Block b){
        var pool=new ArrayDeque<ItemDisplay>();
        for(Entity e:b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.3,.3,.3))
            if(e instanceof ItemDisplay d && d.isValid() && d.getPersistentDataContainer().has(tag)) pool.add(d);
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
    private void timber(Block b, Entry entry, ArrayDeque<ItemDisplay> pool, double x,double y,double z,double w,double h,double depth,double yaw) {
        var plank=sample(catalog.get("mooshroom/planks@display"));
        paint(b,pool,d->{
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(plank);
            d.getPersistentDataContainer().set(tag,PersistentDataType.STRING,entry.id());
            var tr=d.getTransformation();
            var rot=tr.getLeftRotation().rotationY((float)yaw);
            tr.getTranslation().set((float)(x/16-.5),(float)(y/16-.5),(float)(z/16-.5)).rotate(rot);
            tr.getScale().set((float)(w/16+.004),(float)(h/16+.004),(float)(depth/16+.004));
            d.setTransformation(tr);
        });
    }

    private boolean framing(Block b,Entry entry,ArrayDeque<ItemDisplay> pool){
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
        skins.put(b,state.getAsString());
        return true;
    }

    private final Map<Boat,ItemDisplay> hulls=new HashMap<>();
    private NamespacedKey hullKey;
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void boatPlaced(org.bukkit.event.entity.EntityPlaceEvent event){
        if(!(event.getEntity() instanceof Boat boat)||event.getPlayer()==null||event.getHand()==null
            ||!builder(event.getPlayer()))return;
        Entry e=sampleOf(event.getPlayer().getInventory().getItem(event.getHand()));
        if(e==null||!Set.of("mooshroom/boat","mooshroom/chest_boat").contains(e.model))return;
        boat.getPersistentDataContainer().set(hullKey,PersistentDataType.BYTE,(byte)1);
        Bukkit.getScheduler().runTask(this,()->trackBoat(boat));
    }
    private void trackBoat(Boat boat){
        if(!boat.isValid()||hulls.containsKey(boat)||!boat.getPersistentDataContainer().has(hullKey))return;
        var hull=boat.getWorld().spawn(boat.getLocation(),ItemDisplay.class,d->{
            d.setPersistent(false);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(sample(catalog.get("mooshroom/boat@display")));
            var tr=d.getTransformation();
            tr.getScale().set(1.79f,1.62f,1.71f);
            tr.getTranslation().set(0,.66f,0);
            tr.getLeftRotation().rotationY((float)Math.PI/2);
            d.setTransformation(tr);
            d.setTeleportDuration(1);
        });
        hulls.put(boat,hull);
    }
    private void moveHulls(){
        hulls.entrySet().removeIf(pair->{
            var b=pair.getKey();var d=pair.getValue();
            if(!b.isValid()||!d.isValid()||b.getWorld()!=d.getWorld()){
                d.remove();return true;
            }
            var at=b.getLocation();at.setPitch(0);
            if(!at.equals(d.getLocation()))d.teleport(at);
            return false;
        });
    }
    @Override public void onDisable(){hulls.values().forEach(Entity::remove);hulls.clear();}

    private void skinWood(Block b,Entry entry){
        if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||!matches(b,entry))return;
        var pool=existing(b);
        try { drawWood(b,entry,pool); } finally {pool.forEach(Entity::remove);}
    }
    private void drawWood(Block b,Entry entry, ArrayDeque<ItemDisplay> pool){
        String model=entry.model;
        if(framing(b,entry,pool))return;
        if(model.endsWith("sign"))return; // Preserve native editable text on both faces.
        boolean cube=Set.of("mooshroom/log","mooshroom/wood","mooshroom/stripped_log",
            "mooshroom/stripped_wood","mooshroom/planks","mooshroom/leaves").contains(model);
        boolean plant=model.equals("mooshroom/sapling");
        ItemStack skin=sample(cube||plant?entry:catalog.get("mooshroom/planks@display"));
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
                d.getPersistentDataContainer().set(tag,PersistentDataType.STRING,entry.id());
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
        skins.put(b,b.getBlockData().getAsString());
    }
    private ItemStack sample(Entry e){
        if(e.kind.equals("native"))return new ItemStack(Objects.requireNonNull(Material.matchMaterial(e.model)));
        Material base=e.kind.equals("display")?Material.BARRIER:e.kind.equals("item")?Material.PAPER:Material.STRUCTURE_VOID;
        if(e.model.equals("tin/tin_ore"))base=Material.INFESTED_DEEPSLATE;
        if(e.model.startsWith("mooshroom/"))base=wood(e.model);
        if(e.kind.equals("gold"))base=switch(e.model.substring("building/golden_".length())){
            case "door" -> Material.IRON_DOOR;
            case "bars" -> Material.IRON_BARS;
            case "trapdoor" -> Material.IRON_TRAPDOOR;
            case "stairs" -> Material.STONE_BRICK_STAIRS;
            case "wall" -> Material.STONE_BRICK_WALL;
            case "slab" -> Material.STONE_BRICK_SLAB;
            default -> throw new IllegalArgumentException(e.model);
        };
        ItemStack stack=named(base,e.label,NamedTextColor.AQUA);
        stack.editMeta(m->{
            m.setItemModel(e.model.startsWith("minecraft:")?NamespacedKey.fromString(e.model):new NamespacedKey("dunerealms",e.model));
            if(e.kind.equals("gold"))m.getPersistentDataContainer().set(new NamespacedKey("dunerealms","gold_building_item"),
                PersistentDataType.STRING,e.model.substring("building/".length()));
            m.getPersistentDataContainer().set(tag,PersistentDataType.STRING,e.id());
        });
        return stack;
    }
    private Entry sampleOf(ItemStack item){
        if(item==null||!item.hasItemMeta())return null;
        return catalog.get(item.getItemMeta().getPersistentDataContainer().get(tag,PersistentDataType.STRING));
    }
    private static final class Page implements InventoryHolder {
        final UUID viewer;
        final String tab,search;
        final int index;
        final List<Entry> results;
        final Inventory inventory;
        Page(Player p,String tab,String search,int index,List<Entry> results){
            this.viewer=p.getUniqueId();this.tab=tab;this.search=search;this.index=index;this.results=results;
            inventory=Bukkit.createInventory(this,54,Component.text("Guild | "+tab+" "+(index+1)+"/"+(lastPage(results.size())+1)));
        }
        public Inventory getInventory(){return inventory;}
    }
    private void open(Player p,String tab,String search,int index){
        if(!builder(p)||!p.isOnline())return;
        List<Entry> results=catalog.values().stream().filter(e->e.matches(tab,search)).toList();
        index=Math.clamp(index,0,lastPage(results.size()));
        Page page=new Page(p,tab,search,index,results);
        Inventory inv=page.inventory;
        for(int i=0;i<TABS.size();i++)inv.setItem(i,named(ICON[i],TABS.get(i),tab.equals(TABS.get(i))?NamedTextColor.GREEN:NamedTextColor.GOLD));
        for(int i=0;i<36 && index*36+i<results.size();i++)inv.setItem(9+i,sample(results.get(index*36+i)));
        if(results.isEmpty())inv.setItem(22,named(Material.BARRIER,"No matches. Click All to reset.",NamedTextColor.RED));
        if(index>0)inv.setItem(45,named(Material.ARROW,"Previous",NamedTextColor.YELLOW));
        inv.setItem(48,named(Material.SPYGLASS,"Search with /buildblocks <name>",NamedTextColor.AQUA));
        inv.setItem(49,named(Material.BOOK,"Click for one, Shift-click for a stack",NamedTextColor.WHITE));
        inv.setItem(50,named(Material.OAK_DOOR,"Close",NamedTextColor.RED));
        if(index<lastPage(results.size()))inv.setItem(53,named(Material.ARROW,"Next",NamedTextColor.YELLOW));
        p.openInventory(inv);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Page page))return;
        boolean denied=e.isCancelled();
        e.setCancelled(true);
        if(denied || !(e.getWhoClicked() instanceof Player p) || !builder(p) || !page.viewer.equals(p.getUniqueId()))return;
        int s=e.getRawSlot();
        if(s<0||s>=54||!(e.isLeftClick()||e.isRightClick()||e.getClick()==ClickType.MIDDLE))return;
        if(s>=9 && s<45){
            int i=page.index*36+s-9;
            if(i>=page.results.size())return;
            ItemStack item=sample(page.results.get(i));
            if(e.isShiftClick()||e.getClick()==ClickType.MIDDLE)item.setAmount(item.getMaxStackSize());
            if(!p.getInventory().addItem(item).isEmpty())p.sendMessage("Inventory full. No items dropped.");
            return;
        }
        Bukkit.getScheduler().runTask(this,()->{
            if(!builder(p)||p.getOpenInventory().getTopInventory().getHolder()!=page)return;
            if(s<9)open(p,TABS.get(s),"",0);
            else if(s==50)p.closeInventory();
            else if(s==45||s==53)open(p,page.tab,page.search,page.index+(s==45?-1:1));
        });
    }
    @EventHandler public void drag(InventoryDragEvent e){
        if(e.getView().getTopInventory().getHolder() instanceof Page)e.setCancelled(true);
    }
    @EventHandler public void change(PlayerChangedWorldEvent e){
        Player p=e.getPlayer();
        if(p.getOpenInventory().getTopInventory().getHolder() instanceof Page)p.closeInventory();
    }
    @EventHandler(ignoreCancelled=true) public void drop(PlayerDropItemEvent e){
        if(sampleOf(e.getItemDrop().getItemStack())!=null)e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void place(BlockPlaceEvent event){
        Entry entry=sampleOf(event.getItemInHand());
        if(entry==null)return;
        if(!builder(event.getPlayer())||!event.canBuild()){event.setCancelled(true);return;}
        if(entry.model.equals("tin/tin_ore")){
            var tin=event.getBlockPlaced();
            if(tin.getType()!=Material.INFESTED_DEEPSLATE){event.setCancelled(true);return;}
            var state=(org.bukkit.block.data.Orientable)tin.getBlockData();
            state.setAxis(org.bukkit.Axis.X);
            tin.setBlockData(state,false);
            return;
        }
        if(entry.kind.equals("gold"))return; // GoldenBuilding handles native placement
        Block b=event.getBlockPlaced();
        if(entry.model.startsWith("mooshroom/")){
            if(!matches(b,entry)){event.setCancelled(true);return;}
            pendingSkins.add(()->{
                if(event.isCancelled()||!event.canBuild())return;
                skinWood(b,entry);
                if(entry.model.equals("mooshroom/door"))skinWood(b.getRelative(0,1,0),entry);
            });
            return;
        }
        Material carrier=b.getType();
        if(carrier!=Material.BARRIER && carrier!=Material.STRUCTURE_VOID){event.setCancelled(true);return;}
        float yaw=Math.round(event.getPlayer().getYaw()/90f)*90f;
        pendingSkins.add(()->{
            if(event.isCancelled()||!event.canBuild()||!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)||b.getType()!=carrier)return;
            if(entry.kind.startsWith("tripwire")){
                b.setBlockData(Bukkit.createBlockData("minecraft:"+entry.kind),false);
                for(var viewer:b.getChunk().getPlayersSeeingChunk())viewer.sendBlockChange(b.getLocation(),b.getBlockData());
            }else if(entry.kind.equals("display")){
                clear(b);
                b.getWorld().spawn(b.getLocation().add(.5,.5,.5),ItemDisplay.class,d->{
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                    d.setItemStack(sample(entry));
                    d.setRotation(yaw,0);
                    d.setBrightness(new Display.Brightness(15,15));
                    d.getPersistentDataContainer().set(tag,PersistentDataType.STRING,entry.id());
                });
            }
        });
    }
    private void clear(Block b){
        for(Entity e:b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.3,.3,.3))
            if(e instanceof ItemDisplay && e.getPersistentDataContainer().has(tag))e.remove();
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent e){
        Block b=e.getBlock();
        if(b.getType()==Material.BARRIER && b.getWorld().getName().equals("lobby_arrakis"))
            Bukkit.getScheduler().runTask(this,()->{if(b.getType()!=Material.BARRIER)clear(b);});
    }
    @EventHandler public void loaded(EntitiesLoadEvent event){
        if(!event.getWorld().getName().equals("lobby_arrakis"))return;
        for(Entity e:event.getEntities())if(e instanceof Boat boat && boat.getPersistentDataContainer().has(hullKey))
            Bukkit.getScheduler().runTask(this,()->trackBoat(boat));
        for(Entity e:event.getEntities())if(e instanceof ItemDisplay && e.getPersistentDataContainer().has(tag))
            Bukkit.getScheduler().runTask(this,()->{
                if(!e.isValid())return;
                Block b=e.getLocation().getBlock();
                if(b.getType()==Material.BARRIER)return;
                Entry entry=catalog.get(e.getPersistentDataContainer().get(tag,PersistentDataType.STRING));
                if(entry!=null && matches(b,entry))skins.putIfAbsent(b,"");
                else e.remove();
            });
    }
}
