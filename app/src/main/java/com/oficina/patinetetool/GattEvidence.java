package com.oficina.patinetetool;
import java.util.*;

/** Describes only observed UUIDs and characteristic properties, never authentication. */
final class GattEvidence {
    static final class Attribute {
        final String service,uuid;final int properties;
        Attribute(String service,String uuid,int properties){this.service=service;this.uuid=uuid;this.properties=properties;}
        boolean has(int flags){return (properties&flags)!=0;}
        @Override public String toString(){return uuid+" propriedades=0x"+Integer.toHexString(properties).toUpperCase(Locale.ROOT)+(has(2)?" R":"")+(has(4|8)?" W":"")+(has(16|32)?" N/I":"");}
    }
    static String family(Collection<String> services,List<Attribute> attributes){
        boolean fd=services.contains(TuyaFingerprint.FD50),a=services.contains(TuyaLocalProtocol.SERVICE);
        boolean fdTx=has(attributes,TuyaFingerprint.FD50,TuyaFingerprint.WRITE,4|8),fdRx=has(attributes,TuyaFingerprint.FD50,TuyaFingerprint.NOTIFY,16|32);
        boolean aTx=has(attributes,TuyaLocalProtocol.SERVICE,TuyaLocalProtocol.TX,4),aRx=has(attributes,TuyaLocalProtocol.SERVICE,TuyaLocalProtocol.RX,16|32);
        ArrayList<String> found=new ArrayList<>();
        if(fd)found.add("FD50 presente"+(fdTx&&fdRx?" (TX/RX Tuya compatíveis com os UUIDs publicados)":" (par TX/RX publicado não encontrado)")+" — versão exata e autenticação não comprovadas.");
        if(a)found.add("A201 presente"+(aTx&&aRx?" (par legado 2B11/2B10 presente)":" (par legado não comprovado)")+" — anúncio e credencial autorizada necessários para sessão local.");
        if(services.contains(TuyaFingerprint.GATEWAY))found.add("1910 presente — serviço de provisionamento candidato.");
        if(found.isEmpty())found.add("FD50/A201 não encontrados nos serviços reais; não inferir Tuya pelo nome ou pelo anúncio.");
        return String.join("\n",found);
    }
    private static boolean has(List<Attribute> xs,String svc,String uuid,int bits){
        for(Attribute x:xs)if(svc.equals(x.service)&&uuid.equals(x.uuid)&&x.has(bits))return true;
        return false;
    }
    static String inventory(Collection<String> services,List<Attribute> attributes){
        StringBuilder out=new StringBuilder();
        for(String service:services){out.append(service).append('\n');for(Attribute a:attributes)if(service.equals(a.service))out.append("  ").append(a).append('\n');}
        return out.toString().trim();
    }
}
