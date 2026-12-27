package com.oficina.patinetetool;
import org.json.*;
public final class TuyaDpMapTests {
    static int count;
    static void check(boolean b,String msg){count++;if(!b)throw new AssertionError(msg);}
    static JSONObject spec(String type,JSONObject desc)throws Exception{return new JSONObject().put("type",type).put("value",desc.toString());}
    static JSONObject strategy(String code,String type,JSONObject desc,String pid)throws Exception{
        return new JSONObject().put("value_convert","default").put("status_code",code).put("config_item",new JSONObject().put("valueType",type).put("valueDesc",desc.toString()).put("pid",pid).put("enumMappingMap",new JSONObject()));
    }
    public static void main(String[] args)throws Exception{
        JSONObject supplied=new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("app/src/main/assets/tuya-smart-mobility-7k4r1iry.json")),java.nio.charset.StandardCharsets.UTF_8));
        TuyaDpMap actual=TuyaDpMap.parse(supplied);
        check(actual.entries.size()==14&&actual.product.equals("7k4r1iry"),"actual sanitized product");
        int writable=0;for(TuyaDpDefinition d:actual.entries.values())if(d.writable&&d.supportedWrite())writable++;
        check(writable==7,"seven actual supported factory commands");
        check(actual.speed().id==2&&actual.speed().value("123").equals("12.3 km/h"),"real speed DP and scale");
        check(actual.entries.get(5).code.equals("mileage_once"),"DP5 is mileage, not speed");
        check(actual.entries.get(11).options.equals(java.util.Arrays.asList("km","mile"))&&actual.entries.get(14).permits("2"),"actual enum order");
        check(actual.entries.get(26).permits("true")&&!actual.entries.get(26).permits("false"),"diagnostic request only");
        check(!actual.entries.containsKey(101)&&!actual.entries.containsKey(102)&&!actual.entries.containsKey(103),"unmapped custom ids never guessed");

        JSONObject range=new JSONObject().put("min",0).put("max",100000).put("scale",1).put("step",1).put("unit","km");
        JSONObject enums=new JSONObject().put("range",new JSONArray().put("km").put("mile"));
        JSONObject empty=new JSONObject();
        JSONObject f=new JSONObject().put("headlight_switch",spec("Boolean",empty)).put("unit_set",spec("Enum",enums));
        JSONObject r=new JSONObject().put("mileage_total",spec("Integer",range)).put("unit_set",spec("Enum",enums)).put("headlight_switch",spec("Boolean",empty));
        JSONObject s=new JSONObject().put("12",strategy("mileage_total","Integer",range,"synthetic")).put("8",strategy("headlight_switch","Boolean",empty,"synthetic")).put("11",strategy("unit_set","Enum",enums,"synthetic"));
        JSONObject root=new JSONObject().put("function",f).put("status_range",r).put("local_strategy",s).put("local_key","SYNTHETIC_SECRET");
        TuyaDpMap map=TuyaDpMap.parse(root);
        check(map.entries.size()==3&&map.product.equals("synthetic"),"3 mapped points");
        check(map.entries.get(12).value("1486").equals("148.6 km"),"scale");
        check(map.entries.get(8).safeDisplayWrite()&&map.entries.get(11).safeDisplayWrite(),"schema-selected controls");
        check(!map.entries.get(12).writable,"read only");
        check(!map.normalized().toString().contains("SYNTHETIC_SECRET"),"not retaining extraneous credentials");
        check(TuyaDpMap.fromNormalized(map.normalized()).entries.get(11).safeDisplayWrite(),"persist normalized");
        s.getJSONObject("11").getJSONObject("config_item").put("enumMappingMap",new JSONObject().put("0","mile"));
        check(!TuyaDpMap.parse(root).entries.get(11).safeDisplayWrite(),"unverified remapping forbidden");
        s.getJSONObject("8").put("value_convert","unknown");
        check(!TuyaDpMap.parse(root).entries.get(8).safeDisplayWrite(),"unknown conversion forbidden");
        s.getJSONObject("8").getJSONObject("config_item").put("pid","other");
        try{TuyaDpMap.parse(root);throw new AssertionError("mixed products allowed");}catch(JSONException ok){count++;}
        System.out.println("Tuya schema: "+count+" checks OK (synthetic JSON)");
    }
}
