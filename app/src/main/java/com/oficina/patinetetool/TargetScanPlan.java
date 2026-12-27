package com.oficina.patinetetool;

import java.util.*;

/** Public identifiers only. Each filter is an alternative, never an authentication claim. */
final class TargetScanPlan {
    enum Kind { MANUFACTURER, SERVICE, SERVICE_DATA, ADDRESS }
    static final class Entry {
        final Kind kind; final String value;
        Entry(Kind kind,String value){this.kind=kind;this.value=value;}
    }
    static List<Entry> tuya(){
        ArrayList<Entry> out=new ArrayList<>();
        out.add(new Entry(Kind.MANUFACTURER,Integer.toString(TuyaFingerprint.COMPANY)));
        for(String u:new String[]{TuyaFingerprint.FD50,TuyaLocalProtocol.SERVICE,TuyaFingerprint.GATEWAY}){
            out.add(new Entry(Kind.SERVICE,u));out.add(new Entry(Kind.SERVICE_DATA,u));
        }
        return Collections.unmodifiableList(out);
    }
    static List<Entry> controllers(){
        ArrayList<Entry> out=new ArrayList<>(tuya());
        for(String u:new String[]{Protocols.NUS,Protocols.shortUuid("ffe0"),Protocols.shortUuid("fff0"),Protocols.shortUuid("f1f0"),Protocols.shortUuid("ff00"),Protocols.shortUuid("fe95"),"0000d0ff-3c17-d293-8e48-14fe2e4da212"})
            out.add(new Entry(Kind.SERVICE,u));
        return Collections.unmodifiableList(out);
    }
    static List<Entry> address(String address){
        if(!PickerFlow.valid(address))throw new IllegalArgumentException("Endereço inválido");
        return Collections.singletonList(new Entry(Kind.ADDRESS,address.toUpperCase(Locale.ROOT)));
    }
}
