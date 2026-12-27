package com.oficina.patinetetool;

import java.util.*;
import java.nio.charset.StandardCharsets;

public final class TuyaLocalTests {
    static int count=0;
    static void check(boolean ok,String message){count++;if(!ok)throw new AssertionError(message);}
    static byte[] b(int... n){byte[] a=new byte[n.length];for(int i=0;i<n.length;i++)a[i]=(byte)n[i];return a;}
    static byte[] aggregate(List<byte[]> chunks){TuyaLocalProtocol.Receiver r=new TuyaLocalProtocol.Receiver();byte[] last=null;for(byte[] x:chunks){check(x.length<=20,"chunk MTU");byte[] e=r.feed(x);if(e!=null)last=e;}return last;}
    static class Fake implements TuyaLocalSession.Port {
        List<byte[]> sent;final ArrayList<Runnable> timers=new ArrayList<>();TuyaLocalProtocol.Credentials saved;boolean reconnect,online,fail;List<TuyaLocalProtocol.Point> points;
        public boolean send(List<byte[]> x){sent=x;return true;}
        public void later(Runnable r,long ms){timers.add(r);}
        public boolean save(TuyaLocalProtocol.Credentials c){saved=c;return true;}
        public void reconnect(){reconnect=true;}
        public void state(String s){}
        public void points(List<TuyaLocalProtocol.Point> p){points=p;}
        public void authenticated(String fw){online=true;}
        public void failed(String message){fail=true;}
        TuyaLocalProtocol.Frame read(int flag,byte[] k)throws Exception{return TuyaLocalProtocol.decode(aggregate(sent),flag,k);}
        void response(TuyaLocalSession s,int flag,int seq,int reply,int cmd,byte[] d,byte[] k)throws Exception{
            for(byte[] x:TuyaLocalProtocol.chunks(TuyaLocalProtocol.envelope(flag,seq,reply,cmd,d,k,new byte[16])))s.receive(x);
        }
    }
    public static void main(String[] args)throws Exception{
        byte[] ascii="123456789".getBytes(StandardCharsets.US_ASCII);check(TuyaLocalProtocol.crc(ascii,ascii.length)==0x4b37,"MODBUS");
        byte[] rawKey=TuyaLocalProtocol.unhex("00ff80123456"), key=TuyaLocalProtocol.md5(rawKey);
        byte[] iv=new byte[16];for(int i=0;i<16;i++)iv[i]=(byte)i;
        byte[] e=TuyaLocalProtocol.envelope(4,1,0,0,new byte[0],key,iv);
        check(TuyaLocalProtocol.hex(e).equals("04000102030405060708090a0b0c0d0e0fe462ed34856e4e374480c793284e9d98"),"independent OpenSSL AES vector");
        byte[] prod="newmodel".getBytes(StandardCharsets.US_ASCII),adkey=TuyaLocalProtocol.md5(prod),id="testidentity0001".getBytes(StandardCharsets.US_ASCII);
        byte[] man=TuyaLocalProtocol.concat(b(0,3,0,0,0,0),TuyaLocalProtocol.aes(true,adkey,adkey,id));
        TuyaLocalProtocol.Identity i=TuyaLocalProtocol.identity(man,TuyaLocalProtocol.concat(b(0),prod));check(i!=null&&!i.bound&&i.uuid.equals("testidentity0001"),"identity");
        man[0]=(byte)128;TuyaLocalProtocol.Identity boundId=TuyaLocalProtocol.identity(man,TuyaLocalProtocol.concat(b(0),prod));
        try{TuyaLocalProtocol.Credentials.fresh(boundId);throw new AssertionError("bound");}catch(IllegalArgumentException expected){count++;}
        TuyaLocalProtocol.Credentials c=new TuyaLocalProtocol.Credentials(i.uuid,i.product,"abcdefghijklmnopqrstuv",rawKey,false,false);
        Fake f=new Fake();TuyaLocalSession s=new TuyaLocalSession(f,c);s.open(true);check(f.read(0,null).command==0,"plain info");
        f.timers.remove(0).run();check(f.saved.attempted&&!f.saved.verified,"saved before bind");check(f.read(0,null).command==1,"pair");check(Arrays.equals(f.read(0,null).data,c.pair()),"pair payload");
        f.timers.remove(0).run();check(f.reconnect&&!f.online,"fresh reconnect mandatory");
        Fake verify=new Fake();TuyaLocalSession auth=new TuyaLocalSession(verify,f.saved);auth.open(false);check(verify.read(4,c.login()).command==0,"encrypted info");
        byte[] info=new byte[46];info[0]=9;info[1]=3;info[2]=3;info[3]=1;info[5]=1;byte[] rand=b(1,2,3,4,5,6);System.arraycopy(rand,0,info,6,6);
        verify.response(auth,4,10,99,0,info,c.login());check(!verify.online&&auth.stage==TuyaLocalSession.Stage.VERIFY_INFO,"reject wrong reply");
        verify.response(auth,4,10,1,0,info,c.login());byte[] sk=c.session(rand);check(verify.read(5,sk).command==1&&!verify.online,"authenticated pair required");
        verify.response(auth,5,11,2,1,b(2),sk);check(auth.online()&&verify.online&&verify.saved.verified,"authenticated");
        check(verify.read(5,sk).command==3,"query only");
        verify.response(auth,5,12,3,3,b(0),sk);
        verify.response(auth,5,13,0,0x8001,b(7,2,4,0xff,0xff,0xff,0xec,8,1,1,1),sk);
        check(verify.points.size()==2&&verify.points.get(0).value.equals("-20")&&verify.points.get(1).value.equals("true"),"DP parser signed value");check(verify.read(5,sk).reply==13,"ack");
        byte[] bad=e.clone();bad[bad.length-1]^=1;try{TuyaLocalProtocol.decode(bad,4,key);throw new AssertionError("corruption accepted");}catch(IllegalArgumentException expected){count++;}
        TuyaLocalProtocol.Receiver r=new TuyaLocalProtocol.Receiver();List<byte[]> chunks=TuyaLocalProtocol.chunks(e);check(r.feed(chunks.get(1))==null,"out of order");
        check(Arrays.equals(aggregate(chunks),e),"reassembly");
        try{TuyaLocalProtocol.points(b(1,2,4,1),0);throw new AssertionError("truncation");}catch(IllegalArgumentException expected){count++;}
        Fake timeout=new Fake();TuyaLocalSession failed=new TuyaLocalSession(timeout,f.saved);failed.open(false);timeout.timers.get(0).run();check(timeout.fail&&!failed.online(),"timeout fails closed");
        System.out.println("Tuya local: "+count+" assertions passed (protocol + virtual device, not physical BLE).");
    }
}
