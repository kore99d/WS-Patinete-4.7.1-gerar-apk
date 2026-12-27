package com.oficina.patinetetool;
import java.nio.*;
import java.util.Arrays;

/** Exact documented COMM_GET_MCCONF_TEMP response. No torque/RPM actuation. */
final class VescLimits {
    static final int GET=91, SET=48;
    final float[] values; final int poles; final float gear,wheel;
    private VescLimits(float[] v,int p,float g,float w){values=v.clone();poles=p;gear=g;wheel=w;}
    static VescLimits parse(byte[] p){
        if(p.length!=50 || (p[0]&255)!=GET)return null;
        ByteBuffer b=ByteBuffer.wrap(p);b.get();float[] f=new float[10];
        for(int i=0;i<10;i++){f[i]=b.getFloat();if(!Float.isFinite(f[i]))return null;}
        int poles=b.get()&255;float gear=b.getFloat(),wheel=b.getFloat();
        if(poles<2||poles>200||poles%2!=0||!Float.isFinite(gear)||gear<.1f||gear>100||!Float.isFinite(wheel)||wheel<.05f||wheel>2)return null;
        if(f[0]<0||f[0]>1||f[1]<=0||f[1]>1||f[2]>0||f[2]<-500000||f[3]<=0||f[3]>500000
            ||f[4]<0||f[4]>f[5]||f[5]>1||f[6]>0||f[6]<-1000000||f[7]<=0||f[7]>1000000||f[8]>0||f[8]<-1000||f[9]<=0||f[9]>1000)return null;
        return new VescLimits(f,poles,gear,wheel);
    }
    static boolean supported(int major,int minor){return (major==5&&minor==3)||(major==6&&minor==0);}
    double maxKmh(){return values[3]/(poles/2.0)/gear*Math.PI*wheel*60/1000;}
    VescLimits restrict(double kmh,double battery,double motorPercent){
        if(!Double.isFinite(kmh)||!Double.isFinite(battery)||!Double.isFinite(motorPercent)||kmh<1||kmh>70||kmh>maxKmh()+.00001||battery<.1||battery>100||battery>values[9]||motorPercent<1||motorPercent>values[1]*100+.00001)
            throw new IllegalArgumentException("Fora dos limites lidos");
        float[] v=values.clone();v[3]=Math.min(v[3],(float)(kmh*1000/(Math.PI*wheel*60)*gear*(poles/2.0)));
        v[9]=Math.min(v[9],(float)battery);v[1]=Math.min(v[1],(float)(motorPercent/100));return new VescLimits(v,poles,gear,wheel);
    }
    byte[] payload(){ByteBuffer b=ByteBuffer.allocate(45);b.put((byte)SET).put((byte)0).put((byte)0).put((byte)1).put((byte)0);for(float f:values)b.putFloat(f==0?0:f);return b.array();}
    byte[] readback(){ByteBuffer b=ByteBuffer.allocate(50);b.put((byte)GET);for(float f:values)b.putFloat(f);b.put((byte)poles).putFloat(gear).putFloat(wheel);return b.array();}
    boolean same(VescLimits other){return other!=null&&Arrays.equals(readback(),other.readback());}
    boolean allowedWithin(VescLimits original){
        if(original==null||poles!=original.poles||gear!=original.gear||wheel!=original.wheel)return false;
        for(int i=0;i<10;i++)if(i==1||i==3||i==9){if(values[i]>original.values[i])return false;}else if(values[i]!=original.values[i])return false;
        return true;
    }
}
