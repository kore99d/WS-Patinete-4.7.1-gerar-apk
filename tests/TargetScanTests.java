package com.oficina.patinetetool;
import java.util.*;
final class TargetScanTests {
 static int n=0;static void ck(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
 public static void main(String[] args){
  List<TargetScanPlan.Entry> p=TargetScanPlan.tuya();ck(p.size()==7,"seven OR alternatives");
  ck(p.get(0).kind==TargetScanPlan.Kind.MANUFACTURER&&p.get(0).value.equals("2000"),"official company");
  for(String u:new String[]{TuyaFingerprint.FD50,TuyaLocalProtocol.SERVICE,TuyaFingerprint.GATEWAY}){
   ck(p.stream().anyMatch(e->e.kind==TargetScanPlan.Kind.SERVICE&&e.value.equals(u)),"service "+u);
   ck(p.stream().anyMatch(e->e.kind==TargetScanPlan.Kind.SERVICE_DATA&&e.value.equals(u)),"service data "+u);
  }
  List<TargetScanPlan.Entry> all=TargetScanPlan.controllers();
  ck(all.size()==14,"broad known services");ck(all.stream().anyMatch(e->e.value.equals(BatteryProtocols.JBD_S)),"JBD filter");ck(all.stream().anyMatch(e->e.value.equals(Protocols.NUS)),"NUS filter");
  ck(TargetScanPlan.address("aa:bb:cc:dd:ee:ff").get(0).value.equals("AA:BB:CC:DD:EE:FF"),"known address");
  try{TargetScanPlan.address("x");throw new AssertionError("invalid address");}catch(IllegalArgumentException ok){n++;}
  final long[] t={0};final int[] completed={0},cancelled={0};
  SearchFlow f=new SearchFlow(new SearchFlow.Port(){
    public void stageStarted(long x,SearchFlow.Stage s){t[0]=x;}
    public void completed(String detail,boolean cancel){completed[0]++;if(cancel)cancelled[0]++;}
    public void cancelRadio(){}
  });
  f.targeted(true);ck(f.stage()==SearchFlow.Stage.TUYA,"targeted legacy");
  long old=t[0];f.finished(old,"none");ck(f.stage()==SearchFlow.Stage.TUYA_EXTENDED,"targeted extended");
  f.finished(old,"stale");ck(f.stage()==SearchFlow.Stage.TUYA_EXTENDED,"ignore stale");
  f.finished(t[0],"none");ck(f.stage()==SearchFlow.Stage.TUYA_INTENT,"alternate delivery");
  f.finished(t[0],"none");ck(!f.running()&&completed[0]==1,"bounded");
  f.targeted(false);f.finished(t[0],"none");ck(f.stage()==SearchFlow.Stage.TUYA_INTENT,"skip unsupported extended");
  f.stop();ck(!f.running()&&cancelled[0]==1,"user cancellation");
  f.single(SearchFlow.Stage.ADDRESS);ck(f.stage()==SearchFlow.Stage.ADDRESS,"manual known address");
  System.out.println("Target scan: "+n+" checks passed (selection and lifecycle logic, radio not tested).");
 }
}
