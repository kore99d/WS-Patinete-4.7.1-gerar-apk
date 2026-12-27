package com.oficina.patinetetool;

import android.app.PendingIntent;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import java.lang.ref.WeakReference;
import java.util.ArrayList;

/** Alternative Android scan delivery channel. Explicit, non-exported receiver;
 *  no discovery or connection is started here. Orphaned sessions are stopped. */
public final class BleScanReceiver extends BroadcastReceiver {
    static final String ACTION="com.ws.eletronica.voltbench.BLE_SCAN_RESULT";
    static final String CLEANUP="com.ws.eletronica.voltbench.BLE_SCAN_STOP";
    private static WeakReference<BleLink> owner=new WeakReference<>(null);
    private static String active="";
    static void attach(BleLink link,String token){owner=new WeakReference<>(link);active=token;}
    static void detach(BleLink link,String token){if(owner.get()==link&&active.equals(token)){owner.clear();active="";}}
    static Intent intent(Context c,String action,String token){
        return new Intent(c,BleScanReceiver.class).setAction(action).setData(Uri.parse("ws-patinete://ble-scan/"+token));
    }
    static int mutable(){return Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0;}
    static PendingIntent scanIntent(Context c,String token,int flags){return PendingIntent.getBroadcast(c,0,intent(c,ACTION,token),flags|mutable());}
    static void stopOrphan(Context c,String token){
        try{
            PendingIntent p=scanIntent(c,token,PendingIntent.FLAG_NO_CREATE);if(p==null)return;
            BluetoothManager m=(BluetoothManager)c.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothLeScanner s=m==null||m.getAdapter()==null?null:m.getAdapter().getBluetoothLeScanner();
            if(s!=null)s.stopScan(p);p.cancel();
        }catch(RuntimeException ignored){}
    }
    @Override public void onReceive(Context c,Intent in){
        Uri u=in.getData();if(u==null||!"ws-patinete".equals(u.getScheme())||!"ble-scan".equals(u.getHost()))return;
        String token=u.getLastPathSegment();if(token==null||!token.matches("[0-9a-f-]{36}"))return;
        BleLink link=owner.get();
        if(CLEANUP.equals(in.getAction())){if(link!=null&&active.equals(token))link.pendingScanExpired(token);else stopOrphan(c,token);return;}
        if(!ACTION.equals(in.getAction()))return;
        if(link==null||!active.equals(token)){stopOrphan(c,token);return;}
        int error=in.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE,0);
        ArrayList<ScanResult> results;
        try{
            if(Build.VERSION.SDK_INT>=33)results=in.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT,ScanResult.class);
            else results=in.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT);
        }catch(RuntimeException e){results=null;}
        link.pendingScanResult(token,error,results);
    }
}
