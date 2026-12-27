package com.oficina.patinetetool;
import java.math.BigDecimal;
import java.util.*;

/** A normalized, user-authorized definition. Values are wire integers, never guessed scales. */
final class TuyaDpDefinition {
    final int id,type,scale;
    final String code,unit;
    final boolean writable,defaultConversion;
    final long min,max,step;
    final List<String> options;
    TuyaDpDefinition(int id,int type,String code,String unit,int scale,long min,long max,long step,List<String> options,boolean writable,boolean defaultConversion){
        if(id<1||id>255||type<0||type>5||code==null||!code.matches("[A-Za-z0-9_]{1,80}")||scale<0||scale>9||unit==null||unit.length()>40)throw new IllegalArgumentException("Definição inválida");
        this.id=id;this.type=type;this.code=code;this.unit=unit;this.scale=scale;this.min=min;this.max=max;this.step=step;
        this.options=Collections.unmodifiableList(new ArrayList<>(options));this.writable=writable;this.defaultConversion=defaultConversion;
    }
    String value(String raw){
        try{
            if(type==2&&defaultConversion)return BigDecimal.valueOf(Long.parseLong(raw),scale).stripTrailingZeros().toPlainString()+(unit.isEmpty()?"":" "+unit);
            if(type==1&&defaultConversion&&displayValueValid(raw))return raw.equals("true")?"Ligado (true)":"Desligado (false)";
            if(type==4&&defaultConversion){int i=Integer.parseInt(raw);if(i>=0&&i<options.size())return optionLabel(options.get(i))+" (enum "+i+")";}
        }catch(RuntimeException ignored){}
        return raw+" (bruto)";
    }
    static String optionLabel(String option){
        switch(option){
            case "normal":return "Normal";case "device_fault":return "Falha detectada";
            case "km":return "Quilômetros";case "mile":return "Milhas";
            case "level_1":return "Nível 1";case "level_2":return "Nível 2";case "level_3":return "Nível 3";
            case "zero_start":return "Partida do zero";case "not_zero_start":return "Partida com impulso";
            default:return option;
        }
    }
    String label(){
        switch(code){
            case "blelock_switch":return "Antifurto";
            case "battery_percentage":return "Bateria";
            case "speed":return "Velocidade";
            case "ridetime_once":return "Tempo da viagem";
            case "mileage_total":return "Quilometragem total";
            case "mileage_once":return "Distância da viagem";
            case "unit_set":return "Unidade de medida";
            case "headlight":case "headlight_switch":case "light_switch":case "light":case "head_light":return "Farol / iluminação";
            case "cruise":case "cruise_switch":return "Controle de cruzeiro";
            case "level":case "gear":case "speed_mode":return "Modo de condução";
            case "start_mode":return "Modo de partida";
            case "battery_status":return "Estado da bateria";
            case "status":return "Estado / falha do dispositivo";
            case "fault_detection":return "Solicitação de diagnóstico";
            default:return code;
        }
    }
    boolean displayValueValid(String raw){
        if(type==1)return raw.equals("true")||raw.equals("false");
        if(type==4)try{int n=Integer.parseInt(raw);return n>=0&&n<options.size()&&n<=255;}catch(Exception e){return false;}
        if(type==2)try{long n=Long.parseLong(raw);return step>0&&min<=max&&n>=min&&n<=max&&(n-min)%step==0;}catch(Exception e){return false;}
        return false;
    }
    boolean navigationWrite(){
        if(!writable||!defaultConversion)return false;
        if(type==1)return code.equals("blelock_switch")||code.equals("cruise_switch");
        if(type==4&&code.equals("level"))return options.equals(Arrays.asList("level_1","level_2","level_3"));
        return type==4&&code.equals("start_mode")&&options.equals(Arrays.asList("zero_start","not_zero_start"));
    }
    boolean diagnosticWrite(){return writable&&defaultConversion&&type==1&&code.equals("fault_detection");}
    boolean supportedWrite(){return safeDisplayWrite()||navigationWrite()||diagnosticWrite();}
    boolean permits(String raw){return supportedWrite()&&displayValueValid(raw)&&(!diagnosticWrite()||raw.equals("true"));}
    boolean needsStationary(){return navigationWrite()||diagnosticWrite();}
    boolean safeDisplayWrite(){
        if(!writable||!defaultConversion)return false;
        if(type==1)return Arrays.asList("headlight","headlight_switch","light_switch","head_light","light","lamp_switch").contains(code);
        return type==4&&code.equals("unit_set")&&options.size()==2&&new HashSet<>(options).equals(new HashSet<>(Arrays.asList("km","mile")));
    }
}
