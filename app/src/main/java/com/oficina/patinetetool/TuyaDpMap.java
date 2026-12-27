package com.oficina.patinetetool;
import org.json.*;
import java.util.*;

/** Reads the user's exported function/status_range/local_strategy; persists only decoded schema. */
final class TuyaDpMap {
    final TreeMap<Integer,TuyaDpDefinition> entries=new TreeMap<>();
    String product="";
    static JSONObject object(Object o)throws JSONException{
        if(o instanceof JSONObject)return (JSONObject)o;
        if(o instanceof String)return new JSONObject((String)o);
        return new JSONObject();
    }
    static JSONObject spec(JSONObject o)throws JSONException{
        if(o==null)return new JSONObject();
        return object(o.has("values")?o.opt("values"):o.opt("value"));
    }
    static int type(String s){switch(s.toLowerCase(Locale.ROOT)){
        case "boolean":case "bool":return 1;case "integer":case "value":return 2;case "string":return 3;
        case "enum":return 4;case "bitmap":case "fault":return 5;case "raw":return 0;default:return -1;}}
    static ArrayList<String> options(JSONObject desc){
        ArrayList<String> options=new ArrayList<>();JSONArray range=desc.optJSONArray("range");
        if(range!=null&&range.length()<=256)for(int i=0;i<range.length();i++){String v=range.optString(i);if(v.isEmpty()||v.length()>100||options.contains(v))return new ArrayList<>();options.add(v);}return options;
    }
    static TuyaDpMap parse(JSONObject root)throws JSONException{
        JSONObject functions=root.optJSONObject("function"),status=root.optJSONObject("status_range"),strategy=root.getJSONObject("local_strategy");
        TuyaDpMap m=new TuyaDpMap();if(strategy.length()>255)throw new JSONException("Mapa excessivo");
        for(Iterator<String> it=strategy.keys();it.hasNext();){
            String key=it.next();int id;try{id=Integer.parseInt(key);}catch(NumberFormatException e){continue;}
            JSONObject local=strategy.optJSONObject(key);if(local==null||id<1||id>255)continue;
            String code=local.optString("status_code","");
            JSONObject config=local.optJSONObject("config_item");if(config==null||!code.matches("[A-Za-z0-9_]{1,80}"))continue;
            String pid=config.optString("pid","");if(!pid.isEmpty()){if(!pid.matches("[A-Za-z0-9]{1,64}")||!m.product.isEmpty()&&!pid.equals(m.product))throw new JSONException("Mapa contém produtos diferentes");m.product=pid;}
            JSONObject r=status==null?null:status.optJSONObject(code),f=functions==null?null:functions.optJSONObject(code);
            String declared=config.optString("valueType",r==null?"":r.optString("type"));
            int type=type(declared);if(type<0)continue;
            if(r!=null&&type(r.optString("type",declared))!=type)continue;
            JSONObject desc=object(config.opt("valueDesc"));if(desc.length()==0&&r!=null)desc=spec(r);
            boolean sameFunction=f!=null&&type(f.optString("type"))==type;
            JSONObject fd=sameFunction?spec(f):new JSONObject();
            boolean direct="default".equals(local.optString("value_convert",""));
            JSONObject em=config.optJSONObject("enumMappingMap");
            if(em!=null&&em.length()>0)direct=false; // unknown enum remapping: retain raw indices.
            ArrayList<String> opts=options(desc);
            if(type==4&&sameFunction&&!opts.equals(options(fd)))sameFunction=false;
            if(type==2&&sameFunction){for(String k:new String[]{"min","max","scale","step"})if(!fd.has(k)||!desc.has(k)||fd.optLong(k,Long.MAX_VALUE)!=desc.optLong(k,Long.MIN_VALUE))sameFunction=false;}
            int scale=desc.optInt("scale",0);if(scale<0||scale>9)continue;
            String unit=desc.optString("unit","");if(unit.length()>40)continue;
            long min=desc.optLong("min",0),max=desc.optLong("max",0),step=desc.optLong("step",0);
            if(min<Integer.MIN_VALUE||max>Integer.MAX_VALUE||max<min||step<0||step>Integer.MAX_VALUE)continue;
            TuyaDpDefinition def=new TuyaDpDefinition(id,type,code,unit,scale,min,max,step,opts,sameFunction,direct);
            m.entries.put(id,def);
        }
        if(m.entries.isEmpty())throw new JSONException("Nenhum DP reconhecido no mapa");
        return m;
    }
    // Require every documented point to have been observed with its declared type.
    boolean completeMatch(TuyaDpMonitor monitor){
        if(entries.size()<3)return false;
        for(TuyaDpDefinition d:entries.values()){
            TuyaDpMonitor.Item i=monitor.latest.get(d.id);
            if(i==null||i.type!=d.type)return false;
        }
        return true;
    }
    TuyaDpDefinition speed(){
        TuyaDpDefinition found=null;
        for(TuyaDpDefinition d:entries.values())if(d.code.equals("speed")&&d.type==2&&d.defaultConversion&&!d.writable&&d.unit.equalsIgnoreCase("km/h")){
            if(found!=null)return null;found=d;
        }
        return found;
    }
    JSONObject normalized()throws JSONException{
        JSONObject top=new JSONObject();top.put("produto",product);JSONArray a=new JSONArray();
        for(TuyaDpDefinition e:entries.values())a.put(new JSONObject().put("id",e.id).put("tipo",e.type).put("code",e.code).put("unit",e.unit).put("scale",e.scale).put("min",e.min).put("max",e.max).put("step",e.step).put("options",new JSONArray(e.options)).put("writable",e.writable).put("direct",e.defaultConversion));
        return top.put("definicoes",a);
    }
    static TuyaDpMap fromNormalized(JSONObject top)throws JSONException{
        TuyaDpMap m=new TuyaDpMap();m.product=top.optString("produto","");JSONArray arr=top.getJSONArray("definicoes");
        if(arr.length()>255)throw new JSONException("Mapa excessivo");
        for(int i=0;i<arr.length();i++){JSONObject o=arr.getJSONObject(i);JSONArray opts=o.getJSONArray("options");ArrayList<String> values=new ArrayList<>();if(opts.length()>256)throw new JSONException("Enum excessivo");for(int j=0;j<opts.length();j++)values.add(opts.getString(j));
            TuyaDpDefinition e=new TuyaDpDefinition(o.getInt("id"),o.getInt("tipo"),o.getString("code"),o.getString("unit"),o.getInt("scale"),o.getLong("min"),o.getLong("max"),o.getLong("step"),values,o.getBoolean("writable"),o.getBoolean("direct"));m.entries.put(e.id,e);}
        return m;
    }
}
