package com.oficina.patinetetool;
import java.util.*;
/** Passive FFF7 notifications; no commands or password handling. */
final class KcqProtocol {
    static final String SERVICE=Protocols.shortUuid("fff0"), RX=Protocols.shortUuid("fff7");
    static int u(byte b){return b&255;}
    static final class Decoder {
        private byte[] buffer=new byte[0];
        List<byte[]> feed(byte[] data){
            if(data==null||buffer.length+data.length>4096){buffer=new byte[0];return Collections.emptyList();}
            byte[] a=Arrays.copyOf(buffer,buffer.length+data.length);System.arraycopy(data,0,a,buffer.length,data.length);
            List<byte[]> out=new ArrayList<>();int i=0;
            while(i<a.length){if(u(a[i])!=0xaa){i++;continue;}if(a.length-i<2)break;
                int kind=u(a[i+1]);if(kind!=0x55&&kind!=0x56&&kind!=0x57){i++;continue;}
                if(a.length-i<16)break;int x=0;for(int j=i+2;j<i+14;j++)x^=u(a[j]);
                if(x!=u(a[i+14])||u(a[i+15])!=0x5d){i++;continue;}
                out.add(Arrays.copyOfRange(a,i,i+16));i+=16;
            }buffer=Arrays.copyOfRange(a,i,a.length);return out;
        }
    }
    static Protocols.Sample sample(byte[] p){
        if(p.length!=16||u(p[1])!=0x55||u(p[8])>100)return null;
        int speed=u(p[2])|(u(p[3])<<8);if(speed>1500)return null;
        Protocols.Sample s=new Protocols.Sample();s.speed=speed/10.0;s.battery=u(p[8]);s.fault=u(p[9]);s.source="KCQ FFF7 (perfil experimental de telemetria)";return s;
    }
    static String gear(byte[] p){
        if(p.length!=16||u(p[1])!=0x56||u(p[5])>100||u(p[6])>100||u(p[7])>100)return "";
        return "Marchas lidas: "+u(p[5])+" / "+u(p[6])+" / "+u(p[7])+" km/h; início "+u(p[8])+" km/h";
    }
}
