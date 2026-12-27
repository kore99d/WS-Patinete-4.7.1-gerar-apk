package com.oficina.patinetetool;
import java.util.*;
import java.nio.charset.StandardCharsets;
public class EbikeTests{
    static int n=0;
    static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);n++;}
    static byte[] ascii(String v){return v.getBytes(StandardCharsets.US_ASCII);}
    static byte[] frame(int op,byte[] p){byte[] b=new byte[p.length+3];b[0]=(byte)op;b[1]=(byte)p.length;System.arraycopy(p,0,b,2,p.length);int x=0;for(int i=0;i<b.length-1;i++)x+=b[i]&255;b[b.length-1]=(byte)x;return b;}
    static void xor(byte[] b,int pos){int x=0;for(int i=0;i<b.length;i++)if(i!=pos)x^=b[i]&255;b[pos]=(byte)x;}
    public static void main(String[] args){
        check(EbikeProtocols.baud(7)==1200,"Bafang baud");check(EbikeProtocols.baud(8)==9600,"KT baud");
        for(int i=0x51;i<=0x54;i++)check(EbikeProtocols.allowedBafang(EbikeProtocols.readBafang(i)),"read allowed");
        check(!EbikeProtocols.allowedBafang(new byte[]{0x16,0x52}),"reject write");
        check(!EbikeProtocols.allowedBafang(new byte[]{0x11,0x51}),"reject incomplete");
        byte[] id=frame(0x51,new byte[]{'H','Z','X','T','S','Z','Z','6',2,2,2,0,1,1,1,20});
        EbikeProtocols.Decoder d=new EbikeProtocols.Decoder();
        check(d.feed(7,Arrays.copyOfRange(id,0,5),0x51).isEmpty(),"fragment");
        List<EbikeProtocols.Event> r=d.feed(7,Arrays.copyOfRange(id,5,id.length),0x51);
        check(r.size()==1&&r.get(0).fields.get("Modelo (51)").equals("SZZ6"),"identity");
        byte[] bad=id.clone();bad[8]^=1;check(d.feed(7,bad,0x51).isEmpty(),"checksum");
        check(d.feed(7,id,0x52).isEmpty(),"unexpected opcode");
        byte[] basic=new byte[24];basic[0]=41;basic[1]=25;basic[22]=52;
        check(EbikeProtocols.bafang(frame(0x52,basic),0x52).fields.get("Limite de corrente lido (52)").equals("25 A"),"basic");
        byte[] pas=new byte[11];pas[2]=(byte)255;check(EbikeProtocols.bafang(frame(0x53,pas),0x53).fields.get("Limite PAS lido (53)").contains("display"),"PAS");
        byte[] throttle=new byte[6];throttle[4]=25;check(EbikeProtocols.bafang(frame(0x54,throttle),0x54).fields.get("Limite acelerador lido (54)").equals("25 km/h"),"throttle");
        byte[] kt={0x41,16,0,0,(byte)139,0,0,2,13,0,0,0};xor(kt,6);d.clear();
        check(d.feed(8,Arrays.copyOfRange(kt,0,3),-1).isEmpty(),"KT fragment");
        check(d.feed(8,Arrays.copyOfRange(kt,3,12),-1).size()==1,"KT valid synthetic");
        kt[6]^=1;check(EbikeProtocols.kt(kt)==null,"KT checksum");
        byte[] jn=new byte[20];jn[0]=1;jn[1]=20;jn[2]=1;jn[3]=2;jn[8]=100;jn[12]=25;jn[13]=12;xor(jn,19);
        check(EbikeProtocols.jn(jn).fields.get("JN P08 limite anunciado").equals("25 km/h"),"JN display");
        jn[19]^=1;check(EbikeProtocols.jn(jn)==null,"JN checksum");
        byte[] ctl=new byte[14];ctl[0]=2;ctl[1]=14;ctl[2]=1;ctl[7]=15;xor(ctl,13);
        check(EbikeProtocols.jn(ctl).fields.get("JN corrente informada").startsWith("1.5"),"JN current");
        String row="5.542\t37.28\t0.05\t10.00\t11.58\t31.2\t0.0\t0\t0.2\t0.82\t1.00\t82.4\t75.0\t1";
        d.clear();check(d.feed(10,ascii(row+"\r\n"),-1).isEmpty(),"CA header required");
        check(d.feed(10,ascii(EbikeProtocols.CA_HEADER+"\n"),-1).size()==1,"CA header valid");
        r=d.feed(10,ascii(row+"\r\n"),-1);check(r.size()==1&&r.get(0).sample.voltage==37.28,"CA voltage");
        check(r.get(0).sample.speed==10&&Double.isNaN(r.get(0).sample.rpm),"CA no false RPM");
        check(Math.abs(EbikeProtocols.ca(row,true).sample.speed-16.09344)<1e-6,"CA mph");
        check(EbikeProtocols.ca(row.replace("37.28","NaN"),false)==null,"CA NaN rejection");
        check(EbikeProtocols.slcan("t10021133").fields.get("CAN dados").equals("1133"),"CAN standard");
        check(EbikeProtocols.slcan("T1FFFFFFF1AAFFFF")!=null,"CAN extended timestamp");
        check(EbikeProtocols.slcan("t8000")==null,"CAN ID max");
        check(EbikeProtocols.slcan("t100211")==null,"CAN malformed length");
        check(EbikeProtocols.slcan("T200000000")==null,"extended ID max");
        d.clear();check(d.feed(12,ascii("t1002"),-1).isEmpty(),"CAN fragment");check(d.feed(12,ascii("1133\r"),-1).size()==1,"CAN joined");
        byte[] crcVector={(byte)0xaa,(byte)0xc6,(byte)0xa0,(byte)0xa0,(byte)0x88,5,4,(byte)0xcc};
        check(EbikeProtocols.rtuCrc(crcVector,0x7f3c),"FarDriver published CRC vector");
        check(!EbikeProtocols.allowedBafang(crcVector),"no outgoing FarDriver command");
        byte[] far=new byte[16];far[0]=(byte)0xaa;far[1]=(byte)0x81;int fc=EbikeProtocols.crcRtu(far,14,0x7f3c);far[14]=(byte)fc;far[15]=(byte)(fc>>8);
        check(EbikeProtocols.far(far)!=null,"FarDriver synthetic frame");d.clear();
        check(d.feed(13,Arrays.copyOf(far,8),-1).isEmpty(),"FarDriver fragmentation");check(d.feed(13,Arrays.copyOfRange(far,8,16),-1).size()==1,"FarDriver complete");
        far[15]^=1;check(EbikeProtocols.far(far)==null,"FarDriver corrupt");
        byte[] mb={1,3,2,0,42,0,0};int mc=EbikeProtocols.crcRtu(mb,5,0xffff);mb[5]=(byte)mc;mb[6]=(byte)(mc>>8);
        check(EbikeProtocols.modbus(mb)!=null,"RTU read response");
        d.clear();check(d.feed(14,mb,-1).size()==1,"RTU decoder");mb[1]=6;check(EbikeProtocols.modbus(mb)==null,"reject RTU write");
        System.out.println("EbikeTests: "+n+" checks passed");
    }
}
