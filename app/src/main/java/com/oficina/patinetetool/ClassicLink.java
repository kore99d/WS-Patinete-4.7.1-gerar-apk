package com.oficina.patinetetool;
import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.os.*;
import java.io.*;
import java.util.UUID;

/** Secure RFCOMM SPP, receive-only diagnostic transport. No arbitrary motor writes. */
@SuppressLint("MissingPermission")
final class ClassicLink {
    interface Listener {void state(String s);void data(byte[] b);void closed(String why);}
    private static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Listener listener;
    private BluetoothSocket socket;
    private long generation;
    private boolean connected,connecting;
    ClassicLink(Listener l){listener=l;}
    boolean connected(){return connected;}
    boolean connecting(){return connecting;}
    void connect(BluetoothDevice device){
        close();final long g=++generation;connecting=true;
        listener.state("Conectando Bluetooth clássico SPP…");
        try{socket=device.createRfcommSocketToServiceRecord(SPP);}
        catch(Exception e){connecting=false;listener.closed("SPP indisponível: "+e.getMessage());return;}
        final BluetoothSocket s=socket;
        main.postDelayed(()->{if(g==generation&&!connected){close();listener.closed("Tempo esgotado SPP; verifique perfil serial e pareamento");}},30000);
        Thread t=new Thread(()->{
            try{
                s.connect();InputStream in=s.getInputStream();
                main.post(()->{if(g==generation){connecting=false;connected=true;listener.state("Bluetooth clássico SPP conectado • captura passiva");}});
                byte[] buf=new byte[512];int n;
                while((n=in.read(buf))>=0){if(n==0)continue;byte[] p=java.util.Arrays.copyOf(buf,n);main.post(()->{if(g==generation)listener.data(p);});}
                main.post(()->{if(g==generation){close();listener.closed("SPP encerrado pelo dispositivo");}});
            }catch(Exception e){main.post(()->{if(g==generation){close();listener.closed("SPP: "+e.getClass().getSimpleName()+" • "+e.getMessage());}});}
            finally{try{s.close();}catch(IOException ignored){}}
        },"voltbench-spp");t.setDaemon(true);t.start();
    }
    void close(){
        generation++;connected=false;connecting=false;BluetoothSocket old=socket;socket=null;
        if(old!=null)try{old.close();}catch(IOException ignored){}
    }
}
