package com.example.dunerealms;

import java.io.IOException;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.World;

/** Force and read back only the native chunk data involved in a harvest. */
final class IxianChunkSave {
    private static final String IO="ca.spottedleaf.moonrise.patches.chunk_system.io.MoonriseRegionFileIO";
    private IxianChunkSave() {}

    static void flush(World world,Set<Chunk> chunks,String marker) throws ReflectiveOperationException,IOException {
        Object level=world.getClass().getMethod("getHandle").invoke(world);
        Class<?> levelType=level.getClass();
        ClassLoader loader=levelType.getClassLoader();
        Class<?> io=loader.loadClass(IO), fileType=loader.loadClass(IO+"$RegionFileType");
        Class<?> priorityType=loader.loadClass("ca.spottedleaf.concurrentutil.util.Priority");
        Object data=fileType.getField("CHUNK_DATA").get(null), priority=priorityType.getField("NORMAL").get(null);
        Object scheduler=levelType.getMethod("moonrise$getChunkTaskScheduler").invoke(level);
        Object manager=scheduler.getClass().getField("chunkHolderManager").get(scheduler);
        var find=manager.getClass().getMethod("getChunkHolder",int.class,int.class);
        for(var chunk:chunks){
            if(!chunk.isLoaded()) throw new IOException("Ixian save refused an unloaded chunk");
            Object holder=find.invoke(manager,chunk.getX(),chunk.getZ());
            if(holder==null) throw new IOException("Ixian save has no native chunk holder");
            Object current=holder.getClass().getMethod("getCurrentChunk").invoke(holder);
            if(current==null) throw new IOException("Ixian save has no native chunk data");
            current.getClass().getMethod("markUnsaved").invoke(current);
            if(holder.getClass().getMethod("save",boolean.class).invoke(holder,false)==null)
                throw new IOException("Ixian save did not schedule native chunk data");
        }
        io.getMethod("flush",levelType,fileType).invoke(null,level,data);
        io.getMethod("flushRegionStorages",levelType,fileType).invoke(null,level,data);
        var load=io.getMethod("loadData",levelType,int.class,int.class,fileType,priorityType);
        for(var chunk:chunks){
            Object nbt=load.invoke(null,level,chunk.getX(),chunk.getZ(),data,priority);
            if(nbt==null) throw new IOException("Ixian save could not read back native data");
            Object tags=nbt.getClass().getMethod("getCompoundOrEmpty",String.class).invoke(nbt,"ChunkBukkitValues");
            String saved=(String)tags.getClass().getMethod("getStringOr",String.class,String.class)
                .invoke(tags,"dunerealms:ixian_harvest_save","");
            if(!saved.equals(marker)) throw new IOException("Ixian save marker did not persist");
        }
    }
}
