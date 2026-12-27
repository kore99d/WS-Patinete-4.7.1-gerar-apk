package com.oficina.patinetetool;
import java.util.*;
/** Stores editable numeric form values only; never a command or a hardware authorization. */
final class ParameterDraft {
    private static final class Spec {
        final double min,max;final boolean integer;final String initial;
        Spec(double a,double b,boolean i,String d){min=a;max=b;integer=i;initial=d;}
    }
    private static final LinkedHashMap<String,Spec> SPECS=new LinkedHashMap<>();
    static {
        add("roda_pol",0.01,100,false,"10");add("relacao",0.01,100,false,"1");add("pares_polos",1,100,true,"15");
        add("aviso_A",0.01,100000,false,"");add("aviso_C",0.01,1000,false,"");
        add("vesc_kmh",1,70,false,"");add("vesc_bateria_A",.1,1000,false,"");add("vesc_motor_pct",1,100,false,"");
        add("hiboy_kmh",5,25,true,"15");add("lab_A",0,100,false,"10");add("lab_kmh",0,70,false,"25");
        add("sim_A",0,200,false,"15");add("sim_kmh",0,70,false,"45");add("sim_corte_A",.01,250,false,"35");add("sim_corte_C",25,130,false,"75");
        add("ensaio_A",0,100,false,"");add("ensaio_kmh",0,70,false,"");
    }
    private static void add(String name,double a,double b,boolean i,String d){SPECS.put(name,new Spec(a,b,i,d));}
    private final LinkedHashMap<String,String> fields=new LinkedHashMap<>();
    ParameterDraft(){reset();}
    void reset(){fields.clear();for(Map.Entry<String,Spec> e:SPECS.entrySet())fields.put(e.getKey(),e.getValue().initial);}
    Set<String> keys(){return Collections.unmodifiableSet(SPECS.keySet());}
    String get(String k){if(!SPECS.containsKey(k))throw new IllegalArgumentException("Chave inválida");return fields.get(k);}
    void set(String k,String v){if(!SPECS.containsKey(k))throw new IllegalArgumentException("Chave inválida");fields.put(k,v==null?"":v);}
    static boolean valid(String key,String raw){
        Spec spec=SPECS.get(key);if(spec==null||raw==null||raw.length()>40)return false;
        String s=raw.trim();if(s.isEmpty())return true; // incomplete draft, not a usable command
        try{double n=Double.parseDouble(s.replace(',','.'));return Double.isFinite(n)&&n>=spec.min&&n<=spec.max&&(!spec.integer||n==Math.rint(n));}
        catch(NumberFormatException e){return false;}
    }
    List<String> invalid(){ArrayList<String> out=new ArrayList<>();for(String key:SPECS.keySet())if(!valid(key,get(key)))out.add(key);return out;}
    Map<String,String> snapshot(){return new LinkedHashMap<>(fields);}
    boolean restore(Map<String,String> m){
        if(m==null||m.isEmpty())return false;
        for(Map.Entry<String,String> e:m.entrySet())if(!valid(e.getKey(),e.getValue()))return false;
        reset();for(Map.Entry<String,String> e:m.entrySet())set(e.getKey(),e.getValue());return true;
    }
}
