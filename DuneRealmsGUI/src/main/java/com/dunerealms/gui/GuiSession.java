package com.dunerealms.gui;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
/** Isolated namespace: older plugins bundle incompatible com.example.dunegui classes. */
final class GuiSession {
 private static final ConcurrentHashMap<UUID,GuiSession> CURRENT=new ConcurrentHashMap<>();
 private final UUID owner;
 private final long expires=System.nanoTime()+Duration.ofMinutes(2).toNanos();
 private final AtomicBoolean used=new AtomicBoolean();
 GuiSession(UUID owner){this.owner=owner;CURRENT.put(owner,this);}
 boolean claim(UUID actor){return owner.equals(actor)&&System.nanoTime()<expires&&CURRENT.get(owner)==this&&used.compareAndSet(false,true)&&CURRENT.remove(owner,this);}
 void expire(){CURRENT.remove(owner,this);}
 static void clear(){CURRENT.clear();}
}
