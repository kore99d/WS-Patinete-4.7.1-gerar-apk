package com.oficina.patinetetool;

import java.util.*;

/** Pure policy layer: explicit scan admission, deadlines and error explanations. */
final class DiscoveryPolicy {
    static final long SCAN_MS=30000, MIN_RESTART_MS=3000, WINDOW_MS=30000;
    static final int MAX_STARTS=4;
    private final ArrayDeque<Long> starts=new ArrayDeque<>();
    private long cooldownUntil;
    void failed(int code,long now){if(code==6)cooldownUntil=Math.max(cooldownUntil,now+WINDOW_MS);}
    long waitMs(long now){
        while(!starts.isEmpty()&&now-starts.peekFirst()>=WINDOW_MS)starts.removeFirst();
        long delay=starts.isEmpty()?0:Math.max(0,MIN_RESTART_MS-(now-starts.peekLast()));
        if(starts.size()>=MAX_STARTS)delay=Math.max(delay,WINDOW_MS-(now-starts.peekFirst()));
        return Math.max(delay,Math.max(0,cooldownUntil-now));
    }
    boolean begin(long now){if(waitMs(now)>0)return false;starts.addLast(now);return true;}
    static String failure(int code){
        switch(code){
            case 1:return "Já existe uma busca ativa";
            case 2:return "Falha ao registrar scanner Bluetooth";
            case 3:return "Erro interno da pilha Bluetooth";
            case 4:return "Método de busca não suportado pelo aparelho";
            case 5:return "Recursos Bluetooth esgotados";
            case 6:return "Limite de buscas do Android; aguarde 30 s";
            default:return "Erro de busca não reconhecido";
        }
    }
    static String hint(int count,int packets,boolean extended){
        if(count>0)return count+" anúncios únicos • "+packets+" eventos";
        return "Nenhum anúncio recebido. Confira Bluetooth, localização, permissões, tela ligada e outros apps conectados. "+(extended?"Tente BLE padrão.":"Tente BLE estendido ou Bluetooth clássico.");
    }
    static String family(String advertised,String name) {
        String a=(advertised==null?"":advertised).toLowerCase(Locale.ROOT);
        String n=(name==null?"":name).toLowerCase(Locale.ROOT);
        if(a.contains("0000ff00-"))return "FF00 — candidato BMS (JBD/Daly)";
        if(n.contains("xiaoxiang")||n.startsWith("jbd")||n.contains("jiabaida"))return "Nome candidato JBD BMS";
        if(n.contains("daly"))return "Nome candidato Daly BMS";
        if(n.contains("kcq"))return "Nome candidato KCQ Scooter";
        if(n.contains("youfs")||n.contains("yfs-z1"))return "Nome candidato YouFs";
        if(n.contains("lenzod"))return "Nome candidato LENZOD";
        if(n.contains("xbot")||n.contains("lebitec")||n.contains("x0robot"))return "Nome candidato XBOT/LebiTEC";
        if(n.contains("minirobot")||n.contains("365go"))return "Nome candidato OEM";
        if(a.contains("0000d0ff-3c17-d293-8e48-14fe2e4da212"))return "NAVEE D0FF (candidato)";
        if(a.contains("0000f1f0-"))return "Hiboy F1F0 (candidato)";
        if(a.contains("0000fe95-"))return "Xiaomi FE95 (candidato)";
        if(a.contains("6e400001-b5a3-f393-e0a9-e50e24dcca9e"))return "Nordic UART (NUS)";
        if(a.contains("0000ffe0-"))return "serial BLE FFE0";
        if(a.contains("0000fff0-"))return "serial BLE FFF0";
        if(n.contains("scooter")||n.contains("ninebot")||n.contains("foston")||n.contains("hiboy")||n.contains("vesc"))return "Nome sugestivo; protocolo desconhecido";
        return "";
    }
}
