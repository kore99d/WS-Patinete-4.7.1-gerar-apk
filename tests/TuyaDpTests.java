package com.oficina.patinetetool;
import java.util.*;
public class TuyaDpTests {
    static int count;
    static void check(boolean b,String why){count++;if(!b)throw new AssertionError(why);}
    static TuyaLocalProtocol.Point p(int i,int t,String v){return new TuyaLocalProtocol.Point(i,t,v);}
    public static void main(String[] args)throws Exception{
        TuyaDpMonitor m=new TuyaDpMonitor();
        m.add(Arrays.asList(p(3,2,"100"),p(12,2,"1486"),p(8,1,"false")),1000,500);
        check(m.latest.size()==3&&m.history.size()==3,"live data");
        m.mark();m.add(Arrays.asList(p(8,1,"true"),p(3,2,"100")),1100,650);
        check(m.changed(8)&&!m.changed(3),"compare");
        check(m.numericSeries(3,10).size()==2&&m.numericSeries(8,10).isEmpty(),"numeric chart series");
        check(m.csv().contains("1000,12,2,\"1486\"")&&m.age(800,m.latest.get(8))==150,"export/clock");
        check(TuyaDpMonitor.cell("=cmd").startsWith("\"'="),"csv formula");
        check(TuyaDpMonitor.cell("a\"b").equals("\"a\"\"b\""),"csv quotation");
        check(!m.mobilityPattern(),"not vehicle profile on partial matches");
        for(int k=0;k<21000;k++)m.add(Arrays.asList(p(3,2,Integer.toString(k))),1200+k,700+k);
        check(m.history.size()==20000,"bounded history");
        m.clear();check(m.latest.isEmpty()&&m.history.isEmpty()&&m.baseline.isEmpty(),"reset");
        TuyaDpDefinition light=new TuyaDpDefinition(8,1,"headlight_switch","",0,0,0,0,Collections.emptyList(),true,true);
        TuyaDpDefinition lock=new TuyaDpDefinition(1,1,"blelock_switch","",0,0,0,0,Collections.emptyList(),true,true);
        TuyaDpDefinition speed=new TuyaDpDefinition(103,2,"speed_limit","km/h",0,1,45,1,Collections.emptyList(),true,true);
        TuyaDpDefinition unit=new TuyaDpDefinition(11,4,"unit_set","",0,0,0,0,Arrays.asList("km","mile"),true,true);
        TuyaDpDefinition ro=new TuyaDpDefinition(8,1,"headlight_switch","",0,0,0,0,Collections.emptyList(),false,true);
        check(light.safeDisplayWrite()&&unit.safeDisplayWrite()&&!lock.safeDisplayWrite()&&!speed.safeDisplayWrite()&&!ro.safeDisplayWrite(),"accessory subset");
        check(lock.supportedWrite()&&lock.needsStationary()&&!speed.supportedWrite(),"lock setting requires stationary, numeric speed limit remains disabled");
        check(speed.displayValueValid("45")&&!speed.displayValueValid("70"),"documented range");
        check(new TuyaDpDefinition(12,2,"mileage_total","km",1,0,100000,1,Collections.emptyList(),false,true).value("1486").equals("148.6 km"),"scale");
        check(TuyaLocalProtocol.hex(TuyaV4Protocol.displayWrite(4,light,"true")).equals("00000000040801000101"),"independent KLV bytes");
        check(TuyaV4Protocol.writeAckMatches(new byte[]{0,0,0,0,4,0},4)&&!TuyaV4Protocol.writeAckMatches(new byte[]{0,0,0,0,5,0},4),"ack correlation");
        try{TuyaV4Protocol.displayWrite(4,lock,"true");throw new AssertionError("motor command accepted");}catch(IllegalArgumentException ok){count++;}
        // Simulated real transport session: sent only after valid read, ACK alone not sufficient.
        TuyaV4Tests.Fake f=new TuyaV4Tests.Fake();TuyaV4Session s=TuyaV4Tests.start(f);TuyaV4Tests.confirm(f,s);
        check(!s.writeDisplay(light,"true"),"no write while initial query pending");
        f.reply(s,5,3,0,0x8006,TuyaV4Tests.b(0,0,0,0,1,0,0,8,1,0,1,0),TuyaV4Tests.SESSION);
        check(!s.writeDisplay(lock,"true"),"no lock command");
        check(s.writeDisplay(light,"true")&&s.writing(),"write light with observation");
        TuyaLocalProtocol.Frame req=f.last(5,TuyaV4Tests.SESSION);
        check(req.command==0x0027&&req.sequence==s.writeSeq,"actual command");
        int seq=s.writeSeq,dsn=s.writeSn;
        check(dsn==1&&dsn!=seq&&java.nio.ByteBuffer.wrap(req.data,1,4).getInt()==1,"first application SN independent of transport");
        f.reply(s,5,4,seq,0x0027,TuyaV4Tests.b(0,0,0,0,seq+1,0),TuyaV4Tests.SESSION);
        check(s.writing()&&!s.writeAck,"wrong ACK SN");
        f.reply(s,5,5,seq,0x0027,TuyaV4Tests.b(0,0,0,0,dsn,0),TuyaV4Tests.SESSION);
        check(s.writing()&&s.writeAck,"ACK not confirmation");
        f.reply(s,5,6,0,0x8006,TuyaV4Tests.b(0,0,0,0,2,0,0,8,1,0,1,1),TuyaV4Tests.SESSION);
        check(!s.writing()&&s.lastAdjustment.contains("confirmado"),"report confirms and result persists");
        check(s.writeDisplay(light,"false"),"reversible");
        seq=s.writeSeq;dsn=s.writeSn;check(dsn==2,"second DP SN increments only once");
        f.reply(s,5,7,seq,0x0027,TuyaV4Tests.b(0,0,0,0,dsn,1),TuyaV4Tests.SESSION);
        check(!s.writing(),"refusal ends");
        // Factory settings require a mapped, fresh zero-speed report AND operator confirmation.
        TuyaDpDefinition actualSpeed=new TuyaDpDefinition(2,2,"speed","km/h",1,0,2000,1,Collections.emptyList(),false,true);
        TuyaDpDefinition modeDef=new TuyaDpDefinition(14,4,"level","",0,0,0,0,Arrays.asList("level_1","level_2","level_3"),true,true);
        TuyaV4Tests.Fake ff=new TuyaV4Tests.Fake();TuyaV4Session motion=TuyaV4Tests.start(ff);TuyaV4Tests.confirm(ff,motion);
        ff.reply(motion,5,3,0,0x8006,TuyaV4Tests.b(0,0,0,0,1,0,0,1,1,0,1,1,2,2,0,4,0,0,0,10,14,4,0,1,0),TuyaV4Tests.SESSION);
        check(!motion.prepareSetting(lock,"false",actualSpeed,true),"moving lock rejected");
        ff.reply(motion,5,4,0,0x8006,TuyaV4Tests.b(0,0,0,0,2,0,0,2,2,0,4,0,0,0,0),TuyaV4Tests.SESSION);
        check(!motion.prepareSetting(lock,"false",actualSpeed,false),"operator confirmation required");
        check(!motion.prepareSetting(lock,"false",null,true),"actual speed mapping required");
        check(motion.prepareSetting(lock,"false",actualSpeed,true)&&motion.writing(),"fresh stop allows legitimate antifurto DP");
        int ms=motion.writeSeq,mdsn=motion.writeSn;req=ff.last(5,TuyaV4Tests.SESSION);
        check(req.command==0x0027&&req.data[5]==1&&req.data[9]==0,"actual lock DP, no arbitrary payload");
        ff.reply(motion,5,5,ms,0x0027,TuyaV4Tests.b(0,0,0,0,mdsn,0),TuyaV4Tests.SESSION);
        ff.reply(motion,5,6,0,0x8006,TuyaV4Tests.b(0,0,0,0,3,0,0,1,1,0,1,0),TuyaV4Tests.SESSION);
        check(!motion.writing(),"antifurto confirmation after report");
        motion.observedMs.put(2,motion.nowMs()-6000);
        check(motion.prepareSetting(modeDef,"1",actualSpeed,true)&&motion.preparing()&&!motion.writing(),"stale speed triggers preflight");
        ff.reply(motion,5,7,0,0x8006,TuyaV4Tests.b(0,0,0,0,4,0,0,2,2,0,4,0,0,0,10),TuyaV4Tests.SESSION);
        check(!motion.preparing()&&!motion.writing(),"moving report cancels queued change");
        motion.observedMs.put(2,motion.nowMs()-6000);
        check(motion.prepareSetting(modeDef,"1",actualSpeed,true)&&motion.preparing(),"preflight accepted");
        motion.cancelPendingSetting();
        ff.reply(motion,5,8,0,0x8006,TuyaV4Tests.b(0,0,0,0,5,0,0,2,2,0,4,0,0,0,0),TuyaV4Tests.SESSION);
        check(!motion.writing(),"background/navigation cancel prevents send");
        check(motion.prepareSetting(modeDef,"1",actualSpeed,true)&&motion.writing(),"factory mode setting");
        check(!motion.prepareSetting(lock,"true",actualSpeed,true),"single adjustment at a time");
        motion.close();
        s.close();check(!s.writeDisplay(light,"false"),"closed session");
        System.out.println("Tuya DP monitor/control: "+count+" checks OK");
    }
}
