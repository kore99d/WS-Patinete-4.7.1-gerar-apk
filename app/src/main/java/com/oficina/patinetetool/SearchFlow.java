package com.oficina.patinetetool;

import java.util.*;

/** Single-tap search plan. Pure state, testable without Android. No implicit device connection. */
final class SearchFlow {
    enum Stage { BLE, EXTENDED, CLASSIC, TUYA, TUYA_EXTENDED, TUYA_INTENT, ADDRESS, CONTROLLERS }
    interface Port {
        void stageStarted(long ticket,Stage stage);
        void completed(String detail,boolean cancelled);
        void cancelRadio();
    }
    private final Port port;
    private final ArrayDeque<Stage> stages=new ArrayDeque<>();
    private final ArrayList<String> evidence=new ArrayList<>();
    private long serial,activeTicket;
    private Stage active;
    SearchFlow(Port p){port=p;}
    boolean running(){return active!=null;}
    Stage stage(){return active;}
    boolean accepts(long ticket){return running()&&activeTicket==ticket;}
    void start(boolean extended){
        if(running())return;
        evidence.clear();stages.clear();stages.add(Stage.BLE);
        if(extended)stages.add(Stage.EXTENDED);
        stages.add(Stage.CLASSIC);advance();
    }
    void targeted(boolean extended){
        if(running())return;
        evidence.clear();stages.clear();stages.add(Stage.TUYA);
        if(extended)stages.add(Stage.TUYA_EXTENDED);
        stages.add(Stage.TUYA_INTENT);advance();
    }
    void single(Stage s){if(running())return;evidence.clear();stages.clear();stages.add(s);advance();}
    private void advance(){
        active=stages.pollFirst();
        if(active==null){port.completed(String.join(" • ",evidence),false);return;}
        activeTicket=++serial;
        port.stageStarted(activeTicket,active);
    }
    void finished(long ticket,String detail){
        if(!accepts(ticket))return;
        evidence.add(active.name()+": "+detail);active=null;advance();
    }
    void stop(){
        if(!running())return;
        active=null;stages.clear();++serial;port.cancelRadio();port.completed("Busca interrompida",true);
    }
}
