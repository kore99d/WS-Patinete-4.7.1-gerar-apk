package com.oficina.patinetetool;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.util.*;

/** FD50 v4 existing-binding framing, classic and Security V2. */
final class TuyaV4Protocol {
    static final String SERVICE=TuyaFingerprint.FD50, TX=TuyaFingerprint.WRITE, RX=TuyaFingerprint.NOTIFY;
    static final class Credentials {
        final String uuid,localKey,deviceId,secKey;
        Credentials(String uuid,String key,String id){this(uuid,key,id,null);}
        Credentials(String uuid,String key,String id,String sec){
            if(uuid==null||!uuid.matches("[!-~]{16}")||key==null||!key.matches("[ -~]{16}")||id==null||!id.matches("[A-Za-z0-9]{1,22}"))
                throw new IllegalArgumentException("UUID de fábrica: 16 caracteres ASCII; local_key: 16; ID virtual: 1–22 alfanuméricos.");
            if(sec!=null&&!sec.isEmpty()&&!sec.matches("[ -~]{16}"))throw new IllegalArgumentException("sec_key: 16 caracteres ASCII.");
            this.uuid=uuid;localKey=key;deviceId=id;secKey=sec==null||sec.isEmpty()?null:sec;
        }
        byte[] key6(){return localKey.substring(0,6).getBytes(StandardCharsets.US_ASCII);}
        boolean hasSecKey(){return secKey!=null;}
        byte[] keyMaterial(boolean v2){
            if(!v2)return key6();
            if(!hasSecKey())throw new IllegalArgumentException("Security V2 exige sec_key.");
            return TuyaLocalProtocol.concat(localKey.getBytes(StandardCharsets.US_ASCII),secKey.getBytes(StandardCharsets.US_ASCII));
        }
        byte[] login(){return login(false);}
        byte[] login(boolean v2){return TuyaLocalProtocol.md5(keyMaterial(v2));}
        byte[] session(byte[] nonce){return session(nonce,false);}
        byte[] session(byte[] nonce,boolean v2){if(nonce.length!=6)throw new IllegalArgumentException();return TuyaLocalProtocol.md5(TuyaLocalProtocol.concat(keyMaterial(v2),nonce));}
        byte[] virtualId(){return Arrays.copyOf(deviceId.getBytes(StandardCharsets.US_ASCII),22);}
        byte[] pair(){return TuyaLocalProtocol.concat(TuyaLocalProtocol.concat(uuid.getBytes(StandardCharsets.US_ASCII),key6()),virtualId());}
    }
    // FD50 service-data byte 1: 0x04 supported, 0x08 already enabled.
    // Unknown advertisement + explicit sec_key: prefer V2, never fall back blindly.
    static boolean selectV2(int advertised,Credentials c){
        if(advertised>=0&&(advertised&8)!=0){
            if(!c.hasSecKey())throw new IllegalArgumentException("Security V2 ativo. Importe o perfil JSON com sec_key.");
            return true;
        }
        return advertised<0&&c.hasSecKey();
    }
    static List<byte[]> chunks(byte[] envelope,int sequence){
        if(envelope.length<33||envelope.length>TuyaLocalProtocol.MAX)throw new IllegalArgumentException();
        List<byte[]> out=new ArrayList<>();
        for(int p=0;p<envelope.length;){
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            TuyaLocalProtocol.var(b,out.size());
            if(out.isEmpty()){TuyaLocalProtocol.var(b,envelope.length);b.write(0x40|(sequence&15));}
            int n=Math.min(20-b.size(),envelope.length-p);b.write(envelope,p,n);p+=n;out.add(b.toByteArray());
        }
        return out;
    }
    static final class Receiver {
        final ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        int len,expected;
        int observedVersion=-1, rejected;
        String lastIssue="";
        void clear(){buffer.reset();len=expected=0;}
        static int var(byte[] b,int[] p){
            int v=0;for(int i=0;i<3;i++){if(p[0]>=b.length)throw new IllegalArgumentException();int x=b[p[0]++]&255;v|=(x&127)<<(7*i);if((x&128)==0)return v;}throw new IllegalArgumentException();
        }
        byte[] feed(byte[] chunk){
            try{
                if(chunk.length==0||chunk.length>244)throw new IllegalArgumentException();
                int[] p={0};int index=var(chunk,p);
                if(index==0){
                    clear();len=var(chunk,p);
                    if(len<17||len>TuyaLocalProtocol.MAX||p[0]>=chunk.length)throw new IllegalArgumentException("Comprimento de envelope inválido");
                    observedVersion=(chunk[p[0]++]&240)>>>4;
                    if(observedVersion!=4)throw new IllegalArgumentException("Versão do quadro diferente de 4");
                }
                int n=chunk.length-p[0];
                if(len==0||index!=expected++||n<=0||buffer.size()+n>len)throw new IllegalArgumentException("Fragmento órfão, fora de sequência ou comprimento inválido");
                buffer.write(chunk,p[0],n);if(buffer.size()==len){byte[] out=buffer.toByteArray();clear();return out;}return null;
            }catch(RuntimeException e){rejected++;lastIssue=e.getMessage()==null?"Cabeçalho inválido":e.getMessage();clear();return null;}
        }
    }
    // V4 reports echo seven header bytes followed by status=0; bit 7
    // of the report type disables acknowledgements.
    static byte[] reportAck(byte[] d){
        if(d.length<7||d[0]!=0)throw new IllegalArgumentException();
        if((d[5]&128)!=0)return null;
        byte[] ack=new byte[8];System.arraycopy(d,0,ack,0,7);return ack;
    }
    static int datedReportOffset(byte[] d){
        if(d.length<8||d[0]!=0)throw new IllegalArgumentException();
        if(d[7]==1&&d.length>=12)return 12;
        if(d[7]==0&&d.length>=21){
            for(int i=8;i<21;i++)if(d[i]<'0'||d[i]>'9')throw new IllegalArgumentException();
            return 21;
        }
        throw new IllegalArgumentException();
    }
    static byte[] timeResponse(int cmd,long ms,TimeZone zone){
        int offset=zone.getOffset(ms)/36000;
        if(cmd==0x8011){
            byte[] stamp=String.format(Locale.ROOT,"%013d",ms).getBytes(StandardCharsets.US_ASCII);
            if(stamp.length!=13)throw new IllegalArgumentException();
            return ByteBuffer.allocate(15).put(stamp).putShort((short)offset).array();
        }
        if(cmd==0x8012){
            Calendar c=Calendar.getInstance(zone);c.setTimeInMillis(ms);
            return ByteBuffer.allocate(9).put((byte)(c.get(Calendar.YEAR)%100)).put((byte)(c.get(Calendar.MONTH)+1))
                .put((byte)c.get(Calendar.DAY_OF_MONTH)).put((byte)c.get(Calendar.HOUR_OF_DAY))
                .put((byte)c.get(Calendar.MINUTE)).put((byte)c.get(Calendar.SECOND))
                .put((byte)((c.get(Calendar.DAY_OF_WEEK)+5)%7)).putShort((short)offset).array();
        }
        throw new IllegalArgumentException();
    }
    // Tuya BLE v4 FRM_DP_DATA_WRITE_REQ: version 0, application SN, one KLV.
    // Only schema-confirmed display/accessory writes are exposed.
    static final int DP_WRITE=0x0027;
    static byte[] displayWrite(int sn,TuyaDpDefinition def,String raw){
        if(def==null||!def.safeDisplayWrite())throw new IllegalArgumentException("DP não é acessório");
        return mappedWrite(sn,def,raw);
    }
    // Only known factory boolean/enum controls. No generic raw/int writes.
    static byte[] mappedWrite(int sn,TuyaDpDefinition def,String raw){
        if(sn==0||def==null||!def.permits(raw))throw new IllegalArgumentException("DP não autorizado");
        int value=def.type==1?("true".equals(raw)?1:0):Integer.parseInt(raw);
        return ByteBuffer.allocate(10).put((byte)0).putInt(sn).put((byte)def.id).put((byte)def.type).putShort((short)1).put((byte)value).array();
    }
    static boolean writeAckMatches(byte[] response,int sn){
        return response.length==6&&response[0]==0&&ByteBuffer.wrap(response,1,4).getInt()==sn;
    }
    static List<TuyaLocalProtocol.Point> points(byte[] raw,int offset){
        if(offset<0||offset>raw.length)throw new IllegalArgumentException();
        List<TuyaLocalProtocol.Point> out=new ArrayList<>();Set<Integer> seen=new HashSet<>();
        for(int p=offset;p<raw.length;){
            if(raw.length-p<4)throw new IllegalArgumentException();
            int id=raw[p++]&255,type=raw[p++]&255,n=(raw[p++]&255)<<8;n|=raw[p++]&255;
            if(type>5||n>raw.length-p||!seen.add(id))throw new IllegalArgumentException();
            byte[] b=Arrays.copyOfRange(raw,p,p+n);p+=n;String value;
            switch(type){
                case 1: if(n!=1||(b[0]&255)>1)throw new IllegalArgumentException();value=b[0]==0?"false":"true";break;
                case 2: if(n!=4&&n!=2&&n!=1)throw new IllegalArgumentException();value=Integer.toString(n==4?ByteBuffer.wrap(b).getInt():n==2?ByteBuffer.wrap(b).getShort():b[0]);break;
                case 3: value=new String(b,StandardCharsets.UTF_8);break;
                case 4: if(n!=1)throw new IllegalArgumentException();value=Integer.toString(b[0]&255);break;
                case 5: if(n!=1&&n!=2&&n!=4)throw new IllegalArgumentException();value=TuyaLocalProtocol.hex(b);break;
                default: value=TuyaLocalProtocol.hex(b);
            }out.add(new TuyaLocalProtocol.Point(id,type,value));
        }return out;
    }
}
