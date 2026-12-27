package com.oficina.patinetetool;
import java.util.*;
public class KcqTests {
 static int checks=0;static void check(boolean b){checks++;if(!b)throw new AssertionError("KCQ check "+checks);}
 static byte[] hex(String s){return TuyaLocalProtocol.unhex(s.replace(" ",""));}
 public static void main(String[] args){
    byte[] p=hex("aa 55 4e 01 67 1c 02 00 64 00 08 4a 1a 00 0a 5d"),g=hex("aa 56 00 23 15 14 32 32 00 00 00 00 00 00 22 5d");
    KcqProtocol.Decoder d=new KcqProtocol.Decoder();check(d.feed(Arrays.copyOf(p,5)).isEmpty());List<byte[]> good=d.feed(Arrays.copyOfRange(p,5,16));check(good.size()==1);
    Protocols.Sample s=KcqProtocol.sample(good.get(0));check(s!=null&&s.speed==33.4&&s.battery==100&&s.fault==0);
    check(d.feed(g).size()==1);check(KcqProtocol.gear(g).contains("20 / 50 / 50"));
    p[4]^=1;check(d.feed(p).isEmpty());System.out.println("KCQ: "+checks+" verificações OK");
 }
}
