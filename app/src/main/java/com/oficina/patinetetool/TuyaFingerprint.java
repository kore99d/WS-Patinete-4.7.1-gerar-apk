package com.oficina.patinetetool;

import java.util.Locale;

/** Only classifies public BLE advertisements/services. No credential extraction or authentication. */
final class TuyaFingerprint {
    static final String FD50="0000fd50-0000-1000-8000-00805f9b34fb";
    static final String GATEWAY="00001910-0000-1000-8000-00805f9b34fb";
    static final String WRITE="00000001-0000-1001-8001-00805f9b07d0";
    static final String NOTIFY="00000002-0000-1001-8001-00805f9b07d0";
    static final String READ="00000003-0000-1001-8001-00805f9b07d0";
    static final int COMPANY=0x07d0;
    static final int SERVICE=1, SERVICE_DATA=2, MANUFACTURER=4, GATEWAY_SERVICE=8, CHARACTERISTIC=16, FD50_SEEN=32, A201_SEEN=64;
    static int fromAd(byte[] raw){
        if(raw==null)return 0;
        int bits=0;
        for(int i=0;i<raw.length;){
            int n=raw[i++]&255;
            if(n==0||n>raw.length-i)break;
            int type=raw[i]&255, start=i+1,end=i+n;
            if(type==2||type==3||type==0x14){
                for(int j=start;j+1<end;j+=2)bits|=uuid16((raw[j]&255)|((raw[j+1]&255)<<8),SERVICE);
            }else if(type==0x16&&start+1<end){
                bits|=uuid16((raw[start]&255)|((raw[start+1]&255)<<8),SERVICE_DATA);
            }else if(type==0xff&&start+1<end){
                if(((raw[start]&255)|((raw[start+1]&255)<<8))==COMPANY)bits|=MANUFACTURER;
            }else if(type==6||type==7||type==0x15||type==0x21){
                // UUIDs use little-endian over the air. Service-data type has just one UUID.
                for(int j=start;j+15<end;j+=16){
                    StringBuilder h=new StringBuilder(32);
                    for(int k=j+15;k>=j;k--){int b=raw[k]&255;h.append(Character.forDigit(b>>>4,16));h.append(Character.forDigit(b&15,16));}
                    String s=h.toString();
                    if(s.equals(FD50.replace("-","")))bits|=(type==0x21?SERVICE_DATA:SERVICE)|FD50_SEEN;
                    if(s.equals(TuyaLocalProtocol.SERVICE.replace("-","")))bits|=(type==0x21?SERVICE_DATA:SERVICE)|A201_SEEN;
                    if(s.equals(GATEWAY.replace("-","")))bits|=GATEWAY_SERVICE;
                    if(type==0x21)break;
                }
            }
            i=end;
        }
        return bits;
    }
    // Only the ordinary FD50 service data (type 0x16, format low bit 1).
    // Ignore encrypted broadcast reports and malformed advertisements.
    static int fd50Security(byte[] raw){
        if(raw==null)return -1;
        int result=-1;
        for(int i=0;i<raw.length;){
            int n=raw[i++]&255;if(n==0||n>raw.length-i)break;
            int end=i+n;
            if(n>=5&&(raw[i]&255)==0x16&&(raw[i+1]&255)==0x50&&(raw[i+2]&255)==0xfd){
                int first=raw[i+3]&255;
                if((first&0xf1)==0x41){
                    int value=raw[i+4]&255;
                    if(result>=0&&((result^value)&12)!=0)return -1;
                    result=value;
                }
            }
            i=end;
        }
        return result;
    }
    static String fd50SecurityLabel(int state){
        if(state<0)return "Security V2: anúncio indisponível";
        if((state&8)!=0)return "Security V2 ativo";
        if((state&4)!=0)return "Security V2 disponível, ainda não ativo";
        return "Segurança clássica";
    }
    private static int uuid16(int uuid,int type){return uuid==0xfd50?(type|FD50_SEEN):uuid==0xa201?(type|A201_SEEN):uuid==0x1910?GATEWAY_SERVICE:0;}
    static int fromUuid(String value){
        if(value==null)return 0;
        String s=value.toLowerCase(Locale.ROOT);
        int bits=0;
        if(s.contains(FD50))bits|=SERVICE|FD50_SEEN;
        if(s.contains(TuyaLocalProtocol.SERVICE))bits|=SERVICE|A201_SEEN;
        if(s.contains(GATEWAY))bits|=GATEWAY_SERVICE;
        if(s.contains(WRITE)||s.contains(NOTIFY)||s.contains(READ)||s.contains(TuyaLocalProtocol.TX)||s.contains(TuyaLocalProtocol.RX))bits|=CHARACTERISTIC;
        return bits;
    }
    static boolean strong(int bits){return (bits&(SERVICE|SERVICE_DATA|CHARACTERISTIC))!=0;}
    static String label(int bits){
        if((bits&(FD50_SEEN|A201_SEEN))==(FD50_SEEN|A201_SEEN))return "Anúncio A201 + FD50 • sessão não confirmada";
        if((bits&FD50_SEEN)!=0)return "Anúncio FD50 • Tuya candidato; autenticação não confirmada";
        if((bits&A201_SEEN)!=0)return "Anúncio A201 • protocolo legado candidato";
        if(strong(bits))return "Característica Tuya candidata; autenticação necessária";
        if((bits&MANUFACTURER)!=0)return "Tuya candidato • fabricante 07D0";
        if((bits&GATEWAY_SERVICE)!=0)return "Possível provisionamento Tuya (1910); não prova controle BLE";
        return "";
    }
}
