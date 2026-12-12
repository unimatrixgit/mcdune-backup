package com.example.dunerealms;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Tripwire;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Undo journal for the one synchronous native harvest in flight on a backend. */
final class IxianFarmJournal {
    private static final NamespacedKey MARKER=new NamespacedKey("dunerealms","ixian_harvest_save");
    private static final NamespacedKey FUEL=new NamespacedKey("dunerealms","ixian_farm_fuel_remainder");
    private static final int VERSION=2, MAX_BYTES=32*1024*1024;
    private enum Part { CROP, DOCK, CHEST }
    private record Pos(int x,int y,int z) {
        static Pos at(Block b){return new Pos(b.getX(),b.getY(),b.getZ());}
        Block block(World w){return w.getBlockAt(x,y,z);}
        boolean loaded(World w){return w.isChunkLoaded(x>>4,z>>4);}
    }
    private record Snapshot(Part part,Pos position,String state,String afterState,int fuel,int afterFuel,
                            ItemStack[] contents,ItemStack[] afterContents) {
        static Snapshot crop(Block b,String after){
            return new Snapshot(Part.CROP,Pos.at(b),b.getBlockData().getAsString(),after,0,0,null,null);
        }
        static Snapshot dock(Barrel b,int afterFuel){
            int fuel=b.getPersistentDataContainer().getOrDefault(FUEL,PersistentDataType.INTEGER,0);
            String state=b.getBlockData().getAsString();
            return new Snapshot(Part.DOCK,Pos.at(b.getBlock()),state,state,fuel,afterFuel,null,null);
        }
        static Snapshot chest(Container b,ItemStack[] after){
            var contents=inventory(b).getStorageContents();
            for(int i=0;i<contents.length;i++) if(contents[i]!=null) contents[i]=contents[i].clone();
            String state=b.getBlockData().getAsString();
            return new Snapshot(Part.CHEST,Pos.at(b.getBlock()),state,state,0,0,contents,after);
        }
    }
    private record Receipt(UUID id,UUID world,List<Snapshot> before) {}
    private final Path path;
    private Receipt pending;

    IxianFarmJournal(Path directory) throws IOException {
        Files.createDirectories(directory);
        path=directory.resolve("harvest.pending");
        pending=Files.exists(path)?read(path):null;
    }

    boolean pending(){return pending!=null;}

    boolean protects(Location location) {
        if(pending==null || location==null || !pending.world().equals(location.getWorld().getUID())) return false;
        var pos=new Pos(location.getBlockX(),location.getBlockY(),location.getBlockZ());
        return pending.before().stream().anyMatch(snapshot->snapshot.position().equals(pos)
            || snapshot.part()==Part.CROP && snapshot.position().x()==pos.x()
                && snapshot.position().y()==pos.y()+1 && snapshot.position().z()==pos.z());
    }

    void begin(Barrel dock,Block crop,Chest seeds,Container left,Chest right,ItemStack[] afterSeeds,
               ItemStack[] output,int afterFuel,boolean replant,Block retainedPlant,
               Ageable afterPlant) throws IOException {
        if(pending!=null) throw new IOException("Previous Ixian harvest is awaiting recovery");
        var data=crop.getBlockData();
        boolean vertical=replant && (data instanceof Bisected || crop.getType()==Material.SUGAR_CANE
            || whiteVineUpper(crop));
        var regional=regionalReplantState(crop);
        var young=regional!=null ? regional : data.clone();
        if(regional==null && young instanceof Ageable age) age.setAge(0);
        if (regional==null && young instanceof Tripwire wire && wire.isDisarmed()) {
            // Compact field crops encode growth in N/E/S. The west bit is the species, not part of growth.
            wire.setFace(BlockFace.NORTH, false);
            wire.setFace(BlockFace.EAST, false);
            wire.setFace(BlockFace.SOUTH, false);
            wire.setPowered(false);
            wire.setAttached(false);
        }
        var snapshots=new ArrayList<>(List.of(Snapshot.dock(dock,afterFuel),Snapshot.chest(seeds,afterSeeds),
            Snapshot.chest(left,Arrays.copyOfRange(output,0,27)),
            Snapshot.crop(crop,replant?young.getAsString():Material.AIR.createBlockData().getAsString())));
        if (right != null) snapshots.add(Snapshot.chest(right,Arrays.copyOfRange(output,27,54)));
        if(retainedPlant!=null) snapshots.add(Snapshot.crop(retainedPlant,afterPlant.getAsString()));
        if(vertical) snapshots.add(Snapshot.crop(crop.getRelative(0,1,0),Material.AIR.createBlockData().getAsString()));
        var receipt=new Receipt(UUID.randomUUID(),crop.getWorld().getUID(),List.copyOf(snapshots));
        write(receipt);
        pending=receipt;
        for(var chunk:chunks(receipt,crop.getWorld()))
            chunk.getPersistentDataContainer().set(MARKER,PersistentDataType.STRING,receipt.id().toString());
    }

    /** The state a regional crop shows right after its in-place replant; Jarvis owns how crops are shown. */
    private static org.bukkit.block.data.BlockData regionalReplantState(Block crop) {
        var jarvis=Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if(jarvis==null || !jarvis.isEnabled()) return null;
        try {
            return jarvis.getClass().getMethod("ixianCropReplantState",Block.class).invoke(jarvis,crop)
                instanceof org.bukkit.block.data.BlockData state ? state : null;
        } catch (ReflectiveOperationException olderJarvis) {
            return null;
        }
    }

    private static boolean whiteVineUpper(Block crop) {
        if (crop.getType()!=Material.MANGROVE_PROPAGULE) return false;
        var upper=crop.getRelative(BlockFace.UP);
        return upper.getType()==Material.PITCHER_CROP && upper.getBlockData() instanceof Bisected half
            && half.getHalf()==Bisected.Half.TOP;
    }

    void finish() throws IOException,ReflectiveOperationException {
        var receipt=pending;
        if(receipt==null) return;
        World world=Bukkit.getWorld(receipt.world());
        if(world==null || receipt.before().stream().anyMatch(s->!s.position().loaded(world)))
            throw new IOException("Ixian harvest chunks are unavailable");
        IxianChunkSave.flush(world,chunks(receipt,world),receipt.id().toString());
        clear();
    }

    boolean recover() throws IOException,ReflectiveOperationException {
        var receipt=pending;
        if(receipt==null) return true;
        World world=Bukkit.getWorld(receipt.world());
        if(world==null || receipt.before().stream().anyMatch(s->!s.position().loaded(world))) return false;
        String identity=receipt.id().toString();
        var applied=new LinkedHashSet<Chunk>();
        for(var chunk:chunks(receipt,world))
            if(identity.equals(chunk.getPersistentDataContainer().get(MARKER,PersistentDataType.STRING))) applied.add(chunk);
        for(var snapshot:receipt.before()){
            Block at=snapshot.position().block(world);
            if(!applied.contains(at.getChunk())) continue;
            String state=at.getBlockData().getAsString();
            if(!snapshot.state().equals(state)&&!snapshot.afterState().equals(state))
                throw new IOException("Ixian block no longer matches either recorded state");
            if(snapshot.part()==Part.CHEST){
                var now=inventory((Container)at.getState()).getStorageContents();
                if(!Arrays.equals(snapshot.contents(),now)&&!Arrays.equals(snapshot.afterContents(),now))
                    throw new IOException("Ixian chest has been edited since the harvest receipt");
            }
            if(snapshot.part()==Part.DOCK){
                int now=((Barrel)at.getState()).getPersistentDataContainer().getOrDefault(FUEL,PersistentDataType.INTEGER,0);
                if(now!=snapshot.fuel()&&now!=snapshot.afterFuel()) throw new IOException("Ixian fuel receipt differs");
            }
        }
        for(var snapshot:receipt.before()){
            Block at=snapshot.position().block(world);
            if(!applied.contains(at.getChunk())) continue;
            switch(snapshot.part()){
                case CROP->{
                    at.setBlockData(Bukkit.createBlockData(snapshot.state()),false);
                    restoreCompactAge(at);
                }
                case CHEST->inventory((Container)at.getState()).setStorageContents(snapshot.contents());
                case DOCK->{
                    var state=(Barrel)at.getState();
                    state.getPersistentDataContainer().set(FUEL,PersistentDataType.INTEGER,snapshot.fuel());
                    if(!state.update(false,false)) throw new IOException("Ixian dock could not be restored");
                }
            }
        }
        for(var chunk:applied) chunk.getPersistentDataContainer().remove(MARKER);
        if(!applied.isEmpty()) IxianChunkSave.flush(world,applied,"");
        clear();
        return true;
    }

    private void clear() throws IOException {
        Files.delete(path);
        pending=null;
    }

    /**
     * A restored crop block shows its own age. Jarvis keeps the age of each regional crop in the chunk, so the record
     * written by a harvest that was rolled back is dropped and read again from the restored block.
     */
    static void restoreCompactAge(Block at) {
        String position = (at.getX() & 15) + "_" + at.getY() + "_" + (at.getZ() & 15);
        var tags = at.getChunk().getPersistentDataContainer();
        if (!tags.has(new NamespacedKey("dunerealms", "custom_crop_" + position), PersistentDataType.STRING)) return;
        tags.remove(new NamespacedKey("dunerealms", "crop_age_" + position));
        tags.remove(new NamespacedKey("dunerealms", "compact_crop_age_" + position));
    }

    private static org.bukkit.inventory.Inventory inventory(Container container) {
        return container instanceof Chest chest ? chest.getBlockInventory() : container.getInventory();
    }

    private static LinkedHashSet<Chunk> chunks(Receipt receipt,World world) {
        var result=new LinkedHashSet<Chunk>();
        for(var s:receipt.before()) result.add(s.position().block(world).getChunk());
        return result;
    }

    private void write(Receipt receipt) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(bytes)){
            out.writeInt(VERSION);
            out.writeUTF(receipt.id().toString());
            out.writeUTF(receipt.world().toString());
            out.writeInt(receipt.before().size());
            for(var s:receipt.before()){
                out.writeUTF(s.part().name());
                out.writeInt(s.position().x());out.writeInt(s.position().y());out.writeInt(s.position().z());
                out.writeUTF(s.state());out.writeUTF(s.afterState());out.writeInt(s.fuel());out.writeInt(s.afterFuel());
                if(s.part()==Part.CHEST) {
                    writeContents(out,s.contents());
                    writeContents(out,s.afterContents());
                }
            }
        }
        if(bytes.size()>MAX_BYTES) throw new IOException("Ixian harvest journal exceeds its size limit");
        Path staging=Files.createTempFile(path.getParent(),"harvest-",".tmp");
        try {
            try(var file=FileChannel.open(staging,StandardOpenOption.WRITE)){
                var buffer=ByteBuffer.wrap(bytes.toByteArray());
                while(buffer.hasRemaining()) file.write(buffer);
                file.force(true);
            }
            Files.move(staging,path,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(staging); }
    }

    private static void writeContents(DataOutputStream out,ItemStack[] contents) throws IOException {
        for(var item:contents){
            byte[] data=item==null||item.isEmpty()?new byte[0]:item.serializeAsBytes();
            out.writeInt(data.length);out.write(data);
        }
    }

    private static ItemStack[] readContents(DataInputStream in) throws IOException {
        var contents=new ItemStack[27];
        for(int slot=0;slot<contents.length;slot++){
            int size=in.readInt();
            if(size<0 || size>in.available()) throw new IOException("Invalid harvest inventory data");
            if(size!=0) contents[slot]=ItemStack.deserializeBytes(in.readNBytes(size));
        }
        return contents;
    }

    private static Receipt read(Path path) throws IOException {
        if(Files.size(path)>MAX_BYTES) throw new IOException("Oversized harvest journal");
        try(var in=new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(path)))){
            if(in.readInt()!=VERSION) throw new IOException("Unknown harvest journal format");
            UUID id=UUID.fromString(in.readUTF()),world=UUID.fromString(in.readUTF());
            int count=in.readInt();
            if(count<4 || count>6) throw new IOException("Invalid harvest snapshot count");
            var before=new ArrayList<Snapshot>();
            for(int i=0;i<count;i++){
                Part part=Part.valueOf(in.readUTF());
                Pos pos=new Pos(in.readInt(),in.readInt(),in.readInt());
                String state=in.readUTF(),afterState=in.readUTF();
                int fuel=in.readInt(),afterFuel=in.readInt();
                var contents=part==Part.CHEST?readContents(in):null;
                var afterContents=part==Part.CHEST?readContents(in):null;
                before.add(new Snapshot(part,pos,state,afterState,fuel,afterFuel,contents,afterContents));
            }
            if(in.read()!=-1) throw new IOException("Unexpected trailing harvest journal data");
            if(before.stream().map(Snapshot::position).distinct().count()!=count
                || before.stream().filter(s->s.part()==Part.DOCK).count()!=1
                || before.stream().filter(s->s.part()==Part.CHEST).count()<2
                || before.stream().filter(s->s.part()==Part.CHEST).count()>3)
                throw new IOException("Invalid harvest journal participants");
            return new Receipt(id,world,List.copyOf(before));
        } catch(IllegalArgumentException invalid){throw new IOException("Invalid harvest journal",invalid);}
    }
}
