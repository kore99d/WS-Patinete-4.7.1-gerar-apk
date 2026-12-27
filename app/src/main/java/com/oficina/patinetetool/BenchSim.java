package com.oficina.patinetetool;
/** Virtual bench only. No transport references; output lock is a simulation flag. */
final class BenchSim {
    double i=0,v=54.6,t=25,speed=0,targetI=0,targetSpeed=0,rampGoal=0,limitA=35,limitT=75;
    boolean running=false,locked=false,fault=false,ramp=false;double still=0;
    void reset(){i=0;v=54.6;t=25;speed=0;targetI=0;targetSpeed=0;still=0;running=true;locked=false;fault=false;ramp=false;}
    boolean set(double amps,double kmh,double maxA,double maxT){
        if(!running||locked||fault||!finite(amps,kmh,maxA,maxT)||amps<0||amps>100||kmh<0||kmh>70||maxA<=0||maxA>250||maxT<25||maxT>130)return false;
        if(amps>=maxA)return false;targetI=amps;targetSpeed=kmh;limitA=maxA;limitT=maxT;return true;
    }
    private static boolean finite(double... x){for(double n:x)if(!Double.isFinite(n))return false;return true;}
    void stop(){targetI=0;targetSpeed=0;ramp=false;}
    void emergency(){fault=true;stop();}
    boolean toggleLock(){if(!running||fault||still<1.5)return false;locked=!locked;stop();return true;}
    boolean rearm(){if(!running||!fault||still<1.5||Math.abs(i)>=limitA||t>=limitT)return false;fault=false;stop();return true;}
    Protocols.Sample step(double dt,double wheel,double gear,int poles){
        if(ramp&&!locked&&!fault){targetI=Math.min(rampGoal,targetI+dt*2);if(targetI>=rampGoal)ramp=false;}
        double aim=locked||fault?0:targetI, aimSpeed=locked||fault?0:targetSpeed;
        i+=(aim-i)*Math.min(1,dt*2);speed+=(aimSpeed-speed)*Math.min(1,dt*1.4);
        if(Math.abs(i)<.01)i=0;if(speed<.02)speed=0;
        t=Math.max(25,t+dt*(i*i*.0015-(t-25)*.06));v=Math.max(0,54.6-i*.12);
        if(speed<.05)still+=dt;else still=0;
        if(Math.abs(i)>=limitA||t>=limitT)emergency();
        Protocols.Sample s=new Protocols.Sample();s.source="SIMULAÇÃO";s.batteryA=i;s.voltage=v;s.temp=t;s.speed=speed;s.rpm=Protocols.rpm(speed,wheel,gear);s.erpm=s.rpm*poles;s.fault=fault?1:0;return s;
    }
}
