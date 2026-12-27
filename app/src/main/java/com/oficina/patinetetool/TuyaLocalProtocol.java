package com.oficina.patinetetool;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Independent classic A201 protocol 3 implementation; original Java port of public MIT reference.
 *  No actuator commands, reset, unbind, OTA or credential extraction. */
final class TuyaLocalProtocol {
    static final String SERVICE="0000a201-0000-1000-8000-00805f9b34fb";
    static final String TX="00002b11-0000-1000-8000-00805f9b34fb";
    static final String RX="00002b10-0000-1000-8000-00805f9b34fb";
    static final SecureRandom RNG=new SecureRandom();
    static final int MAX=4096;
    static int u(byte x){return x&255;}
    static byte[] md5(byte[] data){try{return MessageDigest.getInstance("MD5").digest(data);}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
    static byte[] aes(boolean encrypt,byte[] key,byte[] iv,byte[] data) throws GeneralSecurityException {
        Cipher c=Cipher.getInstance("AES/CBC/NoPadding"); c.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new IvParameterSpec(iv));return c.doFinal(data);
    }
    static byte[] random(int n){byte[] b=new byte[n];RNG.nextBytes(b);return b;}
    static byte[] concat(byte[] a, byte[] b){byte[] c=Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,c,a.length,b.length);return c;}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",u(x)));return s.toString();}
    static byte[] unhex(String s){if(s.length()%2!=0)throw new IllegalArgumentException();byte[] b=new byte[s.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;}
    static boolean printable(byte[] b){for(byte x:b)if(u(x)<32||u(x)>126)return false;return true;}
    static final class Identity {
        final String uuid,product; final boolean bound; final int version;
        Identity(String uuid,String product,boolean bound,int version){this.uuid=uuid;this.product=product;this.bound=bound;this.version=version;}
    }
    static Identity identity(byte[] manufacturer,byte[] service) {
        if(manufacturer==null||service==null||manufacturer.length!=22||service.length<2||service[0]!=0)return null;
        byte[] product=Arrays.copyOfRange(service,1,service.length);
        if(!printable(product))return null;
        try{
            byte[] key=md5(product), id=aes(false,key,key,Arrays.copyOfRange(manufacturer,6,22));
            if(!printable(id)||id.length!=16)return null;
            return new Identity(new String(id,StandardCharsets.US_ASCII),new String(product,StandardCharsets.US_ASCII),(manufacturer[0]&0x80)!=0,u(manufacturer[1]));
        }catch(GeneralSecurityException e){return null;}
    }
    static Identity fromAd(byte[] raw){
        byte[] m=null,s=null;if(raw==null)return null;
        for(int p=0;p<raw.length;){int n=u(raw[p++]);if(n==0)break;if(n>raw.length-p)return null;int type=u(raw[p]);if(n>=3){int id=u(raw[p+1])|u(raw[p+2])<<8;
            if(type==0xff&&id==0x07d0)m=Arrays.copyOfRange(raw,p+3,p+n);
            if(type==0x16&&id==0xa201)s=Arrays.copyOfRange(raw,p+3,p+n);
        }p+=n;}return identity(m,s);
    }
    static final class Credentials {
        final String uuid, product, deviceId; final byte[] key; final boolean attempted,verified;
        Credentials(String uuid,String product,String deviceId,byte[] key,boolean attempted,boolean verified){
            if(uuid.length()!=16||deviceId.length()!=22||key.length!=6||!printable(uuid.getBytes(StandardCharsets.US_ASCII))||!deviceId.matches("[a-zA-Z0-9]{22}"))throw new IllegalArgumentException("Identidade inválida");
            this.uuid=uuid;this.product=product;this.deviceId=deviceId;this.key=key.clone();this.attempted=attempted;this.verified=verified;
        }
        static Credentials fresh(Identity i){if(i==null||i.bound||i.version!=3)throw new IllegalArgumentException("Dispositivo não elegível para novo pareamento");return new Credentials(i.uuid,i.product,hex(random(11)),random(6),false,false);}
        Credentials mark(boolean verify){return new Credentials(uuid,product,deviceId,key,true,verify);}
        byte[] login(){return md5(key);}
        byte[] session(byte[] r){if(r.length!=6)throw new IllegalArgumentException();return md5(concat(key,r));}
        byte[] pair(){return concat(concat(uuid.getBytes(StandardCharsets.US_ASCII),key),deviceId.getBytes(StandardCharsets.US_ASCII));}
        boolean matches(Identity i){return i!=null&&i.version==3&&uuid.equals(i.uuid)&&product.equals(i.product);}
    }
    static int crc(byte[] b,int end){int c=65535;for(int i=0;i<end;i++){c^=u(b[i]);for(int j=0;j<8;j++)c=(c>>>1)^((c&1)==1?0xa001:0);}return c;}
    enum Padding { NONE, ZERO, PKCS }
    static final class Frame {
        final int flag,sequence,reply,command,paddingBytes;
        final byte[] data;
        final Padding padding;
        Frame(int f,int seq,int rep,int cmd,byte[] d,int pad,Padding kind){
            flag=f;sequence=seq;reply=rep;command=cmd;data=d;paddingBytes=pad;padding=kind;
        }
    }
    /** Bounded, safe diagnostics. Never includes ciphertext or decrypted header bytes. */
    static final class DecodeException extends IllegalArgumentException {
        final String code;
        DecodeException(String code,String reason){super(reason);this.code=code;}
    }
    static byte[] envelope(int flag,int seq,int reply,int cmd,byte[] data,byte[] key,byte[] iv) throws GeneralSecurityException {
        if(data.length>MAX-50||seq==0||flag!=0&&flag!=4&&flag!=5&&flag!=14&&flag!=15)throw new IllegalArgumentException();
        int end=12+data.length; byte[] raw=new byte[(end+2+15)/16*16];
        ByteBuffer.wrap(raw).putInt(seq).putInt(reply).putShort((short)cmd).putShort((short)data.length).put(data).putShort((short)crc(raw,end));
        // TuyaOpen's ble_add_pkcs fills only the remaining bytes of a partial
        // AES block with its length; it adds NO block for aligned data.
        if(flag==14||flag==15)Arrays.fill(raw,end+2,raw.length,(byte)(raw.length-end-2));
        if(flag==0)return concat(new byte[]{0},raw);
        return concat(concat(new byte[]{(byte)flag},iv),aes(true,key,iv,raw));
    }
    static Frame decode(byte[] env,int flag,byte[] key) throws GeneralSecurityException {
        return decode(env,flag,key,flag==14||flag==15);
    }
    static Frame decodeFd50(byte[] env,int flag,byte[] key) throws GeneralSecurityException {
        return decode(env,flag,key,true);
    }
    private static Frame decode(byte[] env,int flag,byte[] key,boolean allowPkcs) throws GeneralSecurityException {
        if(env==null||env.length>MAX||env.length<17||u(env[0])!=flag)
            throw new DecodeException("ENVELOPE","Envelope/flag inválido");
        byte[] raw;
        if(flag==0){
            if((env.length-1)%16!=0)throw new DecodeException("BLOCK","Comprimento fora dos blocos de 16 bytes");
            raw=Arrays.copyOfRange(env,1,env.length);
        }else{
            if(env.length<33||(env.length-17)%16!=0)throw new DecodeException("BLOCK","Comprimento AES-CBC inválido");
            raw=aes(false,key,Arrays.copyOfRange(env,1,17),Arrays.copyOfRange(env,17,env.length));
        }
        try{
            if(raw.length<14)throw new DecodeException("LENGTH","Quadro interno curto");
            ByteBuffer bb=ByteBuffer.wrap(raw);
            int seq=bb.getInt(),rep=bb.getInt(),cmd=bb.getShort()&65535,len=bb.getShort()&65535,end=12+len;
            if(end+2>raw.length)throw new DecodeException("LENGTH","Comprimento interno incompatível após AES");
            if(crc(raw,end)!=(ByteBuffer.wrap(raw,end,2).getShort()&65535))
                throw new DecodeException("CRC","CRC não confere após AES");
            if(seq==0)throw new DecodeException("SEQ","Sequência zero rejeitada; CRC conferido");
            // CRC is checked before padding. Require exact block alignment and
            // either the classic zero fill or the documented partial-block PKCS fill.
            int pad=raw.length-end-2;
            if(pad>15)throw new DecodeException("PADDING","Blocos excedentes após CRC válido");
            boolean zero=true,pkcs=true;
            for(int i=end+2;i<raw.length;i++){zero&=raw[i]==0;pkcs&=u(raw[i])==pad;}
            Padding kind=pad==0?Padding.NONE:zero?Padding.ZERO:pkcs&&allowPkcs?Padding.PKCS:null;
            if(kind==null)throw new DecodeException("PADDING","Preenchimento AES não reconhecido, embora CRC seja válido");
            return new Frame(flag,seq,rep,cmd,Arrays.copyOfRange(raw,12,end),pad,kind);
        }finally{Arrays.fill(raw,(byte)0);}
    }
    static void var(ByteArrayOutputStream out,int n){do{int b=n&127;n>>>=7;out.write(b|(n!=0?128:0));}while(n!=0);}
    static List<byte[]> chunks(byte[] e){
        if(e.length==0||e.length>MAX)throw new IllegalArgumentException();List<byte[]> all=new ArrayList<>();int p=0;
        while(p<e.length){ByteArrayOutputStream b=new ByteArrayOutputStream();var(b,all.size());if(all.isEmpty()){var(b,e.length);b.write(0x30);}int n=Math.min(20-b.size(),e.length-p);b.write(e,p,n);p+=n;all.add(b.toByteArray());}return all;
    }
    static final class Receiver {
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();int len,expected;
        void clear(){buffer.reset();len=expected=0;}
        int v(byte[] p,int[] at){int x=0;for(int i=0;i<4;i++){if(at[0]>=p.length)throw new IllegalArgumentException();int b=u(p[at[0]++]);x|=(b&127)<<(i*7);if((b&128)==0)return x;}throw new IllegalArgumentException();}
        byte[] feed(byte[] p){
            try{if(p.length==0||p.length>244)throw new IllegalArgumentException();int[] pos={0};int n=v(p,pos);
                if(n==0){clear();len=v(p,pos);if(len<17||len>MAX||pos[0]>=p.length||(u(p[pos[0]++])>>>4)!=3)throw new IllegalArgumentException();}
                if(len==0||n!=expected++||pos[0]>=p.length||buffer.size()+p.length-pos[0]>len)throw new IllegalArgumentException();
                buffer.write(p,pos[0],p.length-pos[0]);if(buffer.size()==len){byte[] e=buffer.toByteArray();clear();return e;}return null;
            }catch(RuntimeException ex){clear();return null;}
        }
    }
    static final class Point {
        final int id,type; final String value;
        Point(int i,int t,String v){id=i;type=t;value=v;}
    }
    static List<Point> points(byte[] raw,int offset){
        if(offset<0||offset>raw.length)throw new IllegalArgumentException();List<Point> out=new ArrayList<>();
        for(int p=offset;p<raw.length;){if(raw.length-p<3)throw new IllegalArgumentException();int id=u(raw[p++]),type=u(raw[p++]),n=u(raw[p++]);if(type>5||p+n>raw.length)throw new IllegalArgumentException();byte[] b=Arrays.copyOfRange(raw,p,p+n);p+=n;String value;
            if(type==1){if(n!=1||u(b[0])>1)throw new IllegalArgumentException();value=b[0]==0?"false":"true";}
            else if(type==2){if(n!=4)throw new IllegalArgumentException();value=Integer.toString(ByteBuffer.wrap(b).getInt());}
            else if(type==4){if(n!=1)throw new IllegalArgumentException();value=Integer.toString(u(b[0]));}
            else if(type==3)value=new String(b,StandardCharsets.UTF_8);
            else value=hex(b);
            out.add(new Point(id,type,value));
        }return out;
    }
}
