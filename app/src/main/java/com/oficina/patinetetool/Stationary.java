package com.oficina.patinetetool;
/** Timestamped continuous evidence, never initialized as stationary. */
final class Stationary {
    long start=-1,last=-1;int count;
    void clear(){start=last=-1;count=0;}
    void sample(long now,boolean still){
        if(!still){clear();return;}
        if(last<0||now<=last||now-last>1100){start=now;count=1;}else count++;
        last=now;
    }
    boolean ready(long now){return count>=3&&last>=0&&now>=last&&now-last<=750&&last-start>=1500;}
}
