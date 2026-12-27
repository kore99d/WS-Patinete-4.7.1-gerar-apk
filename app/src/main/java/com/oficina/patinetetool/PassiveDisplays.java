package com.oficina.patinetetool;
import java.util.*;
/** Passive display-to-controller frames. Observed settings, never ECU confirmation. */
final class PassiveDisplays {
    byte[] rest=new byte[0];
    void clear(){rest=new byte[0];}
    static String parseEye(byte[] b){
        if(b.length!=15||(b[0]&255)!=170||b[1]!=4||b[13]!=0)return null;
        int crc=0;for(int i=0;i<13;i++)crc^=b[i]&255;
        int power=b[7]&255,brake=b[10]&255;
        if(crc!=(b[14]&255)||power<5||power>100||brake>5)return null;
        return "Candidato Eye3 TX • seq "+(b[2]&255)+" • P8 "+power+"% • PA "+brake+" (display, não ECU)";
    }
    static String parseGz3(byte[] b){
        if(b.length!=20||b[0]!=1||b[1]!=20||b[2]!=1)return null;
        int crc=0;for(int i=0;i<19;i++)crc^=b[i]&255;
        int speed=b[12]&127,current=b[13]&31,diam=((b[7]&1)<<8)|(b[8]&255);
        if(crc!=(b[19]&255)||speed>100||current<1||current>20||diam<25||diam>500)return null;
        return "Candidato GZ3 TX • P08 "+speed+" km/h • P14 "+current+" A • roda "+diam/10.0+" pol (display, não ECU)";
    }
    List<String> feed(byte[] bytes){
        if(bytes.length>8192){clear();return Collections.emptyList();}
        byte[] data=Arrays.copyOf(rest,rest.length+bytes.length);System.arraycopy(bytes,0,data,rest.length,bytes.length);
        ArrayList<String> result=new ArrayList<>();int i=0;
        while(i<data.length){
            int x=data[i]&255,n=x==170?15:x==1?20:0;
            if(n==0){i++;continue;}
            if(data.length-i<2)break;
            if((x==170&&data[i+1]!=4)||(x==1&&data[i+1]!=20)){i++;continue;}
            if(data.length-i<n)break;
            byte[] p=Arrays.copyOfRange(data,i,i+n);String hint=x==170?parseEye(p):parseGz3(p);
            if(hint!=null){result.add(hint);i+=n;}else i++;
        }
        rest=Arrays.copyOfRange(data,i,data.length);return result;
    }
}
