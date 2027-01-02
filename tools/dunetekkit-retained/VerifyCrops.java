import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

final class VerifyCrops {
    private static ClassNode read(ZipFile jar, String name) throws Exception {
        try(var in=jar.getInputStream(jar.getEntry(name+".class"))){
            var node = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_DEBUG);
            return node;
        }
    }

    private static void validateHandle(Map<String,ClassNode> nodes, Handle h) {
        validateMethod(nodes,h.getOwner(),h.getName(),h.getDesc());
    }

    private static void validateMethod(Map<String,ClassNode> nodes,String owner,String name,String descriptor) {
        var node=nodes.get(owner);
        if(node!=null && node.methods.stream().noneMatch(m -> m.name.equals(name)&&m.desc.equals(descriptor))) {
            throw new IllegalStateException("Missing method "+owner+"."+name+descriptor);
        }
    }

    public static void main(String[] args) throws Exception {
        String pkg="com/dunerealms/jarvis/";
        try(var jar=new ZipFile(args[0]);var original=new ZipFile(args[1])){
            var nodes=new HashMap<String,ClassNode>();
            for(var name:List.of("RegionalCrops","RegionalCrops$1","CropCatalog","CropCatalog$1")) {
                var node=read(jar,pkg+name);
                nodes.put(node.name,node);
            }
            for(var node:nodes.values()) for(var m:node.methods) for(var i:m.instructions) {
                if(i instanceof MethodInsnNode call) validateMethod(nodes,call.owner,call.name,call.desc);
                if(i instanceof InvokeDynamicInsnNode dynamic) for(Object arg:dynamic.bsmArgs)
                    if(arg instanceof Handle h) validateHandle(nodes,h);
                if(i instanceof FieldInsnNode field && nodes.containsKey(field.owner))
                    if(nodes.get(field.owner).fields.stream().noneMatch(f->f.name.equals(field.name)&&f.desc.equals(field.desc)))
                        throw new IllegalStateException("Missing field "+field.owner+"."+field.name);
            }
            var crop=nodes.get(pkg+"RegionalCrops");
            var live=read(original,pkg+"RegionalCrops");
            // Crops moved from eight vanilla carriers onto reserved tripwire states: the carrier-specific listeners
            // (physics repair, stems, saplings, vines, berries, thorns) are gone and the new protections are added.
            Set<String> approvedEventChanges=Set.of("loadWhiteVines","loadCrops","unloadCompactCrops",
                "repairCompactCropAfterPhysics","boneMealCompactCrop","preventCompactCropTrigger","fertilizeStem",
                "maintainFarmlandSupport","fruit","notATree","thorns","extendGrowingWhiteVine","extendFertilizedWhiteVine",
                "suppressBerryPicking","retainDryCropFarmland","noLooseTripwire","keepTrampledSoil","keepCropsDry",
                "pistonsLeaveCrops","soilBroken","populatedCrops","neighbourPlaced","neighbourBroken");
            var newEvents=events(crop,approvedEventChanges); var oldEvents=events(live,approvedEventChanges);
            if(!newEvents.equals(oldEvents)) throw new IllegalStateException("Unexpected listener ABI change: removed "+delta(oldEvents,newEvents)+" added "+delta(newEvents,oldEvents));
            for(var m:live.methods) if((m.access&Opcodes.ACC_PRIVATE)==0 && !approvedEventChanges.contains(m.name))
                validateMethod(nodes,crop.name,m.name,m.desc);
            for(String required:List.of("recorded","loadCrops","growCrops","setAge","settle","farmableSoil","ixianHarvest","replantState"))
                if(crop.methods.stream().noneMatch(m->m.name.equals(required))) throw new IllegalStateException("Missing "+required);
            System.out.printf("Verified crop closure, preserved entry points and listener signatures (%d class files, %d listeners)%n",nodes.size(), newEvents.size());
        }
    }

    private static Set<String> delta(Set<String> a,Set<String> b) { var r=new TreeSet<>(a); r.removeAll(b); return r; }
    private static Set<String> events(ClassNode node, Set<String> approved) {
        var result=new TreeSet<String>();
        for(var m:node.methods) if(!approved.contains(m.name)&&m.visibleAnnotations!=null)
            for(var annotation:m.visibleAnnotations) if(annotation.desc.equals("Lorg/bukkit/event/EventHandler;"))
                result.add(m.name+m.desc+(annotation.values==null?"":Arrays.deepToString(annotation.values.toArray())));
        return result;
    }
}
