package com.oficina.patinetetool;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.util.*;

/** A user-started, bounded foreground service. No BLE scanning, packet capture, or Tuya data access. */
public final class HandoffService extends Service {
    static final String START="com.ws.eletronica.voltbench.HANDOFF_START",
        STOP="com.ws.eletronica.voltbench.HANDOFF_STOP";
    static final String SELECTED_ADDRESS="ws_selected_address";
    private String selectedAddress="";
    private static final String CHANNEL="ws_handoff";
    private static final int NOTIFICATION=3701;
    static final class Status {
        final boolean active,initialized,overflow;final long start,finished;final String detail;final List<HandoffTracker.Candidate> candidates;
        Status(boolean a,boolean i,boolean o,long s,long f,String d,List<HandoffTracker.Candidate> c){
            active=a;initialized=i;overflow=o;start=s;finished=f;detail=d;candidates=c;
        }
    }
    private static volatile Status current=new Status(false,false,false,0,0,"Nenhuma observação iniciada",Collections.emptyList());
    static Status status(){
        Status s=current;
        if(!s.active&&s.finished>0&&!HandoffTracker.fresh(SystemClock.elapsedRealtime(),s.finished)){
            Status expired=new Status(false,false,false,0,0,"Observação expirada. Inicie outra.",Collections.emptyList());
            if(current==s)current=expired;return expired;
        }
        return s;
    }
    private final Handler h=new Handler(Looper.getMainLooper());
    private HandoffTracker tracker;
    private long started;
    private boolean running;
    private BluetoothManager manager;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate();manager=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null||STOP.equals(i.getAction())){finish("Observação encerrada");return START_NOT_STICKY;}
        if(!START.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        started=SystemClock.elapsedRealtime();tracker=new HandoffTracker();running=true;selectedAddress=i.getStringExtra(SELECTED_ADDRESS);
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Identificação Bluetooth assistida",NotificationManager.IMPORTANCE_LOW));
            Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent show=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,HandoffService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("WS Patinete — identificando Bluetooth")
                .setContentText("Conecte e desconecte o aparelho no Tuya; volte ao WS.")
                .setContentIntent(show).setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(null,"Encerrar",stop).build()).build();
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(NOTIFICATION,n);
        }catch(RuntimeException e){finish("Android não permitiu observação em segundo plano: "+e.getClass().getSimpleName());return START_NOT_STICKY;}
        sample.run();
        return START_NOT_STICKY;
    }
    private Map<String,String> snapshot(){
        if(manager==null||(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED))throw new IllegalStateException("Bluetooth sem permissão");
        BluetoothAdapter a=manager.getAdapter();if(a==null||!a.isEnabled())throw new IllegalStateException("Bluetooth desligado");
        List<BluetoothDevice> ds=manager.getConnectedDevices(BluetoothProfile.GATT);
        if(ds==null)throw new IllegalStateException("Lista GATT indisponível");
        Map<String,String> m=new LinkedHashMap<>();
        for(BluetoothDevice d:ds){
            String address=d.getAddress();if(address==null)continue;
            String name=null;try{name=d.getName();}catch(RuntimeException ignored){}
            m.put(address.toUpperCase(Locale.ROOT),name);
        }
        return m;
    }
    private final Runnable sample=new Runnable(){public void run(){
        if(!running)return;
        long now=SystemClock.elapsedRealtime();
        if(now-started>=HandoffTracker.WINDOW_MS){finish("Prazo de 4 min encerrado");return;}
        try{
            Map<String,String> active=snapshot();boolean first=!tracker.initialized();
            tracker.observe(active,now);
            if(first&&selectedAddress!=null&&!selectedAddress.isEmpty()&&!tracker.selectActive(selectedAddress,active,now)){finish("O GATT escolhido já não estava ativo. Reconecte no Tuya e repita.");return;}
            current=new Status(true,tracker.initialized(),tracker.overflow(),started,0,"Observação em andamento",tracker.snapshot());
        }catch(RuntimeException e){finish("Observação interrompida: "+e.getMessage());return;}
        h.postDelayed(this,500);
    }};
    private void finish(String detail){
        if(running){
            running=false;h.removeCallbacks(sample);
            current=new Status(false,tracker!=null&&tracker.initialized(),tracker!=null&&tracker.overflow(),started,SystemClock.elapsedRealtime(),detail,tracker==null?Collections.emptyList():tracker.snapshot());
        }
        try{stopForeground(STOP_FOREGROUND_REMOVE);}catch(RuntimeException ignored){}
        stopSelf();
    }
    @Override public void onDestroy(){
        if(running){running=false;h.removeCallbacks(sample);current=new Status(false,tracker.initialized(),tracker.overflow(),started,SystemClock.elapsedRealtime(),"Observação encerrada",tracker.snapshot());}
        super.onDestroy();
    }
}
