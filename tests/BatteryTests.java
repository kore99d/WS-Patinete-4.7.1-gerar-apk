package com.oficina.patinetetool;
import java.util.*;
public final class BatteryTests {
    static int n=0;static void check(boolean b,String s){n++;if(!b)throw new AssertionError(s);}
    static byte[] jbd(int reg,byte[] p){byte[] f=new byte[p.length+7];f[0]=(byte)0xdd;f[1]=(byte)reg;f[3]=(byte)p.length;System.arraycopy(p,0,f,4,p.length);int sum=p.length;for(byte b:p)sum+=b&255;int c=-sum;f[f.length-3]=(byte)(c>>8);f[f.length-2]=(byte)c;f[f.length-1]=0x77;return f;}
    public static void main(String[] a){
        check(Protocols.hex(BatteryProtocols.jbdRead(3)).equals("DD A5 03 00 FF FD 77"),"JBD read request");
        check(Protocols.hex(BatteryProtocols.dalyRead(0x90)).equals("A5 40 90 08 00 00 00 00 00 00 00 00 7D"),"Daly read request");
        byte[] p=new byte[25];p[0]=14;p[1]=16;p[2]=(byte)0xff;p[3]=0x38;p[19]=80;p[21]=10;p[22]=1;p[23]=0x0b;p[24]=(byte)0xa5;
        byte[] f=jbd(3,p);BatteryProtocols.Decoder d=new BatteryProtocols.Decoder(true);
        check(d.feed(Arrays.copyOf(f,12)).isEmpty(),"fragment");check(d.feed(Arrays.copyOfRange(f,12,f.length)).size()==1,"reassemble");
        Protocols.Sample s=BatteryProtocols.jbdSample(f);check(s!=null&&s.voltage==36&&s.batteryA==-2&&s.battery==80,"sample");
        byte[] bad=f.clone();bad[7]^=1;check(d.feed(bad).isEmpty(),"CRC reject");
        check(BatteryProtocols.jbdCells(jbd(4,new byte[]{0x0c,(byte)0xe4})).contains("3.300"),"cells");
        check(BatteryProtocols.jbdVersion(jbd(5,new byte[]{65,66})).equals("AB"),"version");
        byte[] x={ (byte)0xa5,1,(byte)0x90,8,1,(byte)0x68,0,0,0x75,0x30,3,0x20,0};int sum=0;for(int i=0;i<12;i++)sum+=x[i]&255;x[12]=(byte)sum;
        BatteryProtocols.Decoder daly=new BatteryProtocols.Decoder(false);check(daly.feed(x).size()==1,"Daly checksum");s=BatteryProtocols.dalySample(x);check(s!=null&&s.voltage==36&&s.batteryA==0&&s.battery==80,"Daly telemetry");
        try{BatteryProtocols.jbdRead(0xfb);throw new AssertionError("write admitted");}catch(IllegalArgumentException ok){n++;}
        try{BatteryProtocols.dalyRead(0x93);throw new AssertionError("unsupported command");}catch(IllegalArgumentException ok){n++;}
        String k=GattIdentity.key(Protocols.shortUuid("180a"),Protocols.shortUuid("2a26"));check(k.equals("Firmware BLE"),"SIG firmware");check(GattIdentity.key(Protocols.shortUuid("fff0"),Protocols.shortUuid("2a26")).isEmpty(),"service guard");
        check(GattIdentity.value("Bateria do dispositivo BLE (%)",new byte[]{101}).isEmpty(),"invalid battery");
        System.out.println("Bateria + identidade: "+n+" verificações OK");
    }
}
