package com.oficina.patinetetool;

import java.util.Locale;

/** Only starts a connection after a user-selected device is returned by Android.
 * Guards against stale, duplicate, cancelled or reordered platform callbacks. */
final class PickerFlow {
    enum Status { WAIT, READY, CANCELLED, FAILED }
    private long generation;
    private boolean active, classic;
    private String candidate="", source="";
    private Status status=Status.CANCELLED;
    long start(boolean classic){generation++;active=true;this.classic=classic;candidate="";source="";status=Status.WAIT;return generation;}
    boolean accepts(long ticket){return active&&ticket==generation;}
    boolean classic(){return classic;}
    String address(){return candidate;}
    String source(){return source;}
    Status status(){return status;}
    static boolean valid(String a){return a!=null&&a.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}");}
    Status selected(long ticket,String address,String reason){
        if(!accepts(ticket))return status;
        if(!valid(address))return status;
        String normalized=address.toUpperCase(Locale.ROOT);
        if(!candidate.isEmpty()&&!candidate.equals(normalized)){finish(Status.FAILED);return status;}
        candidate=normalized;source=reason;status=Status.READY;return status;
    }
    Status cancel(long ticket){if(accepts(ticket))finish(Status.CANCELLED);return status;}
    Status fail(long ticket){if(accepts(ticket))finish(Status.FAILED);return status;}
    String consume(long ticket){
        if(!accepts(ticket)||status!=Status.READY)return null;
        String a=candidate;active=false;return a;
    }
    private void finish(Status next){active=false;candidate="";source="";status=next;}
}
