package com.oficina.patinetetool;

import java.util.*;

/** Session-local, decoded and authenticated data point history. No actuator I/O. */
final class TuyaDpMonitor {
    static final int MAX_HISTORY=20000;
    static final class Item {
        final int id,type;
        final String value;
        final long wall,elapsed;
        Item(TuyaLocalProtocol.Point p,long wall,long elapsed){id=p.id;type=p.type;value=p.value;this.wall=wall;this.elapsed=elapsed;}
    }
    final TreeMap<Integer,Item> latest=new TreeMap<>(), baseline=new TreeMap<>();
    final ArrayDeque<Item> history=new ArrayDeque<>();
    void clear(){latest.clear();baseline.clear();history.clear();}
    void add(List<TuyaLocalProtocol.Point> points,long wall,long elapsed){
        for(TuyaLocalProtocol.Point p:points){
            Item i=new Item(p,wall,elapsed);latest.put(p.id,i);
            if(history.size()==MAX_HISTORY)history.removeFirst();history.addLast(i);
        }
    }
    void mark(){baseline.clear();baseline.putAll(latest);}
    boolean changed(int id){Item a=baseline.get(id),b=latest.get(id);return a!=null&&b!=null&&(a.type!=b.type||!a.value.equals(b.value));}
    List<Item> numericSeries(int id,int limit){
        ArrayList<Item> result=new ArrayList<>();
        for(Iterator<Item> it=history.descendingIterator();it.hasNext()&&result.size()<limit;){
            Item i=it.next();if(i.id==id&&i.type==2)try{Long.parseLong(i.value);result.add(i);}catch(NumberFormatException ignored){}
        }
        Collections.reverse(result);return result;
    }
    static String kind(int t){switch(t){case 0:return "RAW";case 1:return "Booleano";case 2:return "Numérico";case 3:return "Texto";case 4:return "Enum";case 5:return "Bitmap";default:return "Desconhecido";}}
    static String display(Item i){return i==null?"—":i.type==1?("true".equals(i.value)?"Sim / true":"Não / false"):i.value;}
    boolean mobilityPattern(){
        int[][] required={{1,1},{2,2},{3,2},{5,2},{6,2},{8,1},{11,4},{12,2},{13,1},{14,4},{16,4},{19,4},{25,4},{26,1},{27,4},{38,1},{101,2},{102,2},{103,2}};
        for(int[] p:required){Item i=latest.get(p[0]);if(i==null||i.type!=p[1])return false;}return true;
    }
    static String hint(int id,int type){
        if(id==1&&type==1)return "Antifurto (referência Tuya)";
        if(id==3&&type==2)return "Bateria (referência Tuya)";
        if(id==5&&type==2)return "Velocidade (referência Tuya)";
        if(id==6&&type==2)return "Tempo de viagem (referência Tuya)";
        if(id==11&&type==4)return "Unidades (referência Tuya)";
        if(id==12&&type==2)return "Quilometragem total (referência Tuya)";
        if(id==27&&type==4)return "Estado do veículo (referência Tuya)";
        if(id>=101&&id<=103&&type==2)return "Parâmetro personalizado — função a confirmar";
        return "Função ainda não identificada";
    }
    static String cell(String v){if(v==null)v="";String check=v.trim();if(check.startsWith("=")||check.startsWith("+")||check.startsWith("@")||check.startsWith("-")&&!check.matches("-[0-9]+"))v="'"+v;return "\""+v.replace("\"","\"\"")+"\"";}
    String csv(){
        StringBuilder b=new StringBuilder("timestamp_ms,dp_id,tipo,valor_bruto\n");
        for(Item i:history)b.append(i.wall).append(',').append(i.id).append(',').append(i.type).append(',').append(cell(i.value)).append('\n');
        return b.toString();
    }
    long age(long now,Item item){return item==null?Long.MAX_VALUE:Math.max(0,now-item.elapsed);}
}
