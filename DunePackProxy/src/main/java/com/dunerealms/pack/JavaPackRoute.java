package com.dunerealms.pack;

import java.io.IOException;
import java.util.Properties;

final class JavaPackRoute {
    private static final Properties hashes=new Properties();
    static {
        try(var in=JavaPackRoute.class.getResourceAsStream("/legacy-packs.properties")){
            if(in==null)throw new IOException("Missing CI pack manifest");
            hashes.load(in);
            for(String key:new String[]{"774","767"})if(!hashes.getProperty(key,"").matches("[a-f0-9]{40}"))
                throw new IOException("Invalid legacy pack "+key);
        }catch(IOException ex){throw new ExceptionInInitializerError(ex);}
    }
    static String legacyHash(int protocol){
        if(protocol==774)return hashes.getProperty("774");
        return protocol>=767&&protocol<=773?hashes.getProperty("767"):null;
    }
}
