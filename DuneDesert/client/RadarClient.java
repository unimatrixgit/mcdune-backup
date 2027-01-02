package com.dunerealms.desert.client;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.client.Minecraft;

public final class RadarClient implements ClientModInitializer {
    private static volatile RadarClient.Mask mask;
    private static volatile Object level;
    record Mask(Set<UUID> hidden) implements CustomPacketPayload {
        static final Type<Mask> TYPE=CustomPacketPayload.createType("dunerealms:radar");
        public Type<Mask> type(){return TYPE;}
        void write(RegistryFriendlyByteBuf buf){for(UUID id:hidden)buf.writeUUID(id);}
        static Mask read(RegistryFriendlyByteBuf buf){
            if(buf.readableBytes()%16!=0 || buf.readableBytes()>32752)throw new IllegalArgumentException("Invalid radar data");
            Set<UUID> ids=new HashSet<>();
            while(buf.isReadable())ids.add(buf.readUUID());
            return new Mask(Set.copyOf(ids));
        }
    }
    public static boolean hidden(UUID id){
        return mask!=null && level==Minecraft.getInstance().level && mask.hidden().contains(id);
    }
    public void onInitializeClient(){
        PayloadTypeRegistry.clientboundPlay().register(Mask.TYPE,CustomPacketPayload.codec(Mask::write,Mask::read));
        ClientPlayNetworking.registerGlobalReceiver(Mask.TYPE,(data,context)->{
            level=context.client().level;
            mask=data;
        });
    }
}
