package com.oficina.patinetetool;
import android.hardware.usb.*;
import com.hoho.android.usbserial.driver.*;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Uses upstream MIT-licensed usb-serial-for-android, not invented vendor USB requests. */
final class UsbSerialLink {
    interface Listener {void data(byte[] bytes);void log(String s);void closed();}
    private volatile UsbSerialPort port;
    private final AtomicBoolean running=new AtomicBoolean(false);
    private Thread reader;
    private final Listener l;
    UsbSerialLink(Listener l){this.l=l;}
    boolean open(UsbManager manager,UsbDevice device,int baud){
        close();
        UsbSerialDriver driver=UsbSerialProber.getDefaultProber().probeDevice(device);
        if(driver==null){l.log("Nenhum driver USB serial reconhecido para o VID/PID.");return false;}
        List<UsbSerialPort> ports=driver.getPorts();
        if(ports.size()!=1){l.log("Adaptador multiporta: seleção de canal ainda não implementada.");return false;}
        UsbDeviceConnection conn=manager.openDevice(device);
        if(conn==null){l.log("USB não abriu; verifique permissão");return false;}
        UsbSerialPort p=ports.get(0);
        try{p.open(conn);p.setParameters(baud,8,UsbSerialPort.STOPBITS_1,UsbSerialPort.PARITY_NONE);}
        catch(Exception e){l.log("USB serial: "+e.getMessage());try{p.close();}catch(Exception ignored){}conn.close();return false;}
        // No deliberate DTR/RTS assertion or arbitrary MCU reset.
        port=p;running.set(true);l.log("Driver: "+driver.getClass().getSimpleName()+"; "+baud+" bps, 8N1");
        reader=new Thread(()->{byte[] buf=new byte[512];while(running.get()&&port==p){
            try{int n=p.read(buf,250);if(n>0)l.data(Arrays.copyOf(buf,n));}
            catch(Exception e){if(port==p)l.log("USB leitura: "+e.getMessage());break;}
        }if(port==p&&running.get()){running.set(false);l.closed();}},"usb-serial-reader");reader.start();return true;
    }
    boolean connected(){return running.get()&&port!=null;}
    synchronized boolean send(byte[] bytes){UsbSerialPort p=port;if(!connected())return false;try{p.write(bytes,500);return true;}catch(Exception e){return false;}}
    synchronized void close(){running.set(false);UsbSerialPort p=port;port=null;if(p!=null)try{p.close();}catch(Exception ignored){}}
}
