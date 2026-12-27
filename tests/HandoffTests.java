package com.oficina.patinetetool;
import java.util.*;
/** Tests the evidence/state logic independently of Android's radio. */
public final class HandoffTests {
    static final String A="AA:00:00:00:00:01", B="AA:00:00:00:00:02", C="AA:00:00:00:00:03";
    static int checks=0;
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;}
    static Map<String,String> m(String... a){Map<String,String> out=new LinkedHashMap<>();for(String x:a)out.put(x,x.equals(A)?"Patinete":x.equals(B)?"Relógio":"Outro");return out;}
    static HandoffTracker.Candidate find(HandoffTracker t,String a){for(HandoffTracker.Candidate c:t.snapshot())if(c.address.equals(a))return c;return null;}
    public static void main(String[] args){
        HandoffTracker t=new HandoffTracker();
        check(!t.initialized(),"before baseline");
        t.observe(m(B),1000);check(t.initialized(),"baseline");check(t.snapshot().isEmpty(),"initial connected devices ignored");
        t.observe(m(A,B),1500);check(t.snapshot().size()==1,"new GATT");check(find(t,A).connected,"active");check(find(t,A).name.equals("Patinete"),"name");
        t.observe(m(B),2000);check(find(t,A).connected,"single missing sample is not release");
        t.observe(m(A,B),2500);check(find(t,A).connected,"transient gap recovered");
        t.observe(m(B),3000);t.observe(m(B),3500);check(!find(t,A).connected,"two missed samples");check(find(t,A).releasedAt==3500,"release time");
        check(HandoffTracker.released(t.snapshot()).size()==1,"released list");
        check(HandoffTracker.automaticCandidate(t.snapshot(),false,A)!=null,"automatic exact prior target");
        check(HandoffTracker.automaticCandidate(t.snapshot(),false,B)==null,"no auto wrong MAC");
        check(HandoffTracker.automaticCandidate(t.snapshot(),false,"")==null,"no auto first use");
        check(HandoffTracker.automaticCandidate(t.snapshot(),true,A)==null,"no auto overflow");
        t.observe(m(A,B),4000);check(find(t,A).connected&&find(t,A).releasedAt==0,"reconnect clears release");
        check(HandoffTracker.automaticCandidate(t.snapshot(),false,A)==null,"no auto still in use");
        t.observe(m(B,C),4500);t.observe(m(B),5000);t.observe(m(B),5500);
        check(t.snapshot().size()==2,"multiple candidates");check(HandoffTracker.automaticCandidate(t.snapshot(),false,A)==null,"no auto ambiguity");
        check(t.snapshot().get(0).address.equals(C),"latest released first");
        t.observe(m(),6000);t.observe(m(),6500);check(find(t,B)==null,"prior baseline release excluded");
        t.observe(m(B),7000);check(find(t,B)!=null&&find(t,B).connected,"baseline reconnect becomes new");
        t.observe(null,7500);check(find(t,B).connected,"failed snapshot does not fake disconnect");
        HandoffTracker explicit=new HandoffTracker();explicit.observe(m(A,B),1000);
        check(!explicit.selectActive(C,m(A,B),1000),"reject inactive selected target");
        check(explicit.selectActive(A,m(A,B),1000),"allow explicitly chosen active GATT");
        check(explicit.snapshot().size()==1&&find(explicit,A).connected,"selected target tracked");
        explicit.observe(m(B),1500);check(find(explicit,A).connected,"one miss not release selected");
        explicit.observe(m(B),2000);check(!find(explicit,A).connected&&find(explicit,B)==null,"selected release only");
        check(HandoffTracker.automaticCandidate(explicit.snapshot(),false,"")==null,"manual first confirmation required");
        HandoffTracker cap=new HandoffTracker();cap.observe(m(),1000);Map<String,String> many=new LinkedHashMap<>();
        for(int i=0;i<40;i++)many.put(String.format(Locale.ROOT,"AA:00:00:00:01:%02X",i),"X");
        cap.observe(many,1500);check(cap.snapshot().size()==32&&cap.overflow(),"bounded inventory");
        check(HandoffTracker.fresh(2000,1000),"fresh");check(!HandoffTracker.fresh(700001,1000),"expiry");check(!HandoffTracker.fresh(1,1000),"reboot/time mismatch");
        check(!HandoffTracker.fresh(123,0),"no finished session");
        System.out.println("HandoffTests: "+checks+" checks passed");
    }
}
