package com.oficina.patinetetool;
import java.util.*;

public final class TuyaV4Tests {
    static int count;
    static void check(boolean yes,String message){count++;if(!yes)throw new AssertionError(message);}
    static byte[] b(int... a){byte[] v=new byte[a.length];for(int i=0;i<a.length;i++)v[i]=(byte)a[i];return v;}
    static final TuyaV4Protocol.Credentials CREDS=new TuyaV4Protocol.Credentials("factorytest00001","ABCDEFGHIJKLMNOP","testdevice000000000001");
    static final byte[] NONCE=b(1,2,3,4,5,6);
    static final byte[] SESSION=CREDS.session(NONCE);
    static byte[] info(){byte[] p=new byte[77];p[0]=1;p[1]=7;p[2]=4;p[3]=2;p[5]=1;System.arraycopy(NONCE,0,p,6,6);System.arraycopy(CREDS.virtualId(),0,p,55,22);return p;}
    static byte[] aggregate(List<byte[]> list){
        TuyaV4Protocol.Receiver r=new TuyaV4Protocol.Receiver();byte[] out=null;for(byte[] x:list){check(x.length<=20,"fragment size");byte[] v=r.feed(x);if(v!=null)out=v;}return out;
    }
    static class Fake implements TuyaV4Session.Port{
        final List<List<byte[]>> messages=new ArrayList<>();final List<Runnable> timers=new ArrayList<>();
        boolean auth,failed;String why="";List<TuyaLocalProtocol.Point> points;int reports;
        public boolean send(List<byte[]> p){messages.add(p);return true;}
        public void later(Runnable r,long ms){timers.add(r);}
        public void state(String s){}
        public void points(List<TuyaLocalProtocol.Point> p){points=p;reports++;}
        public void authenticated(String fw){auth=true;}
        public void failed(String s){failed=true;why=s;}
        TuyaLocalProtocol.Frame last(int f,byte[] k)throws Exception{return TuyaLocalProtocol.decode(aggregate(messages.get(messages.size()-1)),f,k);}
        void reply(TuyaV4Session s,int flag,int seq,int rep,int cmd,byte[] d,byte[] k)throws Exception{
            byte[] e=TuyaLocalProtocol.envelope(flag,seq,rep,cmd,d,k,new byte[16]);for(byte[] x:TuyaV4Protocol.chunks(e,seq))s.receive(x);
        }
    }
    static TuyaV4Session start(Fake f){TuyaV4Session s=new TuyaV4Session(f,CREDS);s.open();return s;}
    static void confirm(Fake f,TuyaV4Session s)throws Exception{
        f.reply(s,4,1,1,0,info(),CREDS.login());check(s.stage==TuyaV4Session.Stage.PAIR,"info accepted");
        f.reply(s,5,2,2,1,b(2),SESSION);check(s.online()&&f.auth,"pair accepted");
    }
    public static void main(String[] args)throws Exception{
        byte[] e=TuyaLocalProtocol.envelope(4,1,0,0,b(0,20),CREDS.login(),b(0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15));
        check(TuyaLocalProtocol.hex(e).equals("04000102030405060708090a0b0c0d0e0f58f2f5ac64f788ebc35bee385d0d4487"),"independent OpenSSL AES+CRC fixture");
        List<byte[]> chunks=TuyaV4Protocol.chunks(e,1);check((chunks.get(0)[2]&255)==0x41,"v4 header");check(Arrays.equals(aggregate(chunks),e),"fragment reassembly");
        TuyaV4Protocol.Receiver rx=new TuyaV4Protocol.Receiver();check(rx.feed(chunks.get(1))==null,"no orphan");
        byte[] big=TuyaLocalProtocol.envelope(5,4,0,0,b(0),SESSION,new byte[16]);check(Arrays.equals(aggregate(TuyaV4Protocol.chunks(big,4)),big),"second envelope");
        check(CREDS.pair().length==44,"44-byte pairing");
        check(CREDS.virtualId().length==22,"virtual ID field");
        Fake f=new Fake();TuyaV4Session s=start(f);
        TuyaLocalProtocol.Frame req=f.last(4,CREDS.login());check(req.command==0&&req.sequence==1&&Arrays.equals(req.data,b(0,20)),"v4 device info MTU");
        f.reply(s,4,1,99,0,info(),CREDS.login());check(s.stage==TuyaV4Session.Stage.INFO&&f.messages.size()==1,"uncorrelated info");
        f.reply(s,4,1,1,0,info(),CREDS.login());TuyaLocalProtocol.Frame pair=f.last(5,SESSION);check(pair.command==1&&Arrays.equals(pair.data,CREDS.pair())&&!s.online(),"pair only after verified info");
        f.reply(s,5,2,2,1,b(2),SESSION);check(s.online()&&f.auth,"authenticated");
        req=f.last(5,SESSION);check(req.command==3&&req.data.length==0,"read query");
        byte[] report=b(0,0,0,0,1,0,0,7,2,0,4,255,255,255,236,8,1,0,1,1);
        f.reply(s,5,3,0,0x8006,report,SESSION);check(f.reports==1&&f.points.size()==2&&f.points.get(0).value.equals("-20")&&f.points.get(1).value.equals("true"),"v4 DP parse");
        check(f.last(5,SESSION).command==0x8006&&f.last(5,SESSION).reply==3&&Arrays.equals(f.last(5,SESSION).data,b(0,0,0,0,1,0,0,0)),"report ACK echoes header + zero");
        f.reply(s,5,3,0,0x8006,report,SESSION);check(f.reports==1,"reject replay");
        f.reply(s,5,4,0,0x8006,b(0,0,0,0,1,0,0,7,2,0,4,1),SESSION);check(f.reports==1,"malformed DP not published");
        byte[] stamp=new byte[12];stamp[7]=1;byte[] dated=TuyaLocalProtocol.concat(stamp,b(9,4,0,1,3));
        f.reply(s,5,5,0,0x8007,dated,SESSION);check(f.reports==2&&f.points.get(0).value.equals("3"),"timestamped report");
        f.reply(s,5,6,0,0x8001,b(10,1,1,0),SESSION);check(f.reports==3,"legacy report");
        for(List<byte[]> m:f.messages){byte[] env=aggregate(m);int flag=env[0]&255;int cmd=TuyaLocalProtocol.decode(env,flag,flag==4?CREDS.login():SESSION).command;check(cmd==0||cmd==1||cmd==3||cmd==0x8001||cmd==0x8006||cmd==0x8007,"no actuator/OTA");}
        Fake wrongId=new Fake();TuyaV4Session w=start(wrongId);byte[] altered=info();altered[55]^=1;wrongId.reply(w,4,1,1,0,altered,CREDS.login());check(wrongId.failed&&wrongId.messages.size()==1,"reject different ID before PAIR");
        Fake unbound=new Fake();w=start(unbound);altered=info();altered[5]=0;unbound.reply(w,4,1,1,0,altered,CREDS.login());check(unbound.failed&&unbound.messages.size()==1,"reject provisioning");
        Fake wrongVersion=new Fake();w=start(wrongVersion);altered=info();altered[3]=3;wrongVersion.reply(w,4,1,1,0,altered,CREDS.login());check(wrongVersion.failed&&wrongVersion.messages.size()==1,"reject unvalidated version");
        Fake newBinding=new Fake();w=start(newBinding);newBinding.reply(w,4,1,1,0,info(),CREDS.login());newBinding.reply(w,5,2,2,1,b(0),SESSION);check(newBinding.failed&&!w.online()&&newBinding.messages.size()==2,"reject new binding response");
        Fake wrongKey=new Fake();w=start(wrongKey);wrongKey.reply(w,4,1,1,0,info(),new byte[16]);check(!w.online()&&wrongKey.messages.size()==1,"wrong key");wrongKey.timers.get(0).run();check(wrongKey.failed,"timeout on wrong key");
        Fake security=new Fake();w=start(security);byte[] newer=e.clone();newer[0]=14;for(byte[] fragment:TuyaV4Protocol.chunks(newer,1))w.receive(fragment);check(security.failed&&!w.online(),"new security explicit refusal");
        Fake closed=new Fake();w=start(closed);w.close();closed.timers.get(0).run();check(!closed.failed&&!w.online(),"stale callback");
        try{new TuyaV4Protocol.Credentials("invalid","ABCDEFGHIJKLMNOP","abc");throw new AssertionError();}catch(IllegalArgumentException ok){count++;}
        try{TuyaV4Protocol.points(b(1,1,0,1,2),0);throw new AssertionError();}catch(IllegalArgumentException ok){count++;}
        // Diagnostic regression tests: the saved report must distinguish transport, framing and auth.
        Fake forensic=new Fake();w=start(forensic);
        check(w.evidence().contains("Etapa de aplicação: INFO")&&w.evidence().contains("enviados à fila: 1"),"initial phase evidence");
        byte[] wrongHeader=chunks.get(0).clone();wrongHeader[2]=0x31;
        w.receive(wrongHeader);
        check(w.evidence().contains("Versão de quadro RX: 3")&&w.evidence().contains("Fragmentos rejeitados: 1"),"record incompatible frame version");
        forensic.reply(w,4,1,1,0,info(),CREDS.login());
        check(w.evidence().contains("versão 4.2")&&w.evidence().contains("Etapa de aplicação: PAIR"),"validated info evidence");
        forensic.reply(w,5,2,2,1,b(1),SESSION);
        String evidence=w.evidence();
        check(evidence.contains("código 1")&&evidence.contains("Falha em PAIR"),"retain rejected pair code and origin");
        check(!evidence.contains(CREDS.uuid)&&!evidence.contains(CREDS.localKey)&&!evidence.contains(CREDS.deviceId),"diagnostic excludes credential fields");
        TuyaV4Protocol.Credentials shortId=new TuyaV4Protocol.Credentials("factorytest00001","ABCDEFGHIJKLMNOP","device1234567890");
        check(shortId.pair().length==44&&shortId.virtualId()[16]==0&&shortId.virtualId()[21]==0,"short virtual identifier padded");
        Fake syncClose=new Fake(){
            public boolean send(List<byte[]> p){messages.add(p);return true;}
        };
        // Zero-length chunks and incomplete inputs must not be treated as authenticated responses.
        w=start(syncClose);w.receive(new byte[0]);w.receive(chunks.get(1));
        check(w.stage==TuyaV4Session.Stage.INFO&&w.evidence().contains("Fragmentos rejeitados: 2"),"bad fragments remain unconfirmed");
        Fake refused=new Fake(){public boolean send(List<byte[]> p){return false;}};
        w=start(refused);
        check(refused.failed&&w.evidence().contains("fila BLE não aceitou")&&w.evidence().contains("enviados à fila: 0"),"queue refusal not sent");
        // Independent OpenSSL + Python fixture. All credentials below are fictional.
        TuyaV4Protocol.Credentials newerCreds=new TuyaV4Protocol.Credentials("factorytest00001","ABCDEFGHIJKLMNOP","testdevice000000000001","qrstuvwxyzABCDEF");
        byte[] login2=newerCreds.login(true),session2=newerCreds.session(NONCE,true);
        check(TuyaLocalProtocol.hex(login2).equals("05ab47643f917a56ebc43d1c14f649f4"),"full local + sec login key");
        check(TuyaLocalProtocol.hex(session2).equals("4497ec9811baaeeb7b4fc3b8751467e7"),"full local + sec + nonce session key");
        byte[] v2env=TuyaLocalProtocol.envelope(14,1,0,0,b(0,20),login2,b(0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15));
        check(TuyaLocalProtocol.hex(v2env).equals("0e000102030405060708090a0b0c0d0e0f578177d989a8da5ddbefcda2769d2e68"),"independent Security V2 AES envelope");
        check(TuyaFingerprint.fd50Security(b(2,1,6,5,0x16,0x50,0xfd,0x49,0x0c))==12,"FD50 V2 enabled advertisement");
        check(TuyaFingerprint.fd50Security(b(5,0x16,0x50,0xfd,0x41,4))==4,"V2 supported only");
        check(TuyaFingerprint.fd50Security(b(5,0x16,0x50,0xfd,0x48,12))==-1,"ignore broadcast data");
        check(TuyaFingerprint.fd50Security(b(5,0x16,0x50,0xfd,0x49))==-1,"ignore truncated AD");
        check(TuyaV4Protocol.selectV2(12,newerCreds)&&TuyaV4Protocol.selectV2(-1,newerCreds),"select V2 when enabled or key available without AD");
        check(!TuyaV4Protocol.selectV2(4,newerCreds)&&!TuyaV4Protocol.selectV2(0,newerCreds),"no security V2 provisioning");
        try{TuyaV4Protocol.selectV2(12,CREDS);throw new AssertionError();}catch(IllegalArgumentException ok){count++;}
        try{new TuyaV4Protocol.Credentials("factorytest00001","ABCDEFGHIJKLMNOP","testdevice000000000001","short");throw new AssertionError();}catch(IllegalArgumentException ok){count++;}
        byte[] i2=info();i2[3]=7;i2[54]=6;
        Fake v2=new Fake();TuyaV4Session vs=new TuyaV4Session(v2,newerCreds,true);vs.open();
        check(v2.last(14,login2).command==0,"V2 info first flag14");
        v2.reply(vs,14,1,1,0,i2,login2);
        check(vs.stage==TuyaV4Session.Stage.PAIR&&v2.last(15,session2).command==1&&Arrays.equals(v2.last(15,session2).data,newerCreds.pair()),"V2 bound identity and pair flag15");
        v2.reply(vs,15,2,2,1,b(2),session2);
        check(vs.online()&&v2.auth&&v2.last(15,session2).command==3,"V2 authenticated and read query");
        v2.reply(vs,15,3,0,0x8006,report,session2);
        check(v2.reports==1&&Arrays.equals(v2.last(15,session2).data,b(0,0,0,0,1,0,0,0)),"V2 valid DP and correct ACK");
        byte[] noAck=report.clone();noAck[5]=(byte)0x80;int prior=v2.messages.size();
        v2.reply(vs,15,4,0,0x8006,noAck,session2);
        check(v2.reports==2&&v2.messages.size()==prior,"V2 no response bit");
        byte[] asciiStamp=TuyaLocalProtocol.concat(b(0,0,0,0,1,0,0,0),"1760000000000".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        v2.reply(vs,15,5,0,0x8007,TuyaLocalProtocol.concat(asciiStamp,b(9,4,0,1,3)),session2);
        check(v2.reports==3&&v2.points.get(0).value.equals("3"),"ASCII ms timestamp parser");
        v2.reply(vs,15,6,0,0x8011,new byte[0],session2);
        check(v2.last(15,session2).command==0x8011&&v2.last(15,session2).data.length==15,"authenticated device-solicited time response");
        v2.reply(vs,15,7,0,0x8012,new byte[0],session2);
        check(v2.last(15,session2).command==0x8012&&v2.last(15,session2).data.length==9,"authenticated local time response");
        check(Arrays.equals(TuyaV4Protocol.timeResponse(0x8012,0,TimeZone.getTimeZone("GMT")),b(70,1,1,0,0,0,3,0,0)),"UTC time fixture");
        check(!vs.evidence().contains(newerCreds.secKey)&&!vs.evidence().contains(newerCreds.localKey),"V2 evidence excludes keys");
        // Separate Security V2 session verifies actual on-wire request bytes and ACK correlation.
        Fake lightPort=new Fake();TuyaV4Session lightSession=new TuyaV4Session(lightPort,newerCreds,true);lightSession.open();
        lightPort.reply(lightSession,14,1,1,0,i2,login2);
        lightPort.reply(lightSession,15,2,2,1,b(2),session2);
        lightPort.reply(lightSession,15,3,0,0x8006,b(0,0,0,0,1,0,0,8,1,0,1,0),session2);
        TuyaDpDefinition headlight=new TuyaDpDefinition(8,1,"headlight_switch","",0,0,0,0,Collections.emptyList(),true,true);
        check(lightSession.prepareSetting(headlight,"true",null,true),"Security V2 real-format headlight request");
        TuyaLocalProtocol.Frame wr=lightPort.last(15,session2);
        check(wr.command==0x0027&&wr.sequence!=1&&Arrays.equals(wr.data,b(0,0,0,0,1,8,1,0,1,1)),"P4 writes independent first DP SN, packet KLV");
        lightPort.reply(lightSession,15,4,wr.sequence,0x0027,b(0,0,0,0,1,0),session2);
        check(lightSession.writing()&&lightSession.writeAck,"Security V2 ACK alone not proof of action");
        lightPort.reply(lightSession,15,5,0,0x8006,b(0,0,0,0,2,0,0,8,1,0,1,1),session2);
        check(!lightSession.writing()&&lightSession.lastAdjustment.contains("confirmado"),"Security V2 confirms observed headlight");
        check(lightSession.prepareSetting(headlight,"false",null,true)&&lightSession.writeSn==2,"second write SN independent of additional query and ACK");
        lightSession.close();
        for(int x=0;x<4;x++){
            byte[] bad=i2.clone();
            if(x==0)bad[54]=2;else if(x==1)bad[5]=0;else if(x==2)bad[55]^=1;else bad[4]=8;
            Fake badV2=new Fake();TuyaV4Session rejected=new TuyaV4Session(badV2,newerCreds,true);rejected.open();
            badV2.reply(rejected,14,1,1,0,bad,login2);
            check(badV2.failed&&badV2.messages.size()==1,"V2 reject unsafe/mismatched identity "+x);
        }
        Fake authIncorrect=new Fake();TuyaV4Session rejected=new TuyaV4Session(authIncorrect,newerCreds,true);rejected.open();
        authIncorrect.reply(rejected,14,1,1,0,i2,new byte[16]);
        check(rejected.stage==TuyaV4Session.Stage.INFO&&authIncorrect.messages.size()==1,"V2 wrong key never PAIRs");
        authIncorrect.timers.get(0).run();check(authIncorrect.failed,"V2 wrong key expires");
        for(List<byte[]> message:v2.messages){
            byte[] env=aggregate(message);int flag=env[0]&255;
            check(flag==14||flag==15,"V2 never downgrades");
            int command=TuyaLocalProtocol.decode(env,flag,flag==14?login2:session2).command;
            check(command==0||command==1||command==3||command==0x8006||command==0x8007||command==0x8011||command==0x8012,"V2 no actuator or provisioning commands");
        }
        // Regression for the 129-byte / seven-fragment DEVICE_INFO received in
        // the workshop. These ciphertext fixtures are independently generated
        // with Python CRC and OpenSSL AES-CBC, using entirely synthetic credentials.
        byte[] pkcsInfo=TuyaLocalProtocol.unhex("0e000102030405060708090a0b0c0d0e0fcfcf022cf2a8e5294951095402fc96728ebf6f61b90a0ff6bd202756439201396cda352f6ebddc7b27c89aed6960364d79db2c1bde83ea78883c8b038eb4c99024a4eaf01091c67f0909ed75c647337cd94b6384ff7cf1655f93b99664d5fd2a9ea9b93406421e8a164ff7b712fa87a6");
        byte[] zeroInfo=TuyaLocalProtocol.unhex("0e000102030405060708090a0b0c0d0e0fcfcf022cf2a8e5294951095402fc96728ebf6f61b90a0ff6bd202756439201396cda352f6ebddc7b27c89aed6960364d79db2c1bde83ea78883c8b038eb4c99024a4eaf01091c67f0909ed75c647337cd94b6384ff7cf1655f93b99664d5fd2ab909b350db64206630edb295f7ad2da9");
        check(pkcsInfo.length==129&&TuyaV4Protocol.chunks(pkcsInfo,1).size()==7,"129-byte response and 7 fragments");
        TuyaLocalProtocol.Frame unpacked=TuyaLocalProtocol.decodeFd50(pkcsInfo,14,login2);
        check(unpacked.data.length==97&&unpacked.padding==TuyaLocalProtocol.Padding.PKCS&&unpacked.paddingBytes==1,"vendor partial-block PKCS");
        check(TuyaLocalProtocol.decodeFd50(zeroInfo,14,login2).padding==TuyaLocalProtocol.Padding.ZERO,"classic zero padding still supported");
        Fake physicalShape=new Fake();TuyaV4Session fixed=new TuyaV4Session(physicalShape,newerCreds,true);fixed.open();
        for(byte[] chunk:TuyaV4Protocol.chunks(pkcsInfo,1))fixed.receive(chunk);
        check(fixed.stage==TuyaV4Session.Stage.PAIR&&fixed.fragmentsReceived==7&&fixed.validFrames==1&&fixed.pkcsFrames==1,"129-byte INFO proceeds to PAIR");
        check(fixed.evidence().contains("PKCS (1 bytes)")&&fixed.evidence().contains("Quadros com AES/CRC válidos: 1"),"diagnosis identifies accepted padding");
        physicalShape.reply(fixed,15,2,2,1,b(2),session2);
        check(fixed.online()&&fixed.pkcsFrames==2&&physicalShape.last(15,session2).command==3,"partial padding in PAIR response and query");
        check(!fixed.evidence().contains(newerCreds.secKey),"no sec key disclosure");
        // The alternative padding format does NOT weaken CRC, length or identity checks.
        String[][] badCases={
            {"0e000102030405060708090a0b0c0d0e0fcfcf022cf2a8e5294951095402fc96728ebf6f61b90a0ff6bd202756439201396cda352f6ebddc7b27c89aed6960364d79db2c1bde83ea78883c8b038eb4c99024a4eaf01091c67f0909ed75c647337cd94b6384ff7cf1655f93b99664d5fd2a0dfbaf694576ec4017c8f3e1f1e9fd65","CRC"},
            {"0e000102030405060708090a0b0c0d0e0fcfcf022cf2a8e5294951095402fc96728ebf6f61b90a0ff6bd202756439201396cda352f6ebddc7b27c89aed6960364d79db2c1bde83ea78883c8b038eb4c99024a4eaf01091c67f0909ed75c647337cd94b6384ff7cf1655f93b99664d5fd2aee1a41327e9987b481b72a892e9a1753","PADDING"},
            {"0e000102030405060708090a0b0c0d0e0fcfcf022cf2a8e5294951095402fc96728ebf6f61b90a0ff6bd202756439201396cda352f6ebddc7b27c89aed6960364d79db2c1bde83ea78883c8b038eb4c99024a4eaf01091c67f0909ed75c647337cd94b6384ff7cf1655f93b99664d5fd2ab909b350db64206630edb295f7ad2da9f21d32c1a0f2e9c442159bef17504c0b","PADDING"},
            {"0e000102030405060708090a0b0c0d0e0f14c964ff1a545819be96575ca02b5a7c7a6098edefbb29657d1a94629430ae1f996f752e5a97390a0e237fb7082c6781789e3b0705c1e564749f1742d6921728bc2612bc58886270f3d26e41f0f723886fcdfccdb721aeaac33ad7b7d575c98aad48db133d2f81ac6e9ce9fef8b32716","LENGTH"}
        };
        for(String[] badCase:badCases){
            Fake rejectedShape=new Fake();TuyaV4Session badSession=new TuyaV4Session(rejectedShape,newerCreds,true);badSession.open();
            for(byte[] chunk:TuyaV4Protocol.chunks(TuyaLocalProtocol.unhex(badCase[0]),1))badSession.receive(chunk);
            check(badSession.stage==TuyaV4Session.Stage.INFO&&badSession.invalidFrames==1&&badSession.validFrames==0&&rejectedShape.messages.size()==1,"reject invalid "+badCase[1]);
            check(badSession.evidence().contains(badCase[1]+":"),"precise non-secret diagnosis "+badCase[1]);
        }
        // Test every possible trailing length, including exact AES alignment.
        for(int len=0;len<32;len++){
            byte[] value=new byte[len];Arrays.fill(value,(byte)0x42);
            byte[] enc=TuyaLocalProtocol.envelope(15,1,0,3,value,session2,new byte[16]);
            TuyaLocalProtocol.Frame dec=TuyaLocalProtocol.decodeFd50(enc,15,session2);
            int pad=(16-((14+len)%16))%16;
            check(dec.paddingBytes==pad&&dec.padding==(pad==0?TuyaLocalProtocol.Padding.NONE:TuyaLocalProtocol.Padding.PKCS)&&Arrays.equals(dec.data,value),"padding length "+pad);
        }
        // A classic A201 frame retains strict zero padding; FD50 decoder may
        // accept the documented PKCS variant without changing A201 behaviour.
        byte[] testClassic=TuyaLocalProtocol.envelope(15,1,0,3,b(2),session2,new byte[16]);
        testClassic[0]=5;
        try{TuyaLocalProtocol.decode(testClassic,5,session2);throw new AssertionError("classic accepted PKCS");}
        catch(TuyaLocalProtocol.DecodeException expected){check(expected.code.equals("PADDING"),"A201 strict padding");}
        check(TuyaLocalProtocol.decodeFd50(testClassic,5,session2).padding==TuyaLocalProtocol.Padding.PKCS,"FD50 classic PKCS receive");
        System.out.println("Tuya FD50 classic + Security V2: "+count+" assertions passed (synthetic, no physical BLE).");
    }
}
