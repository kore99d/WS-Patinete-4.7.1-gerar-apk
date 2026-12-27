package com.oficina.patinetetool;

import java.util.*;

/**
 * Uses system-wide connected GATT snapshots, never claims to identify the owner app.
 * First snapshot establishes baseline. Only subsequent new connections are candidates.
 * Two consecutive samples without a candidate are required to mark it released.
 */
final class HandoffTracker {
    static final int MAX_CANDIDATES=32;
    static final long WINDOW_MS=240000, RETAIN_MS=600000;
    static final class Candidate {
        final String address,name; final long connectedAt,releasedAt; final boolean connected;
        Candidate(String a,String n,long c,long r,boolean active){address=a;name=n;connectedAt=c;releasedAt=r;connected=active;}
    }
    private static final class Entry {
        String name; long connectedAt,releasedAt; int missing;
        boolean connected=true;
        Entry(String n,long t){name=n;connectedAt=t;}
    }
    private final Set<String> previous=new HashSet<>();
    private final LinkedHashMap<String,Entry> candidates=new LinkedHashMap<>();
    private boolean baseline=false,overflow=false;
    boolean initialized(){return baseline;}
    boolean overflow(){return overflow;}
    void observe(Map<String,String> active,long elapsed){
        if(active==null)return;
        if(!baseline){previous.addAll(active.keySet());baseline=true;return;}
        for(Map.Entry<String,String> item:active.entrySet()){
            String a=item.getKey();if(a==null||!a.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"))continue;
            Entry e=candidates.get(a);
            if(e==null&&!previous.contains(a)){
                if(candidates.size()>=MAX_CANDIDATES){overflow=true;continue;}
                e=new Entry(item.getValue(),elapsed);candidates.put(a,e);
            }else if(e!=null){
                if(!e.connected){e.connectedAt=elapsed;e.releasedAt=0;e.connected=true;}
                e.missing=0;
                if(item.getValue()!=null&&!item.getValue().isEmpty())e.name=item.getValue();
            }
        }
        for(Map.Entry<String,Entry> item:candidates.entrySet()){
            Entry e=item.getValue();
            if(!active.containsKey(item.getKey())&&e.connected&&++e.missing>=2){e.connected=false;e.releasedAt=elapsed;}
        }
        previous.clear();previous.addAll(active.keySet());
    }
    /** Explicit user selection of a device already active in the first GATT snapshot. */
    boolean selectActive(String address,Map<String,String> active,long elapsed){
        if(!baseline||active==null||address==null||!address.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")||!active.containsKey(address))return false;
        if(candidates.containsKey(address))return true;
        if(candidates.size()>=MAX_CANDIDATES){overflow=true;return false;}
        candidates.put(address,new Entry(active.get(address),elapsed));return true;
    }
    List<Candidate> snapshot(){
        ArrayList<Candidate> r=new ArrayList<>();
        for(Map.Entry<String,Entry> item:candidates.entrySet()){
            Entry e=item.getValue();r.add(new Candidate(item.getKey(),e.name==null||e.name.isEmpty()?"Sem nome":e.name,e.connectedAt,e.releasedAt,e.connected));
        }
        r.sort((a,b)->Long.compare(Math.max(b.connectedAt,b.releasedAt),Math.max(a.connectedAt,a.releasedAt)));
        return Collections.unmodifiableList(r);
    }
    static List<Candidate> released(List<Candidate> cs){
        ArrayList<Candidate> r=new ArrayList<>();for(Candidate c:cs)if(!c.connected&&c.releasedAt>0)r.add(c);return r;
    }
    static Candidate automaticCandidate(List<Candidate> cs,boolean overflow,String saved){
        if(overflow||cs.size()!=1||saved==null||saved.isEmpty())return null;
        Candidate c=cs.get(0);return !c.connected&&c.releasedAt>0&&c.address.equals(saved)?c:null;
    }
    static boolean fresh(long now,long completed){return completed>0&&now>=completed&&now-completed<=RETAIN_MS;}
}
