package com.oficina.patinetetool;
final class PickerFlowTests {
    static int n=0;static void check(boolean b,String m){n++;if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        PickerFlow f=new PickerFlow();String a="AA:BB:CC:DD:EE:FF",b="01:23:45:67:89:AB";
        long x=f.start(false);check(f.consume(x)==null,"no address before selection");
        check(f.selected(x,"not an address","activity")==PickerFlow.Status.WAIT,"reject malformed address");
        check(f.selected(x,a.toLowerCase(),"association callback")==PickerFlow.Status.READY,"modern callback");
        check(f.selected(x,a,"activity result")==PickerFlow.Status.READY,"same address from two callbacks");
        check(a.equals(f.consume(x)),"normalized result");
        check(f.consume(x)==null,"only once");
        f.selected(x,b,"late callback");check(f.consume(x)==null,"late callback ignored");
        long y=f.start(true);check(f.classic(),"classic selection tracked");
        f.selected(x,b,"stale generation");check(f.status()==PickerFlow.Status.WAIT,"stale event ignored");
        f.selected(y,b,"classic activity");f.cancel(y);check(f.consume(y)==null,"cancel before dispatch");
        long z=f.start(false);f.selected(z,a,"callback");check(f.selected(z,b,"activity")==PickerFlow.Status.FAILED,"conflicting identity fails closed");
        check(f.consume(z)==null,"no ambiguous connect");
        long w=f.start(false);f.fail(w);f.selected(w,a,"late");check(f.consume(w)==null,"failure ignores late event");
        long v=f.start(false);f.selected(v,b,"activity before callback");check(b.equals(f.consume(v)),"legacy result works");
        System.out.println("Android picker: "+n+" checks passed (event reducer, not an Android device).");
    }
}
