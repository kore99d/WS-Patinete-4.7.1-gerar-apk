package com.oficina.patinetetool;
import java.util.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** Independent, read-only JBD classic and Daly A5 codecs. No configuration or FET operations. */
final class BatteryProtocols {
    static final int JBD=5,DALY=6;
    static final String JBD_S=Protocols.shortUuid("ff00"),JBD_TX=Protocols.shortUuid("ff02"),JBD_RX=Protocols.shortUuid("ff01");
    static final String DALY_S=Protocols.shortUuid("fff0"),DALY_TX=Protocols.shortUuid("fff2"),DALY_RX=Protocols.shortUuid("fff1");
    static byte[] jbdRead(int reg){
        if(reg!=3&&reg!=4&&reg!=5)throw new IllegalArgumentException("Somente leitura JBD");
        int c=(-reg)&65535;return new byte[]{(byte)0xdd,(byte)0xa5,(byte)reg,0,(byte)(c>>8),(byte)c,0x77};
    }
    static byte[] dalyRead(int reg){
        if(reg!=0x90)throw new IllegalArgumentException("Somente leitura Daly 90");
        byte[] b=new byte[13];b[0]=(byte)0xa5;b[1]=0x40;b[2]=(byte)reg;b[3]=8;
        b[12]=(byte)((0xa5+0x40+reg+8)&255);return b;
    }
    static int u(byte x){return x&255;}
    static int u16(byte[] p,int i){return u(p[i])*256+u(p[i+1]);}
    static final class Decoder {
        private byte[] buf=new byte[0];final boolean jbd;
        Decoder(boolean jbd){this.jbd=jbd;}
        List<byte[]> feed(byte[] data){
            if(data==null||data.length>4096||buf.length+data.length>4096){buf=new byte[0];return Collections.emptyList();}
            byte[] a=Arrays.copyOf(buf,buf.length+data.length);System.arraycopy(data,0,a,buf.length,data.length);
            ArrayList<byte[]> out=new ArrayList<>();int pos=0;
            while(pos<a.length){
                int rem=a.length-pos;if(u(a[pos])!=(jbd?0xdd:0xa5)){pos++;continue;}
                if(rem<4)break;int len=u(a[pos+3]),total=jbd?len+7:13;
                if(!jbd&&len!=8){pos++;continue;}if(rem<total)break;
                int sum=0;boolean valid;
                if(jbd){for(int i=pos+2;i<pos+4+len;i++)sum+=u(a[i]);valid=u(a[pos+total-1])==0x77&&((-sum)&65535)==u16(a,pos+total-3);}
                else{for(int i=pos;i<pos+12;i++)sum+=u(a[i]);valid=(sum&255)==u(a[pos+12])&&u(a[pos+1])==1;}
                if(!valid){pos++;continue;}
                out.add(Arrays.copyOfRange(a,pos,pos+total));pos+=total;
            }
            buf=Arrays.copyOfRange(a,pos,a.length);return out;
        }
    }
    static int reg(byte[] f,boolean jbd){return u(f[jbd?1:2]);}
    static boolean jbdOk(byte[] f){return f.length>=7&&u(f[2])==0;}
    static Protocols.Sample jbdSample(byte[] frame){
        if(!jbdOk(frame)||reg(frame,true)!=3||frame.length<30)return null;
        byte[] p=Arrays.copyOfRange(frame,4,frame.length-3);int n=u(p[22]),cells=u(p[21]);int soc=u(p[19]);
        if(n>16||cells<1||cells>64||p.length<23+2*n||soc>100)return null;
        // Do not silently assume scaling on high-range variant identified by sentinel.
        int end=23+2*n;boolean highRange=p.length>end&&u(p[end])==0x88;
        Protocols.Sample s=new Protocols.Sample();s.voltage=u16(p,0)/100.0;s.batteryA=(short)u16(p,2)/(highRange?10.0:100.0);
        s.battery=soc;s.fault=u16(p,16);
        if(n>0){double max=-Double.MAX_VALUE;for(int i=0;i<n;i++)max=Math.max(max,(u16(p,23+2*i)-2731)/10.0);s.temp=max;}
        s.source="JBD BMS (temperatura bateria; corrente negativa=descarga)";return s;
    }
    static String jbdVersion(byte[] f){
        if(!jbdOk(f)||reg(f,true)!=5||f.length<=7)return "";
        String s=new String(f,4,f.length-7,StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}]","").trim();
        return s.length()>100?s.substring(0,100):s;
    }
    static String jbdCells(byte[] f){
        if(!jbdOk(f)||reg(f,true)!=4||(f.length-7)%2!=0||f.length<=7||f.length>135)return "";
        StringBuilder b=new StringBuilder();for(int i=4;i<f.length-3;i+=2){int v=u16(f,i);if(v>6000)return "";if(b.length()>0)b.append(" | ");b.append((i-4)/2+1).append(": ").append(String.format(Locale.US,"%.3f V",v/1000.0));}return b.toString();
    }
    static Protocols.Sample dalySample(byte[] f){
        if(f.length!=13||reg(f,false)!=0x90||u(f[3])!=8)return null;
        int soc=u16(f,10);if(soc>1000)return null;
        Protocols.Sample s=new Protocols.Sample();s.voltage=u16(f,4)/10.0;s.batteryA=(u16(f,8)-30000)/10.0;s.battery=soc/10.0;s.source="Daly BMS A5";return s;
    }
}
