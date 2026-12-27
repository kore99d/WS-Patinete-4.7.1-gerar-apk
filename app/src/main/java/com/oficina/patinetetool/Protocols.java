package com.oficina.patinetetool;
import java.nio.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Transport-independent codecs; active frames restricted to documented configuration. */
final class Protocols {
    static final String NUS="6e400001-b5a3-f393-e0a9-e50e24dcca9e", NUS_TX="6e400002-b5a3-f393-e0a9-e50e24dcca9e", NUS_RX="6e400003-b5a3-f393-e0a9-e50e24dcca9e";
    static String shortUuid(String s){return "0000"+s+"-0000-1000-8000-00805f9b34fb";}
    static String hex(byte[] x){StringBuilder b=new StringBuilder();for(byte v:x){if(b.length()>0)b.append(' ');b.append(String.format(Locale.ROOT,"%02X",v&255));}return b.toString();}
    static int u(byte v){return v&255;}
    static int crc(byte[] a){int c=0;for(byte b:a){c^=u(b)<<8;for(int i=0;i<8;i++)c=((c&0x8000)!=0?(c<<1)^0x1021:c<<1)&65535;}return c;}
    static int crcModbus(byte[] a){int c=0xffff;for(byte b:a){c^=u(b);for(int i=0;i<8;i++)c=(c&1)!=0?(c>>>1)^0xa001:c>>>1;}return c&65535;}
    static String passiveHint(byte[] b){
        if(b.length>=2&&u(b[0])==0x55&&u(b[1])==0xaa)return "Cabeçalho candidato 55 AA (não prova modelo)";
        if(b.length>=2&&u(b[0])==0x5a&&u(b[1])==0xa5)return "Cabeçalho candidato 5A A5 (não confirma autenticação)";
        if(b.length>=5&&u(b[0])==0xab){
            int crc=crcModbus(Arrays.copyOf(b,b.length-2));
            if(crc==(u(b[b.length-2])|(u(b[b.length-1])<<8)))return "Quadro candidato Hiboy: CRC16/MODBUS compatível (não prova comando)";
        }
        return "";
    }
    static byte[] vescRead(int command){if(command!=0&&command!=4&&command!=91)throw new IllegalArgumentException("Leitura apenas");byte[] p={(byte)command};int c=crc(p);return new byte[]{2,1,p[0],(byte)(c>>8),(byte)c,3};}
    static byte[] vescConfig(VescLimits target,VescLimits baseline){
        if(target==null||!target.allowedWithin(baseline))throw new IllegalArgumentException("Configuração acima dos limites originais");
        byte[] p=target.payload();int c=crc(p);byte[] frame=new byte[p.length+5];frame[0]=2;frame[1]=(byte)p.length;
        System.arraycopy(p,0,frame,2,p.length);frame[frame.length-3]=(byte)(c>>8);frame[frame.length-2]=(byte)c;frame[frame.length-1]=3;return frame;
    }
    static byte[] m365Parking(boolean lock){
        byte[] p={0x55,(byte)0xaa,4,0x20,3,(byte)(lock?0x70:0x71),1,0,0,0};
        int c=0;for(int i=2;i<8;i++)c+=u(p[i]);c^=65535;p[8]=(byte)c;p[9]=(byte)(c>>8);return p;
    }
    static byte[] hiboyLimit(int kmh){
        if(kmh<5||kmh>25)throw new IllegalArgumentException("Somente faixa métrica documentada");
        byte[] p={(byte)0xab,0,10,(byte)0x82,3,6,0x10,(byte)kmh,0,0};
        int c=crcModbus(Arrays.copyOf(p,8));p[8]=(byte)c;p[9]=(byte)(c>>8);return p;
    }
    static int m365ParkingStatus(byte[] p){
        if(p.length!=35||u(p[0])!=0x23||p[1]!=1||u(p[2])!=0xb0||p[8]!=0)return -1;
        int f=u(p[7]);return f==0?0:(f==2||f==6)?1:-1;
    }
    static byte[] m365Read(int addr,int reg,int count){
        if(!((addr==0x20&&((reg==0x1a&&count==2)||(reg==0xb0&&count==32)||(reg==0x10&&count==14)))||(addr==0x22&&reg==0x31&&count==10)))throw new IllegalArgumentException("Registro não autorizado");
        byte[] p={0x55,(byte)0xaa,3,(byte)addr,1,(byte)reg,(byte)count,0,0};
        int c=0;for(int i=2;i<7;i++)c+=u(p[i]);c=(c^65535)&65535;p[7]=(byte)c;p[8]=(byte)(c>>8);return p;
    }
    static final class Decoder {
        final boolean vesc; byte[] buf=new byte[0]; int invalid=0;
        Decoder(boolean vesc){this.vesc=vesc;}
        List<byte[]> feed(byte[] in){
            if(in.length>8192||buf.length+in.length>8192){buf=new byte[0];invalid++;return Collections.emptyList();}
            byte[] x=Arrays.copyOf(buf,buf.length+in.length);System.arraycopy(in,0,x,buf.length,in.length);
            List<byte[]> out=new ArrayList<>();int i=0;
            while(i<x.length){
                int a=u(x[i]), rem=x.length-i, h,len,total;
                if(vesc){
                    if(a!=2&&a!=3){i++;continue;}h=a==2?2:3;if(rem<h)break;
                    len=a==2?u(x[i+1]):(u(x[i+1])<<8)|u(x[i+2]);if(len<1||len>1024){i++;invalid++;continue;}
                    total=h+len+3;if(rem<total)break;
                    byte[] p=Arrays.copyOfRange(x,i+h,i+h+len);
                    if(x[i+total-1]!=3||crc(p)!=((u(x[i+total-3])<<8)|u(x[i+total-2]))){i++;invalid++;continue;}
                    out.add(p);
                }else{
                    if(a!=0x55){i++;continue;}if(rem<2)break;if(u(x[i+1])!=0xaa){i++;continue;}
                    if(rem<3)break;len=u(x[i+2]);if(len<2){i++;invalid++;continue;}total=len+6;if(rem<total)break;
                    int sum=0;for(int j=i+2;j<i+total-2;j++)sum+=u(x[j]);int chk=(sum^65535)&65535;
                    if(chk!=(u(x[i+total-2])|(u(x[i+total-1])<<8))){i++;invalid++;continue;}
                    out.add(Arrays.copyOfRange(x,i+3,i+total-2)); // addr,type,reg,data
                }
                i+=total;
            }
            buf=Arrays.copyOfRange(x,i,x.length);return out;
        }
        void clear(){buf=new byte[0];}
    }
    // Unknown values are NaN, never plausible fabricated zeros.
    static final class Sample {
        double voltage=Double.NaN,batteryA=Double.NaN,motorA=Double.NaN,temp=Double.NaN,tempMotor=Double.NaN,erpm=Double.NaN,rpm=Double.NaN,speed=Double.NaN,battery=Double.NaN;
        int fault=-1; long at=System.currentTimeMillis();
        String source="";
        Sample copy(){Sample s=new Sample();s.voltage=voltage;s.batteryA=batteryA;s.motorA=motorA;s.temp=temp;s.tempMotor=tempMotor;s.erpm=erpm;s.rpm=rpm;s.speed=speed;s.battery=battery;s.fault=fault;s.at=at;s.source=source;return s;}
    }
    static Sample vescValues(byte[] p,double wheel,double gear,int poles){
        if(p.length<29||p[0]!=4)return null;
        ByteBuffer b=ByteBuffer.wrap(p).order(ByteOrder.BIG_ENDIAN);
        Sample s=new Sample();s.temp=b.getShort(1)/10.0;s.tempMotor=b.getShort(3)/10.0;s.motorA=b.getInt(5)/100.0;s.batteryA=b.getInt(9)/100.0;s.erpm=b.getInt(23);s.voltage=b.getShort(27)/10.0;
        if(p.length>=54)s.fault=u(p[53]); // four energy counters + two tachometer int32s after voltage
        if(poles>0&&wheel>0&&gear>0){s.rpm=s.erpm/poles;s.speed=s.rpm/gear*Math.PI*wheel*.0254*60/1000;}
        s.source="VESC";return s;
    }
    static Sample m365Values(byte[] p){
        if(p.length!=35||u(p[0])!=0x23||p[1]!=1||u(p[2])!=0xb0)return null;
        ByteBuffer b=ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN);Sample s=new Sample();
        s.battery=b.getShort(3+8)&65535;s.speed=b.getShort(3+10)/1000.0;s.temp=b.getShort(3+22)/10.0;s.fault=b.getShort(3)&65535;s.source="M365 legado";return s;
    }
    static Sample m365Bms(byte[] p){
        if(p.length!=13||u(p[0])!=0x25||p[1]!=1||p[2]!=0x31)return null;
        ByteBuffer b=ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN);Sample s=new Sample();
        s.battery=b.getShort(5)&65535;s.batteryA=b.getShort(7)/100.0;s.voltage=(b.getShort(9)&65535)/100.0;s.source="M365 BMS";return s;
    }
    static double rpm(double kmh,double wheel,double gear){if(!Double.isFinite(kmh)||!Double.isFinite(wheel)||!Double.isFinite(gear)||wheel<=0||gear<=0)throw new IllegalArgumentException();return kmh*1000/(60*Math.PI*wheel*.0254)*gear;}
    static byte[] ascii(String s){return s.getBytes(StandardCharsets.US_ASCII);}
}
