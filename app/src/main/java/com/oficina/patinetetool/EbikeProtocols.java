package com.oficina.patinetetool;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Documented, strictly read-only profiles. A valid frame is evidence, not a hardware certification. */
final class EbikeProtocols {
    static final int BAFANG=7, KT=8, JN=9, CA_KMH=10, CA_MPH=11, SLCAN=12, FARDRIVER=13, MODBUS=14;
    static int baud(int m){return m==BAFANG?1200:m>=KT&&m<=CA_MPH?9600:0;}
    static int u(byte b){return b&255;}
    static int be(byte[] b,int p){return u(b[p])*256+u(b[p+1]);}
    static byte[] readBafang(int op){
        switch(op){
            case 0x51:return new byte[]{0x11,0x51,4,(byte)0xb0,5};
            case 0x52:case 0x53:case 0x54:return new byte[]{0x11,(byte)op};
            default:throw new IllegalArgumentException("Read-only Bafang");
        }
    }
    static boolean allowedBafang(byte[] b){for(int op=0x51;op<=0x54;op++)if(Arrays.equals(b,readBafang(op)))return true;return false;}
    static int payloadLength(int op){switch(op){case 0x51:return 16;case 0x52:return 24;case 0x53:return 11;case 0x54:return 6;default:return -1;}}
    static final class Event {
        final String label; final LinkedHashMap<String,String> fields=new LinkedHashMap<>();
        Protocols.Sample sample; int op=-1;
        Event(String label){this.label=label;}
        Event put(String k,Object v){fields.put(k,String.valueOf(v));return this;}
    }
    static String printable(byte[] b,int start,int n){
        for(int i=start;i<start+n;i++)if(u(b[i])<32||u(b[i])>126)return null;
        return new String(b,start,n,StandardCharsets.US_ASCII).trim();
    }
    static String bytesOf(byte[] b,int start,int n){return Protocols.hex(Arrays.copyOfRange(b,start,start+n));}
    static String pctList(byte[] b,int start,int n){StringJoiner j=new StringJoiner(", ");for(int i=start;i<start+n;i++)j.add(""+u(b[i]));return j.toString();}
    static String speed(int v){return v==255?"controlado pelo display":v+" km/h";}
    static Event bafang(byte[] f,int op){
        int n=payloadLength(op);
        if(n<0||f.length!=n+3||u(f[0])!=op||u(f[1])!=n)return null;
        int sum=0;for(int i=0;i<f.length-1;i++)sum+=u(f[i]);if((sum&255)!=u(f[f.length-1]))return null;
        byte[] b=Arrays.copyOfRange(f,2,2+n);
        Event e=new Event("Bafang UART • bloco "+Integer.toHexString(op).toUpperCase(Locale.ROOT));e.op=op;
        if(op==0x51){
            String vendor=printable(b,0,4),model=printable(b,4,4);
            if(vendor==null||model==null||vendor.isEmpty()||model.isEmpty()||u(b[15])==0)return null;
            e.put("Fabricante (51)",vendor).put("Modelo (51)",model).put("HW bytes (51)",bytesOf(b,8,2)).put("FW bytes (51)",bytesOf(b,10,4)).put("Código de tensão (51)",u(b[14])).put("Corrente máxima declarada (51)",u(b[15])+" A");
        }else if(op==0x52){
            e.put("Corte inferior (52)",u(b[0])+" V").put("Limite de corrente lido (52)",u(b[1])+" A").put("Assistência 0–9 corrente % (52)",pctList(b,2,10)).put("Assistência 0–9 velocidade % (52)",pctList(b,12,10)).put("Diâmetro (52)",u(b[22])/2.0+" pol").put("Medidor de velocidade bruto (52)",u(b[23]));
        }else if(op==0x53){
            e.put("Limite PAS lido (53)",speed(u(b[2]))).put("Corrente de partida PAS % (53)",u(b[3])).put("Corrente mantida PAS % (53)",u(b[10])).put("Bloco PAS completo (53)",Protocols.hex(b));
        }else{
            e.put("Limite acelerador lido (54)",speed(u(b[4]))).put("Corrente partida acelerador % (54)",u(b[5])).put("Bloco acelerador completo (54)",Protocols.hex(b));
        }
        return e.put("Quadro Bafang "+Integer.toHexString(op).toUpperCase(Locale.ROOT),Protocols.hex(f));
    }
    static boolean xor(byte[] f,int index){int x=0;for(int i=0;i<f.length;i++)if(i!=index)x^=u(f[i]);return x==u(f[index]);}
    static Event kt(byte[] f){
        if(f.length!=12||u(f[0])!=0x41||f[2]!=0||!xor(f,6))return null;
        return new Event("KT • quadro de controladora, variante XOR").put("KT bateria (código barras)",u(f[1])).put("KT período informado (ms)",be(f,3)).put("KT código de erro bruto",u(f[5])).put("KT flags",u(f[7])).put("Quadro KT RX",Protocols.hex(f));
    }
    static Event jn(byte[] f){
        if(f.length==20&&f[0]==1&&f[1]==20&&f[2]==1&&f[3]==2&&xor(f,19)){
            return new Event("JN/S866 • parâmetros anunciados pelo display").put("JN P06 roda",be(f,7)/10.0+" pol").put("JN P07 ímãs",u(f[6])).put("JN P08 limite anunciado",be(f,11)+" km/h").put("JN P14 corrente anunciada",u(f[13])+" A (tipo não confirmado)").put("JN P15 corte anunciado",be(f,14)/10.0+" V").put("JN PAS bruto",u(f[4])).put("Quadro JN TX display",Protocols.hex(f));
        }
        if(f.length==14&&f[0]==2&&f[1]==14&&f[2]==1&&xor(f,13)){
            Event e=new Event("JN/S866 • quadro da controladora").put("JN erro bruto",u(f[3])).put("JN flags brutas",u(f[4])).put("JN período bruto",be(f,8)).put("Quadro JN RX controlador",Protocols.hex(f));
            if(f[5]==0)e.put("JN corrente informada",be(f,6)/10.0+" A (tipo não confirmado)");
            return e;
        }
        return null;
    }
    static final String CA_HEADER="Ah\tV\tA\tS\tD\tDeg\tRPM\tHW\tNm\tThI\tThO\tAuxA\tAuxD\tFlgs";
    static Event ca(String line,boolean mph){
        String[] p=line.split("\t",-1);if(p.length!=14)return null;
        double[] d=new double[13];try{for(int i=0;i<13;i++){d[i]=Double.parseDouble(p[i].trim());if(!Double.isFinite(d[i]))return null;}}catch(NumberFormatException ex){return null;}
        if(d[1]<0||d[3]<0||p[13].length()>32||!p[13].matches("[0-9A-Za-z]+"))return null;
        Event e=new Event("Cycle Analyst 3.1 • telemetria").put("CA3 Ah",d[0]).put("CA3 distância (unidade do display)",d[4]).put("CA3 cadência pedal RPM",d[6]).put("CA3 flags",p[13]);
        Protocols.Sample s=new Protocols.Sample();s.source="CA3.1 • temperatura da sonda";s.voltage=d[1];s.batteryA=d[2];s.speed=d[3]*(mph?1.609344:1);s.temp=d[5];e.sample=s;return e;
    }
    static Event slcan(String line){
        if(line.length()<5)return null;
        char t=line.charAt(0);int idLen=t=='t'?3:t=='T'?8:0;
        if(idLen==0||line.length()<idLen+2||!line.substring(1).matches("[0-9A-Fa-f]+"))return null;
        long id=Long.parseLong(line.substring(1,1+idLen),16);
        if(id>(idLen==3?0x7ffL:0x1fffffffL))return null;
        char c=line.charAt(idLen+1);if(c<'0'||c>'8')return null;
        int n=c-'0',end=idLen+2+2*n;if(line.length()!=end&&line.length()!=end+4)return null;
        Event e=new Event("SLCAN • quadro CAN capturado").put("CAN último ID",line.substring(1,1+idLen).toUpperCase(Locale.ROOT)).put("CAN DLC",n).put("CAN dados",line.substring(idLen+2,end).toUpperCase(Locale.ROOT));
        if(line.length()==end+4)e.put("CAN timestamp bruto",line.substring(end));else e.put("CAN timestamp bruto","ausente");
        return e;
    }
    static int crcRtu(byte[] b,int n,int seed){
        int c=seed;for(int i=0;i<n;i++){c^=u(b[i]);for(int j=0;j<8;j++)c=(c&1)!=0?(c>>>1)^0xa001:c>>>1;}return c;
    }
    static boolean rtuCrc(byte[] b,int seed){int n=b.length;return n>=3&&crcRtu(b,n-2,seed)==(u(b[n-2])|(u(b[n-1])<<8));}
    static Event far(byte[] b){
        if(b.length!=16||u(b[0])!=0xaa||(u(b[1])&0xc0)!=0x80||(u(b[1])&0x3f)>=0x37||!rtuCrc(b,0x7f3c))return null;
        int id=u(b[1])&0x3f;
        return new Event("FarDriver • bloco de dados CRC válido").put("FarDriver ID "+id,bytesOf(b,2,12)).put("Último quadro FarDriver",Protocols.hex(b));
    }
    static Event modbus(byte[] b){
        if(b.length<7||u(b[0])<1||u(b[0])>247||(b[1]!=3&&b[1]!=4)||u(b[2])<2||u(b[2])%2!=0||u(b[2])>250||b.length!=u(b[2])+5||!rtuCrc(b,0xffff))return null;
        return new Event("Modbus RTU • resposta de leitura CRC válida").put("Modbus endereço",u(b[0])).put("Modbus função",u(b[1])).put("Modbus valores sem endereço de registrador",bytesOf(b,3,u(b[2]))).put("Último quadro Modbus",Protocols.hex(b));
    }
    static final class Decoder {
        byte[] rest=new byte[0];StringBuilder line=new StringBuilder();boolean lineInvalid=false,caHeader=false;
        void clear(){rest=new byte[0];line.setLength(0);lineInvalid=false;caHeader=false;}
        List<Event> feed(int mode,byte[] b,int expected){
            ArrayList<Event> out=new ArrayList<>();
            if(b.length>8192){clear();return out;}
            if(mode>=CA_KMH&&mode<=SLCAN){
                for(byte raw:b){int x=u(raw);if(x==10||x==13){
                    if(!lineInvalid&&line.length()>0){String l=line.toString();
                        if(mode==SLCAN){Event e=slcan(l);if(e!=null)out.add(e);}
                        else if(l.equals(CA_HEADER)){caHeader=true;out.add(new Event("Cycle Analyst • cabeçalho validado"));}
                        else if(caHeader){Event e=ca(l,mode==CA_MPH);if(e!=null)out.add(e);}
                    }line.setLength(0);lineInvalid=false;
                }else if(!lineInvalid){if((x==9||x>=32&&x<127)&&line.length()<512)line.append((char)x);else{line.setLength(0);lineInvalid=true;}}}
                return out;
            }
            if(mode==BAFANG&&payloadLength(expected)<0){rest=new byte[0];return out;}
            byte[] data=Arrays.copyOf(rest,rest.length+b.length);System.arraycopy(b,0,data,rest.length,b.length);
            int i=0;
            while(i<data.length){
                int x=u(data[i]),n=0;
                if(mode==BAFANG&&x==expected)n=payloadLength(expected)+3;
                else if(mode==KT&&x==0x41)n=12;
                else if(mode==JN&&x==1)n=20;
                else if(mode==JN&&x==2)n=14;
                else if(mode==FARDRIVER&&x==0xaa)n=16;
                else if(mode==MODBUS&&x>=1&&x<=247){
                    if(data.length-i<3)break;
                    int op=u(data[i+1]),count=u(data[i+2]);
                    if((op==3||op==4)&&count>=2&&count<=250&&count%2==0)n=count+5;
                }
                if(n==0){i++;continue;}
                if(data.length-i<2)break;
                if((mode==BAFANG&&u(data[i+1])!=n-3)||(mode==JN&&u(data[i+1])!=n)){i++;continue;}
                if(mode==FARDRIVER&&(u(data[i+1])&0xc0)!=0x80){i++;continue;}
                if(data.length-i<n)break;
                byte[] f=Arrays.copyOfRange(data,i,i+n);
                Event e=mode==BAFANG?bafang(f,expected):mode==KT?kt(f):mode==JN?jn(f):mode==FARDRIVER?far(f):modbus(f);
                if(e==null)i++;else{out.add(e);i+=n;}
            }
            rest=Arrays.copyOfRange(data,i,data.length);return out;
        }
    }
}
