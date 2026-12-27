package com.oficina.patinetetool;
final class BenchRange {
    private BenchRange(){}
    static boolean valid(double speed,double battery){
        return Double.isFinite(speed)&&Double.isFinite(battery)&&speed>=0&&speed<=70&&battery>=0&&battery<=100;
    }
}
