package com.oficina.patinetetool;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Standard SIG reads only; identifiers refer to BLE component, not necessarily ESC firmware. */
final class GattIdentity {
    static String key(String svc,String ch){
        if(svc.equals(Protocols.shortUuid("180f"))&&ch.equals(Protocols.shortUuid("2a19")))return "Bateria do dispositivo BLE (%)";
        if(!svc.equals(Protocols.shortUuid("180a")))return "";
        if(ch.equals(Protocols.shortUuid("2a24")))return "Modelo BLE";
        if(ch.equals(Protocols.shortUuid("2a26")))return "Firmware BLE";
        if(ch.equals(Protocols.shortUuid("2a27")))return "Hardware BLE";
        if(ch.equals(Protocols.shortUuid("2a28")))return "Software BLE";
        if(ch.equals(Protocols.shortUuid("2a29")))return "Fabricante BLE";
        return "";
    }
    static String value(String key,byte[] b){
        if(key.isEmpty()||b==null||b.length==0||b.length>256)return "";
        if(key.startsWith("Bateria"))return b.length==1&&(b[0]&255)<=100?Integer.toString(b[0]&255):"";
        return new String(b,StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}]","").trim();
    }
}
