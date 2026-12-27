package com.oficina.patinetetool;
import java.nio.*;
import java.util.*;
public final class ProtocolTests {
 static int checks=0;
 static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static byte[] hex(String s){String[] a=s.split(" ");byte[] b=new byte[a.length];for(int i=0;i<a.length;i++)b[i]=(byte)Integer.parseInt(a[i],16);return b;}
 static byte[] vesc(byte[] p){int h=p.length<=255?2:3;byte[] x=new byte[h+p.length+3];x[0]=(byte)h;if(h==2)x[1]=(byte)p.length;else{x[1]=(byte)(p.length>>8);x[2]=(byte)p.length;}System.arraycopy(p,0,x,h,p.length);int c=Protocols.crc(p);x[x.length-3]=(byte)(c>>8);x[x.length-2]=(byte)c;x[x.length-1]=3;return x;}
 static byte[] mReply(int addr,int reg,byte[] p){byte[] x=new byte[p.length+8];x[0]=0x55;x[1]=(byte)0xaa;x[2]=(byte)(p.length+2);x[3]=(byte)addr;x[4]=1;x[5]=(byte)reg;System.arraycopy(p,0,x,6,p.length);int sum=0;for(int i=2;i<x.length-2;i++)sum+=x[i]&255;sum^=0xffff;x[x.length-2]=(byte)sum;x[x.length-1]=(byte)(sum>>8);return x;}
 static boolean near(double a,double b){return Math.abs(a-b)<.001;}
 public static void main(String[] args){
  check(Protocols.crcModbus("123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII))==0x4b37,"CRC16 MODBUS");
  check(Protocols.passiveHint(hex("55 AA 00")).contains("candidato"),"passive hint not identification");
  check(Protocols.crc("123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII))==0x31c3,"CRC16 XMODEM");
  check(Arrays.equals(Protocols.m365Read(0x20,0x10,14),hex("55 AA 03 20 01 10 0E BD FF")),"M365 reference");
  check(Arrays.equals(Protocols.m365Read(0x20,0xb0,32),hex("55 AA 03 20 01 B0 20 0B FF")),"M365 B0 read");
  check(Arrays.equals(Protocols.m365Read(0x22,0x31,10),hex("55 AA 03 22 01 31 0A 9E FF")),"M365 BMS read");
  try{Protocols.vescRead(6);throw new AssertionError("drive command accepted");}catch(IllegalArgumentException ok){checks++;}
  try{Protocols.m365Read(0x20,0x70,2);throw new AssertionError("lock register accepted");}catch(IllegalArgumentException ok){checks++;}
  check(Arrays.equals(Protocols.vescRead(0),hex("02 01 00 00 00 03")),"FW");
  byte[] p=new byte[54];ByteBuffer v=ByteBuffer.wrap(p);p[0]=4;v.putShort(1,(short)402);v.putShort(3,(short)-35);v.putInt(5,-1250);v.putInt(9,320);v.putInt(23,-15000);v.putShort(27,(short)482);p[53]=7;
  byte[] frame=vesc(p);Protocols.Decoder d=new Protocols.Decoder(true);check(d.feed(Arrays.copyOfRange(frame,0,7)).isEmpty(),"fragment part1");
  List<byte[]> decoded=d.feed(Arrays.copyOfRange(frame,7,frame.length));check(decoded.size()==1&&Arrays.equals(decoded.get(0),p),"fragment reconstructed");
  Protocols.Sample s=Protocols.vescValues(decoded.get(0),10,1,15);check(near(s.motorA,-12.5)&&near(s.batteryA,3.2)&&near(s.temp,40.2)&&near(s.tempMotor,-3.5)&&near(s.rpm,-1000)&&near(s.voltage,48.2)&&s.fault==7,"signed telemetry offsets");
  byte[] longP=new byte[300];longP[1]=44;check(Arrays.equals(d.feed(vesc(longP)).get(0),longP),"long VESC frame");
  byte[] bad=frame.clone();bad[bad.length-2]^=1;check(d.feed(bad).isEmpty(),"reject bad CRC");d.clear();
  byte[] m=new byte[32];ByteBuffer b=ByteBuffer.wrap(m).order(ByteOrder.LITTLE_ENDIAN);b.putShort(8,(short)61);b.putShort(10,(short)12345);b.putShort(22,(short)280);
  byte[] packet=mReply(0x23,0xb0,m);d=new Protocols.Decoder(false);
  check(d.feed(new byte[]{5,0x55}).isEmpty(),"garbage and split header");decoded=d.feed(Arrays.copyOfRange(packet,1,packet.length));check(decoded.size()==1,"header retained");
  s=Protocols.m365Values(decoded.get(0));check(s!=null&&near(s.battery,61)&&near(s.speed,12.345)&&near(s.temp,28)&&Double.isNaN(s.voltage),"M365 documented fields; unknown not zero");
  byte[] bms=hex("25 01 31 36 1E 63 00 01 00 09 10 31 31");s=Protocols.m365Bms(bms);check(s!=null&&near(s.voltage,41.05)&&near(s.batteryA,.01)&&near(s.battery,99),"M365 BMS vector");
  packet[packet.length-1]^=1;check(d.feed(packet).isEmpty(),"M365 checksum rejected");
  check(near(Protocols.rpm(60,10,1),60*1000/(60*Math.PI*.254)),"rpm formula");
  check(BenchRange.valid(70,100)&&BenchRange.valid(0,0)&&!BenchRange.valid(71,100)&&!BenchRange.valid(70,101)&&!BenchRange.valid(Double.NaN,0)&&!BenchRange.valid(70,Double.POSITIVE_INFINITY),"bench plan range");
  check(ParameterDraft.valid("lab_A","100")&&ParameterDraft.valid("ensaio_A","100")&&!ParameterDraft.valid("ensaio_A","100.1"),"bench draft range");
  BenchSim sim=new BenchSim();sim.reset();check(!sim.toggleLock(),"stationary hold required");check(!sim.set(40,70,35,75),"reject above independent cutoff");
  check(sim.set(100,70,101,75)&&!sim.set(100.1,70,101,75),"simulation range");
  check(sim.set(15,70,35,75),"valid simulation");for(int i=0;i<30;i++)sim.step(.25,10,1,15);check(sim.speed>69&&!sim.toggleLock(),"no moving lock");
  sim.emergency();check(sim.fault&&sim.targetI==0&&sim.targetSpeed==0&&!sim.rearm(),"latched stop");for(int i=0;i<45;i++)sim.step(.25,10,1,15);
  check(sim.rearm()&&sim.toggleLock()&&!sim.set(1,1,35,75),"stationary rearm then locked");
  sim.reset();check(sim.set(20,30,35,25),"virtual thermal threshold");sim.step(.25,10,1,15);check(sim.fault&&sim.targetI==0,"temperature latch");
  check(Arrays.equals(Protocols.m365Parking(true),hex("55 AA 04 20 03 70 01 00 67 FF")),"captured M365 lock");
  check(Arrays.equals(Protocols.m365Parking(false),hex("55 AA 04 20 03 71 01 00 66 FF")),"captured M365 unlock");
  byte[] status=new byte[35];status[0]=0x23;status[1]=1;status[2]=(byte)0xb0;status[7]=2;
  check(Protocols.m365ParkingStatus(status)==1,"lock flags");status[7]=6;check(Protocols.m365ParkingStatus(status)==1,"alarm locked");status[7]=0;check(Protocols.m365ParkingStatus(status)==0,"unlocked");status[7]=3;check(Protocols.m365ParkingStatus(status)==-1,"unknown flags not unlocked");
  check(Arrays.equals(Protocols.hiboyLimit(25),hex("AB 00 0A 82 03 06 10 19 5F 3B")),"published Hiboy metric capture");
  check(Arrays.equals(Protocols.hiboyLimit(5),hex("AB 00 0A 82 03 06 10 05 5E F2")),"published Hiboy min");
  try{Protocols.hiboyLimit(70);throw new AssertionError("unsafe Hiboy value");}catch(IllegalArgumentException ok){checks++;}
  ByteBuffer c=ByteBuffer.allocate(50);c.put((byte)91);
  for(float f:new float[]{.8f,.9f,-50000,50000,.005f,.95f,-1500,2000,-10,20})c.putFloat(f);
  c.put((byte)30).putFloat(1).putFloat(.254f);
  VescLimits original=VescLimits.parse(c.array());check(original!=null&&original.maxKmh()>70,"exact config schema");
  byte[] high=c.array().clone();ByteBuffer.wrap(high).putFloat(37,120f);
  VescLimits highOriginal=VescLimits.parse(high);
  check(highOriginal!=null&&near(highOriginal.restrict(70,100,50).maxKmh(),70)&&near(highOriginal.restrict(70,100,50).values[9],100),"VESC 70 km/h and 100 A only within observed ceiling");
  try{highOriginal.restrict(70,100.1,50);throw new AssertionError("VESC bench current cap");}catch(IllegalArgumentException ok){checks++;}
  check(VescLimits.supported(5,3)&&VescLimits.supported(6,0)&&!VescLimits.supported(6,2),"reviewed versions only");
  VescLimits target=original.restrict(35,10,50);check(target.allowedWithin(original)&&near(target.maxKmh(),35)&&near(target.values[9],10)&&near(target.values[1],.5),"limit conversion");
  check(target.values[0]==original.values[0]&&target.values[2]==original.values[2]&&target.values[8]==original.values[8],"brake and reverse preserved");
  byte[] vc=Protocols.vescConfig(target,original);check(vc.length==50&&vc[2]==48&&vc[3]==0&&vc[4]==0&&vc[5]==1&&vc[6]==0,"RAM only ACK no CAN");
  check(new Protocols.Decoder(true).feed(vc).size()==1,"config checksum framing");
  check(target.same(VescLimits.parse(target.readback()))&&!target.same(original),"exact readback");
  try{Protocols.vescConfig(original,target);throw new AssertionError("exceeds baseline");}catch(IllegalArgumentException ok){checks++;}
  try{original.restrict(71,10,50);throw new AssertionError("speed cap");}catch(IllegalArgumentException ok){checks++;}
  try{original.restrict(35,21,50);throw new AssertionError("over battery");}catch(IllegalArgumentException ok){checks++;}
  try{original.restrict(35,10,91);throw new AssertionError("over motor scale");}catch(IllegalArgumentException ok){checks++;}
  try{original.restrict(Double.NaN,10,50);throw new AssertionError("NaN");}catch(IllegalArgumentException ok){checks++;}
  byte[] invalidConf=c.array().clone();invalidConf[1]=0x7f;invalidConf[2]=(byte)0xc0;
  check(VescLimits.parse(invalidConf)==null&&VescLimits.parse(Arrays.copyOf(c.array(),49))==null,"invalid schema rejected");
  Stationary still=new Stationary();check(!still.ready(100),"no evidence");still.sample(100,true);still.sample(600,true);still.sample(1100,true);still.sample(1600,true);
  check(still.ready(1600)&&!still.ready(2500),"stationary fresh only");still.sample(1700,false);check(!still.ready(1700),"motion clears");still.sample(2000,true);still.sample(3500,true);check(!still.ready(3500),"gap clears");
  byte[] eye=hex("AA 04 05 00 00 2E 09 64 00 10 03 02 00 00 F9");check(PassiveDisplays.parseEye(eye)!=null,"published Eye3 sample");
  PassiveDisplays pass=new PassiveDisplays();check(pass.feed(Arrays.copyOfRange(eye,0,7)).isEmpty()&&pass.feed(Arrays.copyOfRange(eye,7,15)).size()==1,"passive fragmented Eye3");
  byte[] gz=new byte[20];gz[0]=1;gz[1]=20;gz[2]=1;gz[8]=100;gz[12]=25;gz[13]=12;for(int i=0;i<19;i++)gz[19]^=gz[i];check(PassiveDisplays.parseGz3(gz).contains("25 km/h"),"GZ3 layout and XOR");gz[19]^=1;check(PassiveDisplays.parseGz3(gz)==null,"GZ3 invalid CRC");
  DiscoveryPolicy discovery=new DiscoveryPolicy();
  check(discovery.begin(0),"first discovery admitted");
  check(!discovery.begin(10),"rapid repeat rejected");
  check(discovery.begin(3000)&&discovery.begin(6000)&&discovery.begin(9000),"spaced scans allowed");
  check(!discovery.begin(12000)&&discovery.waitMs(12000)==18000,"rolling scanner quota");
  check(discovery.begin(30000),"window expiration");
  DiscoveryPolicy throttled=new DiscoveryPolicy();check(throttled.begin(100),"initial scan");
  throttled.failed(6,200);check(throttled.waitMs(201)==29999&&!throttled.begin(10000),"Android throttle cooldown");
  check(throttled.begin(30200),"Android cooldown expires");
  throttled.failed(3,30201);check(throttled.waitMs(33200)==0,"non-throttle error normal interval");
  check(DiscoveryPolicy.failure(2).contains("registrar")&&DiscoveryPolicy.failure(6).contains("30 s"),"actionable error text");
  check(DiscoveryPolicy.hint(0,0,false).contains("Bluetooth clássico")&&DiscoveryPolicy.hint(4,8,false).contains("4 anúncios"),"no-results diagnostic");
  check(DiscoveryPolicy.family("0000ffe0-0000-1000-8000-00805f9b34fb","").contains("FFE0"),"FFE0 transport hint");
  check(DiscoveryPolicy.family("0000d0ff-3c17-d293-8e48-14fe2e4da212","").contains("NAVEE"),"NAVEE candidate");
  check(DiscoveryPolicy.family("","Foston").contains("protocolo desconhecido"),"name not proof");
  check(DiscoveryPolicy.family("","Anonymous").isEmpty(),"unrecognized accepted, not identified");
  final java.util.ArrayList<SearchFlow.Stage> started=new java.util.ArrayList<>();
  final java.util.ArrayList<String> done=new java.util.ArrayList<>();
  final long[] ticket={0};final int[] stops={0};
  SearchFlow flow=new SearchFlow(new SearchFlow.Port(){
    public void stageStarted(long t,SearchFlow.Stage stage){ticket[0]=t;started.add(stage);}
    public void completed(String detail,boolean cancelled){done.add(detail+(cancelled?" CANCEL":" OK"));}
    public void cancelRadio(){stops[0]++;}
  });
  flow.start(true);check(flow.running()&&started.size()==1&&started.get(0)==SearchFlow.Stage.BLE,"one tap starts actual BLE port");
  long first=ticket[0];flow.start(true);check(started.size()==1,"duplicate tap doesn't start another scan");
  flow.finished(first,"one result");check(flow.stage()==SearchFlow.Stage.EXTENDED,"automatic extended stage");
  long second=ticket[0];flow.finished(first,"late callback");check(ticket[0]==second&&started.size()==2,"old BLE callback rejected");
  flow.finished(second,"unsupported");check(flow.stage()==SearchFlow.Stage.CLASSIC,"fallback classic even if BLE errors");
  flow.finished(ticket[0],"two results");check(!flow.running()&&done.size()==1&&done.get(0).contains("CLASSIC"),"completion visible");
  flow.start(false);check(started.get(started.size()-1)==SearchFlow.Stage.BLE,"standard mode");
  flow.finished(ticket[0],"none");check(flow.stage()==SearchFlow.Stage.CLASSIC,"skip unsupported extended");
  long old=ticket[0];flow.stop();check(!flow.running()&&stops[0]==1&&done.get(done.size()-1).contains("CANCEL"),"stop cancels radio");
  flow.finished(old,"late");check(!flow.running()&&stops[0]==1,"late completion cannot restart scan");
  flow.single(SearchFlow.Stage.CLASSIC);check(flow.stage()==SearchFlow.Stage.CLASSIC,"manual classic method");
  flow.finished(ticket[0],"error");check(!flow.running()&&done.get(done.size()-1).contains("error"),"manual failure completes with detail");

  check(TuyaFingerprint.strong(TuyaFingerprint.fromAd(hex("02 01 06 03 03 50 FD"))),"Tuya advertised service");
  check(TuyaFingerprint.strong(TuyaFingerprint.fromAd(hex("05 16 50 FD 49 00"))),"Tuya service data");
  check(TuyaFingerprint.fromAd(hex("05 FF D0 07 00 00"))==TuyaFingerprint.MANUFACTURER,"Tuya manufacturer only");
  check(!TuyaFingerprint.strong(TuyaFingerprint.fromAd(hex("05 FF D0 07 50 FD"))),"manufacturer payload not service");
  check(TuyaFingerprint.fromAd(hex("03 03 10 19"))==TuyaFingerprint.GATEWAY_SERVICE,"gateway candidate separate");
  check(TuyaFingerprint.fromAd(hex("07 16 50 FD"))==0,"truncated AD ignored");
  check(TuyaFingerprint.fromAd(hex("03 09 50 FD"))==0,"name bytes do not identify Tuya");
  check((TuyaFingerprint.fromAd(hex("03 03 50 FD"))&TuyaFingerprint.FD50_SEEN)!=0,"FD50 exact ad flag");
  check((TuyaFingerprint.fromAd(hex("03 03 01 A2"))&TuyaFingerprint.A201_SEEN)!=0,"A201 exact ad flag");
  check((TuyaFingerprint.fromAd(hex("05 FF D0 07 50 FD"))&TuyaFingerprint.FD50_SEEN)==0,"manufacturer payload not FD50 evidence");
  check(TuyaFingerprint.label(TuyaFingerprint.fromAd(hex("03 03 50 FD"))).contains("FD50"),"FD50 separately labelled");
  java.util.List<GattEvidence.Attribute> attrs=java.util.Arrays.asList(new GattEvidence.Attribute(TuyaFingerprint.FD50,TuyaFingerprint.WRITE,4),new GattEvidence.Attribute(TuyaFingerprint.FD50,TuyaFingerprint.NOTIFY,16));
  String evidence=GattEvidence.family(java.util.Arrays.asList(TuyaFingerprint.FD50),attrs);
  check(evidence.contains("TX/RX")&&evidence.contains("não comprovadas"),"FD50 pair observed, no auth claim");
  check(!GattEvidence.family(java.util.Arrays.asList(TuyaLocalProtocol.SERVICE),attrs).contains("2B11/2B10 presente"),"no cross-service pairing");
  check(GattEvidence.family(java.util.Collections.emptyList(),attrs).contains("não encontrados"),"service absent, no claim from characteristics");
  check(GattEvidence.inventory(java.util.Arrays.asList(TuyaFingerprint.FD50),attrs).contains(TuyaFingerprint.WRITE),"inventory includes observed characteristic");
  check(TuyaFingerprint.strong(TuyaFingerprint.fromUuid(TuyaFingerprint.NOTIFY)),"Tuya GATT characteristic");
  check(TuyaFingerprint.strong(TuyaFingerprint.fromAd(hex("11 07 FB 34 9B 5F 80 00 00 80 00 10 00 00 50 FD 00 00"))),"128-bit Tuya UUID");
  check(ConnectionPolicy.retry(133,false,false)&&ConnectionPolicy.retry(-1,false,false),"bounded establishment retry");
  check(!ConnectionPolicy.retry(133,true,false)&&!ConnectionPolicy.retry(133,false,true)&&!ConnectionPolicy.retry(5,false,false),"no retry after link, auth failure or retry");
  ParameterDraft draft=new ParameterDraft();check(draft.keys().size()==17,"all editable adjustment fields covered");
  draft.set("vesc_kmh","35,5");draft.set("sim_A","23");check(draft.invalid().isEmpty(),"valid comma and numeric fields");
  java.util.Map<String,String> snapshot=draft.snapshot();draft.set("vesc_kmh","70");check(snapshot.get("vesc_kmh").equals("35,5"),"snapshot independent");
  ParameterDraft restored=new ParameterDraft();check(restored.restore(snapshot)&&restored.get("vesc_kmh").equals("35,5")&&restored.get("sim_A").equals("23"),"load snapshot");
  java.util.Map<String,String> corrupt=new java.util.HashMap<>(snapshot);corrupt.put("vesc_kmh","NaN");check(!restored.restore(corrupt)&&restored.get("vesc_kmh").equals("35,5"),"invalid import atomic");
  corrupt.clear();corrupt.put("send_raw","abcd");check(!restored.restore(corrupt),"no commands in profile fields");
  check(!ParameterDraft.valid("hiboy_kmh","70")&&!ParameterDraft.valid("pares_polos","2.5")&&!ParameterDraft.valid("lab_A","101")&&ParameterDraft.valid("aviso_A",""),"bounds and empty draft");
  System.out.println("PASS: "+checks+" verificações de protocolo e simulação.");
 }
}
