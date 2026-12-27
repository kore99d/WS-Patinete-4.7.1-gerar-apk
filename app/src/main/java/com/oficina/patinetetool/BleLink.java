package com.oficina.patinetetool;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.os.*;
import java.util.*;

@SuppressLint("MissingPermission")
final class BleLink {
    interface Listener {
        void state(String s); void log(String s); void devices(List<Device> d); void services(List<Characteristic> c);
        void data(byte[] bytes, boolean protocol); void identityRead(String service,String characteristic,byte[] value); void passiveCharacteristic(String service,String characteristic,byte[] value); void lost(); void ready(boolean ready);
    }
    static final class Device {
        final BluetoothDevice device;
        final String name,address,adv,advertised,source;
        final int rssi,type,tuyaBits,fd50Security;
        final TuyaLocalProtocol.Identity localIdentity; final long identitySeen;
        final boolean connectable,bleSeen,classicSeen,bonded;
        final boolean actualAdvertisement;
        String scanMeta="";
        Device(BluetoothDevice d,String label,int signal,String raw,String uuids,String src,boolean can,boolean le,boolean classic){
            device=d;address=d.getAddress();String cached=null;int t=BluetoothDevice.DEVICE_TYPE_UNKNOWN;boolean bond=false;
            try{cached=d.getName();t=d.getType();bond=d.getBondState()==BluetoothDevice.BOND_BONDED;}catch(RuntimeException ignored){}
            name=label!=null&&!label.trim().isEmpty()?label:cached!=null&&!cached.trim().isEmpty()?cached:"Sem nome";
            rssi=signal;adv=raw;advertised=uuids;source=src;type=t;actualAdvertisement=src.equals("BLE padrão")||src.equals("BLE estendido");connectable=can;bleSeen=le;classicSeen=classic;bonded=bond;tuyaBits=TuyaFingerprint.fromUuid(uuids)|TuyaFingerprint.fromAd(decodeAd(raw));
            fd50Security=TuyaFingerprint.fd50Security(decodeAd(raw));localIdentity=TuyaLocalProtocol.fromAd(decodeAd(raw));identitySeen=localIdentity==null?0:SystemClock.elapsedRealtime();
        }
        private static byte[] decodeAd(String raw){
            if(raw==null||raw.isEmpty())return new byte[0];
            String h=raw.replace(" ","");if(h.length()>4096||h.length()%2!=0)return new byte[0];
            byte[] b=new byte[h.length()/2];try{for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(h.substring(2*i,2*i+2),16);return b;}catch(NumberFormatException e){return new byte[0];}
        }
        static Device fromScan(ScanResult r){
            ScanRecord record=r.getScanRecord();
            Device d=new Device(r.getDevice(),record==null?null:record.getDeviceName(),r.getRssi(),record==null||record.getBytes()==null?"":Protocols.hex(record.getBytes()),record==null?"":String.valueOf(record.getServiceUuids()),r.isLegacy()?"BLE padrão":"BLE estendido",r.isConnectable(),true,false);
            d.scanMeta="legacy="+r.isLegacy()+" primaryPhy="+r.getPrimaryPhy()+" secondaryPhy="+r.getSecondaryPhy()+" sid="+r.getAdvertisingSid()+" dataStatus="+r.getDataStatus()+" connectable="+r.isConnectable();
            if(record!=null){d.scanMeta+=" serviceData="+(record.getServiceData()==null?Collections.emptySet():record.getServiceData().keySet())+" manufacturerIds=";android.util.SparseArray<byte[]> m=record.getManufacturerSpecificData();
                if(m!=null)for(int k=0;k<m.size();k++)d.scanMeta+=String.format(Locale.ROOT,"%04X ",m.keyAt(k));}
            return d;
        }
        private Device(Device n,Device old){
            device=n.device;address=n.address;name=n.name.equals("Sem nome")?old.name:n.name;rssi=n.rssi==Integer.MIN_VALUE?old.rssi:n.rssi;
            adv=n.adv.isEmpty()?old.adv:n.adv;advertised=n.advertised.isEmpty()?old.advertised:n.advertised;
            source=old.source.contains(n.source)?old.source:old.source+" / "+n.source;type=n.type==BluetoothDevice.DEVICE_TYPE_UNKNOWN?old.type:n.type;
            bleSeen=n.bleSeen||old.bleSeen;actualAdvertisement=n.actualAdvertisement||old.actualAdvertisement;connectable=n.actualAdvertisement?n.connectable:old.actualAdvertisement?old.connectable:bleSeen?((n.bleSeen&&n.connectable)||(old.bleSeen&&old.connectable)):n.connectable;
            classicSeen=n.classicSeen||old.classicSeen;bonded=n.bonded||old.bonded;tuyaBits=n.tuyaBits|old.tuyaBits;
            scanMeta=n.scanMeta.isEmpty()?old.scanMeta:n.scanMeta;
            fd50Security=n.fd50Security>=0?n.fd50Security:old.fd50Security;
            localIdentity=n.localIdentity!=null?n.localIdentity:old.localIdentity;identitySeen=n.localIdentity!=null?n.identitySeen:old.identitySeen;
        }
        Device merge(Device old){return old==null?this:new Device(this,old);}
        boolean canBle(){return (!bleSeen||connectable)&&(bleSeen||type!=BluetoothDevice.DEVICE_TYPE_CLASSIC);}
        boolean canClassic(){return classicSeen||type==BluetoothDevice.DEVICE_TYPE_CLASSIC||type==BluetoothDevice.DEVICE_TYPE_DUAL;}
        String hint(){if(localIdentity!=null&&localIdentity.version==3)return "BLE local v3 • "+(localIdentity.bound?"vinculado":"sem vínculo")+" • "+localIdentity.product;String t=TuyaFingerprint.label(tuyaBits);return t.isEmpty()?DiscoveryPolicy.family(advertised,name):t+((tuyaBits&TuyaFingerprint.FD50_SEEN)!=0?" • "+TuyaFingerprint.fd50SecurityLabel(fd50Security):"");}
        public String toString(){
            return name+(rssi==Integer.MIN_VALUE?"":" • "+rssi+" dBm")+"\n"+address+" • "+source+(bonded?" • pareado":"")+(bleSeen&&!connectable?" • anúncio não conectável":"")+(hint().isEmpty()?"":"\n"+hint());
        }
    }
    static final class Characteristic {
        final BluetoothGattCharacteristic c;
        Characteristic(BluetoothGattCharacteristic ch){c=ch;}
        boolean read(){return (c.getProperties()&2)!=0;}
        boolean notifyCap(){return (c.getProperties()&(16|32))!=0;}
        boolean writeCap(){return (c.getProperties()&(4|8))!=0;}
        public String toString(){return c.getService().getUuid()+"\n"+c.getUuid()+"  "+(read()?"R ":"")+(notifyCap()?"N/I ":"")+(writeCap()?"W":"");}
    }
    private final Context context;
    final Handler handler=new Handler(Looper.getMainLooper());
    private final Listener l;
    private final BluetoothAdapter adapter;
    private BluetoothGatt gatt;
    private Device connectTarget;
    private long connectionEpoch;
    private boolean attemptedRetry,linkReached;
    private int sessionTuyaBits, lastGattStatus=-999;
    private String connectionStage="Nenhuma tentativa", connectionDetail="", lastAddress="";
    private String lastInventory="",lastFamily="";
    private Device lastTarget;
    private final ArrayDeque<String> connectionTrace=new ArrayDeque<>();
    private boolean observedLink,observedServices;
    private String fd50Probe="Não realizada";
    String fd50Probe(){return fd50Probe;}
    String bondState(){try{if(lastTarget==null)return "—";int b=lastTarget.device.getBondState();return b==BluetoothDevice.BOND_BONDED?"pareado no Android":b==BluetoothDevice.BOND_BONDING?"pareamento em curso":"não pareado no Android";}catch(Exception e){return "indisponível";}}
    private void trace(String event){if(connectionTrace.size()>=64)connectionTrace.removeFirst();connectionTrace.addLast(new java.text.SimpleDateFormat("HH:mm:ss.SSS",Locale.ROOT).format(new Date())+" "+event);}
    String targetEvidence(){Device d=lastTarget;if(d==null)return "Nenhum alvo selecionado.";return d.name+" • "+d.address+"\nSinal na seleção: "+(d.rssi==Integer.MIN_VALUE?"não medido":d.rssi+" dBm")+"\nOrigem: "+d.source+"\nUUIDs anunciados: "+d.advertised+"\n"+d.hint()+"\nAnúncio bruto: "+d.adv+"\nMetadados: "+d.scanMeta;}
    String connectionEvidence(){return "Link observado nesta tentativa: "+(observedLink?"sim":"não")+"\nServiços descobertos nesta tentativa: "+(observedServices?"sim":"não")+"\n"+(lastFamily.isEmpty()?"Família GATT ainda desconhecida":lastFamily)+"\n\nÚltimo inventário GATT observado:\n"+(lastInventory.isEmpty()?"Nenhum":lastInventory)+"\n\nHistórico da tentativa:\n"+(connectionTrace.isEmpty()?"Nenhuma tentativa":String.join("\n",connectionTrace));}
    String familyEvidence(){return lastFamily;}
    boolean observedLink(){return observedLink;}
    boolean observedServices(){return observedServices;}
    String lastTargetName(){return lastTarget==null?"Equipamento":lastTarget.name;}
    Device diagnosticTarget(String address){
        // Preserve the actual scan evidence when the auth dialog passes only a MAC.
        Device current=devices.get(address);
        if(current!=null&&current.canBle())return current;
        if(lastTarget!=null&&lastTarget.address.equalsIgnoreCase(address)&&lastTarget.canBle())return lastTarget;
        return direct(address,false);
    }
    boolean sameActiveTarget(String address){return connectTarget!=null&&connectTarget.address.equalsIgnoreCase(address)&&(connecting()||hasConnection());}

    String connectionStage(){return connectionStage;}
    String connectionDetail(){return connectionDetail;}
    String lastAddress(){return lastAddress;}
    int lastGattStatus(){return lastGattStatus;}
    int sessionTuyaBits(){return sessionTuyaBits;}
    boolean tuyaSession(){return TuyaFingerprint.strong(sessionTuyaBits);}
    boolean connecting(){return discovering;}
    private BluetoothLeScanner scanner;
    private ScanCallback scan;
    private PendingIntent pendingScan,pendingCleanup;private String pendingToken="";
    private String scanMode="";
    private boolean scanReportPending,classicScanning,classicReceiverRegistered;
    private int scanEvents, stageEvents;
    private java.util.function.Consumer<String> done; private long scanGeneration=0; private boolean extendedScan;
    private final DiscoveryPolicy discoveryPolicy=new DiscoveryPolicy();
    private String scanDetail="Busca ainda não realizada";
    String scanDetail(){return scanDetail;}
    int scanEvents(){return scanEvents;}
    long nextScanWaitMs(){return discoveryPolicy.waitMs(SystemClock.elapsedRealtime());}
    boolean bluetoothAvailable(){return adapter!=null;}
    boolean bluetoothOn(){try{return adapter!=null&&adapter.isEnabled();}catch(RuntimeException e){return false;}}
    boolean supportsExtended(){try{return adapter!=null&&adapter.isLeExtendedAdvertisingSupported();}catch(RuntimeException e){return false;}}

    private final LinkedHashMap<String,Device> devices=new LinkedHashMap<>();
    private final ArrayList<Characteristic> chars=new ArrayList<>();
    private BluetoothGattCharacteristic tx, rx;
    private boolean ready=false, discovering=false, localChannel=false; private int batteryChannel=0;
    private Runnable deadline,pace;
    private final ArrayDeque<Op> queue=new ArrayDeque<>();
    private Op active;
    private static final UUID CCCD=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final HashSet<BluetoothGattCharacteristic> subscribed=new HashSet<>();
    private static final class Op {
        final int kind; final BluetoothGattCharacteristic c; final byte[] bytes; final boolean protocol;
        Op(int k,BluetoothGattCharacteristic c,byte[] b,boolean p){kind=k;this.c=c;bytes=b;protocol=p;}
    }
    BleLink(Context c,Listener l){context=c;this.l=l;BluetoothManager b=(BluetoothManager)c.getSystemService(Context.BLUETOOTH_SERVICE);adapter=b==null?null:b.getAdapter();}
    boolean isScanning(){return scan!=null||pendingScan!=null||classicScanning;}
    boolean hasConnection(){return gatt!=null&&!discovering;}
    boolean protocolReady(){return ready&&hasConnection();}
    List<Characteristic> characteristics(){return new ArrayList<>(chars);}
    // Each scan has a unique generation; no automatic rapid re-start or filtering by name/UUID.
    void clearInventory(){
        devices.clear();scanEvents=0;stageEvents=0;l.devices(new ArrayList<>());
    }
    private void endStage(String detail){
        java.util.function.Consumer<String> cb=done;done=null;
        stopScan();scanDetail=detail;l.state(detail);l.log(detail);
        if(cb!=null)cb.accept(detail);
    }
    void startScan(boolean extended, boolean preserve,long duration,java.util.function.Consumer<String> completion){
        startScan(extended,preserve,duration,Collections.emptyList(),false,"sem filtro",completion);
    }
    void startFocusedScan(boolean extended,boolean intent,String address,long duration,java.util.function.Consumer<String> completion){
        List<TargetScanPlan.Entry> plan=address==null||address.isEmpty()?TargetScanPlan.tuya():TargetScanPlan.address(address);
        startPlannedScan(plan,extended,intent,address==null||address.isEmpty()?"Tuya: 07D0 / FD50 / A201 / 1910":"endereço selecionado "+address,duration,completion);
    }
    void startControllerScan(long duration,java.util.function.Consumer<String> completion){
        startPlannedScan(TargetScanPlan.controllers(),false,false,"perfis publicados • filtros OR",duration,completion);
    }
    private void startPlannedScan(List<TargetScanPlan.Entry> plan,boolean extended,boolean intent,String label,long duration,java.util.function.Consumer<String> completion){
        ArrayList<ScanFilter> filters=new ArrayList<>();
        for(TargetScanPlan.Entry e:plan){
            ScanFilter.Builder b=new ScanFilter.Builder();
            switch(e.kind){
                case MANUFACTURER:b.setManufacturerData(Integer.parseInt(e.value),new byte[0]);break;
                case SERVICE:b.setServiceUuid(ParcelUuid.fromString(e.value));break;
                case SERVICE_DATA:b.setServiceData(ParcelUuid.fromString(e.value),new byte[0]);break;
                case ADDRESS:b.setDeviceAddress(e.value);break;
            }
            filters.add(b.build());
        }
        startScan(extended,true,duration,filters,intent,label,completion);
    }
    private void startScan(boolean extended, boolean preserve,long duration,List<ScanFilter> filters,boolean useIntent,String label,java.util.function.Consumer<String> completion){
        done=completion;stageEvents=0;
        if(isScanning()){endStage("Busca já em andamento");return;}
        if(!bluetoothOn()){endStage("Bluetooth desligado ou indisponível");return;}
        if(extended&&!supportsExtended()){endStage("Busca estendida não suportada");return;}
        long now=SystemClock.elapsedRealtime(),wait=discoveryPolicy.waitMs(now);
        if(wait>0){endStage("Limite do Android; aguarde "+((wait+999)/1000)+" s");return;}
        if(!preserve)clearInventory();extendedScan=extended;
        final long generation=++scanGeneration;
        try {
            scanner=adapter.getBluetoothLeScanner();if(scanner==null){endStage("Scanner BLE indisponível");return;}
            if(!discoveryPolicy.begin(now)){endStage("Limite de reinícios do scanner");return;}
            ScanCallback cb=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult r){handler.post(()->{if(scan==this&&generation==scanGeneration)processResult(r,generation);});}
                @Override public void onBatchScanResults(List<ScanResult> results){handler.post(()->{if(scan==this&&generation==scanGeneration)for(ScanResult r:results)processResult(r,generation);});}
                @Override public void onScanFailed(int code){handler.post(()->{if(scan!=this||generation!=scanGeneration)return;discoveryPolicy.failed(code,SystemClock.elapsedRealtime());endStage("Falha BLE "+code+" — "+DiscoveryPolicy.failure(code));});}
            };
            ScanSettings.Builder settings=new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES).setReportDelay(0).setLegacy(!extended);
            if(extended)settings.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED);
            scanMode=(useIntent?"entrega Android / PendingIntent":"callback")+" • "+label;
            if(useIntent){
                // The Activity always stops the scan upon leaving; a cleanup alarm is a backup
                // for abrupt process termination. PendingIntent is explicit and mutable only for scan extras.
                pendingToken=UUID.randomUUID().toString();
                pendingScan=BleScanReceiver.scanIntent(context,pendingToken,PendingIntent.FLAG_UPDATE_CURRENT);
                BleScanReceiver.attach(this,pendingToken);
                int rc=scanner.startScan(filters,settings.build(),pendingScan);
                if(rc!=0){discoveryPolicy.failed(rc,SystemClock.elapsedRealtime());endStage("Falha BLE via Android "+rc+" — "+DiscoveryPolicy.failure(rc));return;}
                try{
                    AlarmManager a=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
                    if(a!=null){pendingCleanup=PendingIntent.getBroadcast(context,0,BleScanReceiver.intent(context,BleScanReceiver.CLEANUP,pendingToken),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                        a.set(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+duration+5000,pendingCleanup);}
                }catch(RuntimeException ignored){l.log("Limpeza de contingência indisponível; busca encerrada pela tela ativa");}
            }else{scan=cb;scanner.startScan(filters,settings.build(),cb);}
            scanDetail="BLE "+(extended?"estendido":"padrão")+" • "+scanMode+" • "+(duration/1000)+" s";l.state(scanDetail);l.log(scanDetail);
            handler.postDelayed(()->{if(generation==scanGeneration&&(scan==cb||pendingScan!=null)){endStage(stageEvents+" anúncios recebidos • "+scanMode);}},duration);
        }catch(RuntimeException e){endStage("Falha de busca: "+e.getClass().getSimpleName()+" • "+e.getMessage());}
    }
    void pendingScanResult(String token,int error,List<ScanResult> results){
        if(pendingScan==null||!pendingToken.equals(token))return;
        if(error!=0){discoveryPolicy.failed(error,SystemClock.elapsedRealtime());endStage("Falha BLE via Android "+error+" — "+DiscoveryPolicy.failure(error));return;}
        if(results!=null)for(ScanResult r:results)processResult(r,scanGeneration);
    }
    void pendingScanExpired(String token){if(pendingScan!=null&&pendingToken.equals(token))endStage(stageEvents+" anúncios recebidos • prazo encerrado");}
    private void processResult(ScanResult r,long generation){
        if(r==null||generation!=scanGeneration)return;
        scanEvents++;stageEvents++;
        try{Device d=Device.fromScan(r);if(d.tuyaBits!=0&&devices.get(d.address)==null)l.log("Indício Tuya encontrado por "+scanMode+" • "+d.address);putDevice(d,generation);}catch(RuntimeException e){l.log("Anúncio BLE não processado: "+e);}
    }
    private void putDevice(Device d,long generation){
        Device old=devices.get(d.address);
        if(old==null&&devices.size()>=500){return;} // bounded raw inventory
        devices.put(d.address,d.merge(old));
        if(old==null)l.log("Descoberto "+d.name+" "+d.address+" "+d.source+" AD="+d.adv+" UUID="+d.advertised+" • "+d.scanMeta);
        if(!scanReportPending){scanReportPending=true;handler.postDelayed(()->{
            if(generation==scanGeneration){scanReportPending=false;l.devices(new ArrayList<>(devices.values()));}
        },600);}
    }
    void listPaired(){
        if(isScanning())stopScan();
        if(!bluetoothOn()){l.state("Bluetooth desligado");return;}
        try {
            long generation=++scanGeneration;devices.clear();scanEvents=0;l.devices(new ArrayList<>());
            for(BluetoothDevice d:adapter.getBondedDevices())putDevice(new Device(d,null,Integer.MIN_VALUE,"","","Pareado",true,false,false),generation);
            BluetoothManager manager=(BluetoothManager)context.getSystemService(Context.BLUETOOTH_SERVICE);
            if(manager!=null)try{for(BluetoothDevice d:manager.getConnectedDevices(BluetoothProfile.GATT))
                putDevice(new Device(d,null,Integer.MIN_VALUE,"","","GATT já conectado no Android",true,true,false),generation);
            }catch(RuntimeException e){l.log("Lista de GATT do Android indisponível: "+e.getMessage());}
            l.devices(new ArrayList<>(devices.values()));scanDetail=devices.size()+" dispositivos pareados ou com GATT ativo (pareamento não prova alcance)";l.state(scanDetail);l.log(scanDetail);
        }catch(RuntimeException e){l.state("Falha ao listar pareados: "+e.getMessage());}
    }
    Device companion(android.os.Parcelable p){
        try{
            if(p instanceof ScanResult)return Device.fromScan((ScanResult)p);
            if(p instanceof BluetoothDevice)return new Device((BluetoothDevice)p,null,Integer.MIN_VALUE,"","","Selecionado no Android",true,false,false);
        }catch(RuntimeException e){l.log("Dispositivo do Android: "+e);}
        return null;
    }
    Device rememberSelected(Device d){
        if(d==null)return null;
        Device merged=d.merge(devices.get(d.address));devices.put(d.address,merged);
        l.log("Seleção autorizada Android: "+merged.name+" "+merged.address+" • tipo="+merged.type+" • "+merged.source+" • sinal="+merged.rssi+" • AD="+merged.adv);
        l.devices(new ArrayList<>(devices.values()));return merged;
    }
    Device associated(String address,boolean classic){
        Device d=direct(address,classic);if(d==null)return null;
        return new Device(d.device,d.name,d.rssi,d.adv,d.advertised,"Associação autorizada Android",true,!classic,classic);
    }
    void cancelClassicDiscovery(){try{if(adapter!=null)adapter.cancelDiscovery();}catch(RuntimeException ignored){}}
    Device direct(String address,boolean classic){
        if(adapter==null||!BluetoothAdapter.checkBluetoothAddress(address))return null;
        try{return new Device(adapter.getRemoteDevice(address),null,Integer.MIN_VALUE,"","","Endereço informado",true,!classic,classic);}catch(RuntimeException e){l.log("Endereço: "+e.getMessage());return null;}
    }
    Device handoff(String address,String label){
        if(adapter==null||!BluetoothAdapter.checkBluetoothAddress(address))return null;
        try{return new Device(adapter.getRemoteDevice(address),label,Integer.MIN_VALUE,"","","Transição GATT observada",true,true,false);}
        catch(RuntimeException e){l.log("Endereço observado: "+e.getMessage());return null;}
    }
    void startClassicScan(boolean preserve,java.util.function.Consumer<String> completion){
        done=completion;stageEvents=0;
        if(isScanning()){endStage("Busca já em andamento");return;}
        if(!bluetoothOn()){endStage("Bluetooth desligado");return;}
        if(!preserve)clearInventory();
        long generation=++scanGeneration;
        try{
            IntentFilter f=new IntentFilter();f.addAction(BluetoothDevice.ACTION_FOUND);f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            if(Build.VERSION.SDK_INT>=33)context.registerReceiver(classicReceiver,f,Context.RECEIVER_EXPORTED);else context.registerReceiver(classicReceiver,f);
            classicReceiverRegistered=true;classicScanning=true;
            if(!adapter.startDiscovery()){endStage("O Android recusou a descoberta clássica");return;}
            scanDetail="Bluetooth clássico • buscando dispositivos descobríveis";l.state(scanDetail);l.log(scanDetail);
            handler.postDelayed(()->{if(classicScanning&&generation==scanGeneration)finishClassic();},25000);
        }catch(RuntimeException e){endStage("Falha na busca clássica: "+e.getMessage());}
    }
    private final BroadcastReceiver classicReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        if(!classicScanning)return;
        if(BluetoothDevice.ACTION_FOUND.equals(i.getAction())){
            BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d==null)return;scanEvents++;stageEvents++;
            try{putDevice(new Device(d,i.getStringExtra(BluetoothDevice.EXTRA_NAME),i.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE),"","","Bluetooth clássico",true,false,true),scanGeneration);}catch(RuntimeException e){l.log("Descoberta clássica: "+e);}
        }else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(i.getAction()))finishClassic();
    }};
    private void finishClassic(){endStage(stageEvents+" resultados clássicos recebidos");}
    void stopScan(){
        done=null;
        ScanCallback old=scan;boolean wasScanning=old!=null||pendingScan!=null||classicScanning;scan=null;scanGeneration++;scanReportPending=false;
        if(old!=null&&scanner!=null){try{scanner.stopScan(old);}catch(RuntimeException ignored){}}
        if(pendingScan!=null){
            try{if(scanner!=null)scanner.stopScan(pendingScan);}catch(RuntimeException ignored){}
            try{pendingScan.cancel();}catch(RuntimeException ignored){}
            BleScanReceiver.detach(this,pendingToken);pendingScan=null;pendingToken="";
        }
        if(pendingCleanup!=null){try{AlarmManager a=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);if(a!=null)a.cancel(pendingCleanup);pendingCleanup.cancel();}catch(RuntimeException ignored){}pendingCleanup=null;}
        scanner=null;
        if(classicScanning){classicScanning=false;try{if(adapter!=null)adapter.cancelDiscovery();}catch(RuntimeException ignored){}}
        if(classicReceiverRegistered){classicReceiverRegistered=false;try{context.unregisterReceiver(classicReceiver);}catch(RuntimeException ignored){}}
        if(wasScanning)scanDetail="Busca finalizada • "+devices.size()+" registros • "+scanEvents+" eventos";
        l.devices(new ArrayList<>(devices.values()));
    }
    void connect(Device d){connect(d,false);}
    void connect(Device d,boolean waitForDevice){
        if(!d.canBle()){lastAddress=d.address;lastGattStatus=-999;connectionStage="Link não solicitado";connectionDetail="Dispositivo clássico ou anúncio não conectável; selecione outro transporte.";l.log(connectionDetail);l.state(connectionDetail);return;}
        stopScan();disconnect();connectTarget=d;lastTarget=d;lastInventory="";lastFamily="";connectionTrace.clear();fd50Probe="Não realizada";observedLink=observedServices=false;trace("Alvo selecionado: "+d.address);attemptedRetry=waitForDevice;linkReached=false;sessionTuyaBits=d.tuyaBits;lastGattStatus=-999;
        lastAddress=d.address;long epoch=++connectionEpoch;
        l.log("Selecionado: "+d.address+" RSSI="+d.rssi+" AD="+d.adv+" • "+d.hint());
        // Release the discovery/controller before starting the selected GATT link.
        discovering=true;connectionStage="Preparando conexão";connectionDetail="Aguardando liberação do scanner";l.state(connectionStage);
        handler.postDelayed(()->{if(epoch==connectionEpoch&&connectTarget==d)startConnectionAttempt(waitForDevice);},600);
    }
    private void startConnectionAttempt(boolean waitForDevice){
        if(connectTarget==null)return;
        linkReached=false;discovering=true;

        connectionStage=waitForDevice?"Reconexão BLE em espera":"Solicitando link BLE";
        connectionDetail=waitForDevice?"Aguardando o mesmo endereço por até 120 s (autoConnect)":"Conexão direta; prazo de 30 s";
        trace(connectionStage+" • "+connectionDetail);l.state(connectionStage+" • "+connectionDetail);l.log(connectionStage+" "+lastAddress);
        try{
            gatt=connectTarget.device.connectGatt(context,waitForDevice,callback,BluetoothDevice.TRANSPORT_LE);
            if(gatt==null){connectFailed(-1,"connectGatt não retornou conexão");return;}
            cancelDeadline();final long epoch=connectionEpoch;
            deadline=()->{if(epoch==connectionEpoch&&discovering)connectFailed(-1,"Tempo esgotado na conexão BLE");};
            handler.postDelayed(deadline,waitForDevice?ConnectionPolicy.WAIT_MS:ConnectionPolicy.FIRST_MS);
        }catch(Exception e){finishConnectionFailure("Falha de conexão: "+e.getClass().getSimpleName()+" • "+e.getMessage());}
    }
    private void connectFailed(int status,String prefix){
        lastGattStatus=status;connectionDetail=prefix+" • "+ConnectionPolicy.issue(status,linkReached);
        trace("Falha/encerramento GATT: "+status+" • "+connectionDetail);
        l.log(connectionDetail+" • link anterior="+linkReached+" • GATT="+status);
        if(connectTarget!=null&&ConnectionPolicy.retry(status,linkReached,attemptedRetry)){
            attemptedRetry=true;cancelDeadline();BluetoothGatt old=gatt;gatt=null;
            if(old!=null){try{old.disconnect();}catch(Exception ignored){}try{old.close();}catch(Exception ignored){}}
            connectionStage="Aguardando reconexão única";discovering=true;l.state(connectionStage+" (2 min)");
            final long epoch=connectionEpoch;
            handler.postDelayed(()->{if(epoch==connectionEpoch&&connectTarget!=null)startConnectionAttempt(true);},ConnectionPolicy.RETRY_DELAY_MS);
        }else finishConnectionFailure(connectionDetail);
    }
    private void finishConnectionFailure(String detail){
        connectionStage=linkReached?"Falha após link BLE":"Falha antes do link BLE";connectionDetail=detail;trace(connectionStage+" • "+detail);
        fail("Falha BLE • "+detail);
    }
    private final BluetoothGattCallback callback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){handler.post(()->{
            if(g!=gatt)return;
            lastGattStatus=status;trace("Callback GATT: status="+status+" estado="+state);l.log("GATT callback: status="+status+" estado="+state);
            if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED){connectFailed(status,"BLE desconectado");return;}
            if(state==BluetoothProfile.STATE_CONNECTED&&!linkReached){
                linkReached=true;observedLink=true;connectionStage="Link BLE estabelecido";trace("Link BLE estabelecido; iniciando descoberta");connectionDetail="Descobrindo serviços GATT";l.state(connectionStage+" • "+connectionDetail);
                cancelDeadline();final long epoch=connectionEpoch;deadline=()->{if(epoch==connectionEpoch&&discovering)finishConnectionFailure("Tempo esgotado na descoberta GATT");};handler.postDelayed(deadline,20000);
                try{if(!g.discoverServices())finishConnectionFailure("Descoberta GATT recusada");}catch(Exception e){finishConnectionFailure(e.toString());}
            }
        });}
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){handler.post(()->{
            if(g!=gatt||!discovering||!linkReached)return;cancelDeadline();lastGattStatus=status;
            if(status!=BluetoothGatt.GATT_SUCCESS){finishConnectionFailure("Falha na descoberta GATT: "+status);return;}
            discovering=false;chars.clear();
            LinkedHashSet<String> serviceIds=new LinkedHashSet<>();ArrayList<GattEvidence.Attribute> attributes=new ArrayList<>();
            try{for(BluetoothGattService svc:g.getServices()){
                String serviceId=svc.getUuid().toString();serviceIds.add(serviceId);
                sessionTuyaBits|=TuyaFingerprint.fromUuid(svc.getUuid().toString());
                for(BluetoothGattCharacteristic c:svc.getCharacteristics()){
                    chars.add(new Characteristic(c));attributes.add(new GattEvidence.Attribute(serviceId,c.getUuid().toString(),c.getProperties()));sessionTuyaBits|=TuyaFingerprint.fromUuid(c.getUuid().toString());
                }
            }
            }catch(RuntimeException e){finishConnectionFailure("Não foi possível enumerar serviços: "+e.getMessage());return;}
            lastInventory=GattEvidence.inventory(serviceIds,attributes);lastFamily=GattEvidence.family(serviceIds,attributes);
            if(chars.isEmpty()){finishConnectionFailure("Nenhuma característica GATT descoberta; reconecte.");return;}
            observedServices=true;trace("Descoberta GATT concluída: status 0; "+serviceIds.size()+" serviços, "+chars.size()+" características.");
            connectionStage="Serviços GATT descobertos";connectionDetail=tuyaSession()?"Tuya identificado como candidato; sessão autenticada NÃO realizada":chars.size()+" características; protocolo não confirmado";
            l.services(characteristics());l.state("BLE conectado • "+connectionDetail);l.log(connectionStage+" • "+connectionDetail+" • "+chars.size()+" características; nenhum comando de aplicação enviado.");
        });}
        @Override public void onServiceChanged(BluetoothGatt g){handler.post(()->{if(g==gatt)finishConnectionFailure("Serviços GATT alterados pelo equipamento; reconecte para descobrir novamente. Nenhuma escrita será repetida.");});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){byte[] b=value.clone();handler.post(()->receive(g,c,b));}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){if(Build.VERSION.SDK_INT<33){byte[] b=c.getValue()==null?new byte[0]:c.getValue().clone();handler.post(()->receive(g,c,b));}}
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value,int status){byte[] b=value.clone();handler.post(()->onRead(g,c,b,status));}
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){if(Build.VERSION.SDK_INT<33){byte[] b=c.getValue()==null?new byte[0]:c.getValue().clone();handler.post(()->onRead(g,c,b,status));}}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){handler.post(()->finish(g,2,c,status));}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){handler.post(()->{if(!CCCD.equals(d.getUuid()))return;finish(g,3,d.getCharacteristic(),status);});}
    };
    private static boolean sameAttribute(BluetoothGattCharacteristic a,BluetoothGattCharacteristic b){
        return a!=null&&b!=null&&a.getUuid().equals(b.getUuid())&&a.getInstanceId()==b.getInstanceId()&&a.getService()!=null&&b.getService()!=null&&a.getService().getUuid().equals(b.getService().getUuid())&&a.getService().getInstanceId()==b.getService().getInstanceId();
    }
    private void receive(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] b){if(g!=gatt)return;if(localChannel){if(ready&&sameAttribute(c,rx))l.data(b,true);return;}l.log("RX "+c.getUuid()+" "+Protocols.hex(b));l.passiveCharacteristic(c.getService().getUuid().toString(),c.getUuid().toString(),b);l.data(b,ready&&c==rx);}
    private void onRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] b,int status){if(g!=gatt)return;
        if(c.getService()!=null&&c.getService().getUuid().toString().equals(TuyaFingerprint.FD50)&&c.getUuid().toString().equals(TuyaFingerprint.READ)){
            fd50Probe="Leitura 00000003: status "+status+(status==0?", "+b.length+" bytes (conteúdo não registrado)":" • "+ConnectionPolicy.issue(status,true));
            trace(fd50Probe);l.log(fd50Probe);finish(g,1,c,status);l.state(fd50Probe);return;
        }if(status==0){l.log("READ "+c.getUuid()+" "+Protocols.hex(b));l.identityRead(c.getService().getUuid().toString(),c.getUuid().toString(),b);l.data(b,false);}finish(g,1,c,status);}
    private void armDeadline(String desc,long ms){cancelDeadline();deadline=()->fail("Tempo esgotado: "+desc+" • reconecte");handler.postDelayed(deadline,ms);}
    private void cancelDeadline(){if(deadline!=null)handler.removeCallbacks(deadline);deadline=null;}
    private void fail(String s){trace(s);disconnect();l.state(s);l.log(s);}
    void disconnect(){
        if(connectTarget!=null)trace("Limpeza de recursos GATT pelo WS; inventário preservado.");
        connectionEpoch++;connectTarget=null;linkReached=false;attemptedRetry=false;sessionTuyaBits=0;
        cancelDeadline();if(pace!=null){handler.removeCallbacks(pace);pace=null;}BluetoothGatt old=gatt;gatt=null;discovering=false;ready=false;localChannel=false;batteryChannel=0;active=null;queue.clear();chars.clear();subscribed.clear();tx=null;rx=null;
        if(old!=null){try{old.disconnect();}catch(Exception ignored){}try{old.close();}catch(Exception ignored){}}
        l.ready(false);l.services(characteristics());l.lost();l.state("Desconectado");
    }
    private BluetoothGattCharacteristic lookup(String s,String c){
        if(gatt==null)return null;BluetoothGattService svc=gatt.getService(UUID.fromString(s));return svc==null?null:svc.getCharacteristic(UUID.fromString(c));
    }
    // No fallback to the first writable characteristic, no implicit protocol detection.
    void bind(String s,String t,String r){
        if(tuyaSession()){l.log("Tuya detectado; canal genérico não autorizado para comandos.");return;}
        if(!hasConnection()||active!=null||!queue.isEmpty()){l.log("Aguarde descoberta/operação anterior.");return;}
        batteryChannel=0;ready=false;l.ready(false);tx=lookup(s,t);rx=lookup(s,r);
        if(tx==null||rx==null||!new Characteristic(tx).writeCap()||!new Characteristic(rx).notifyCap()){tx=null;rx=null;l.log("Par de UUIDs/propriedades do perfil não encontrado.");return;}
        if(subscribed.contains(rx)){ready=true;l.ready(true);return;}
        subscribe(new Characteristic(rx),true);
    }
    // Only the documented legacy A201 pair. No fallback to arbitrary writable attributes.
    boolean bindLocalTuya(){
        if(!hasConnection()||active!=null||!queue.isEmpty())return false;
        BluetoothGattCharacteristic t=lookup(TuyaLocalProtocol.SERVICE,TuyaLocalProtocol.TX),r=lookup(TuyaLocalProtocol.SERVICE,TuyaLocalProtocol.RX);
        if(t==null||r==null||(t.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)==0||!new Characteristic(r).notifyCap()||r.getDescriptor(CCCD)==null)return false;
        tx=t;rx=r;localChannel=true;batteryChannel=0;ready=false;
        if(subscribed.contains(rx)){ready=true;l.ready(true);}else subscribe(new Characteristic(rx),true);
        return true;
    }
    boolean probeFd50(){
        if(!hasConnection()||localChannel||active!=null||!queue.isEmpty())return false;
        BluetoothGattCharacteristic c=lookup(TuyaFingerprint.FD50,TuyaFingerprint.READ);
        if(c==null||!new Characteristic(c).read())return false;
        fd50Probe="Leitura 00000003 solicitada (sem escrita)";trace(fd50Probe);
        enqueue(new Op(1,c,null,false));return true;
    }
    boolean bindLocalTuyaV4(){
        if(!hasConnection()||active!=null||!queue.isEmpty())return false;
        BluetoothGattCharacteristic t=lookup(TuyaV4Protocol.SERVICE,TuyaV4Protocol.TX),r=lookup(TuyaV4Protocol.SERVICE,TuyaV4Protocol.RX);
        if(t==null||r==null||!new Characteristic(t).writeCap()||!new Characteristic(r).notifyCap()||r.getDescriptor(CCCD)==null){trace("FD50: Write/Notify/CCCD exatos indisponíveis");return false;}
        trace("FD50: canal Write/Notify encontrado; recurso Read 00000003 "+(lookup(TuyaFingerprint.FD50,TuyaFingerprint.READ)!=null?"presente":"ausente")+"; vínculo Android "+bondState());
        tx=t;rx=r;localChannel=true;batteryChannel=0;ready=false;
        if(subscribed.contains(rx)){ready=true;l.ready(true);}else subscribe(new Characteristic(rx),true);
        return true;
    }
    boolean localSend(List<byte[]> packets){
        if(!localChannel||!protocolReady()||packets.isEmpty()||packets.size()+queue.size()>20)return false;
        for(byte[] b:packets)if(b.length==0||b.length>20)return false;
        for(byte[] b:packets)queue.add(new Op(2,tx,b.clone(),true));next();return true;
    }
    // Exact Hiboy characteristic, no invented notification or authentication.
    void bindWriteOnly(String s,String t){
        if(tuyaSession()){l.log("Tuya detectado; canal genérico não autorizado para comandos.");return;}
        if(!hasConnection()||active!=null||!queue.isEmpty())return;
        batteryChannel=0;ready=false;l.ready(false);tx=lookup(s,t);rx=null;
        if(tx==null||(tx.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)==0){tx=null;l.log("Característica Write Command não encontrada");return;}
        ready=true;l.ready(true);
    }
    void read(Characteristic c){if(!localChannel&&hasConnection()&&chars.contains(c)&&c.read())enqueue(new Op(1,c.c,null,false));}
    void subscribe(Characteristic c,boolean protocol){
        if(!hasConnection()||!c.notifyCap()||(localChannel&&!protocol))return;
        boolean current=false;for(Characteristic ch:chars)if(ch.c==c.c){current=true;break;}if(!current)return;
        if(subscribed.contains(c.c)){if(protocol){ready=true;l.ready(true);}return;}
        if(c.c.getDescriptor(CCCD)==null){l.log("CCCD ausente: "+c.c.getUuid());return;}
        enqueue(new Op(3,c.c,null,protocol));
    }
    void bindBattery(int which){
        if(tuyaSession()||!hasConnection()||active!=null||!queue.isEmpty())return;
        boolean j=which==BatteryProtocols.JBD;
        if(!j&&which!=BatteryProtocols.DALY)return;
        bind(j?BatteryProtocols.JBD_S:BatteryProtocols.DALY_S,j?BatteryProtocols.JBD_TX:BatteryProtocols.DALY_TX,j?BatteryProtocols.JBD_RX:BatteryProtocols.DALY_RX);
        if(tx!=null&&rx!=null)batteryChannel=which;
    }
    boolean sendBattery(int which, int reg){
        if(which!=batteryChannel||localChannel||!protocolReady()||active!=null||!queue.isEmpty())return false;
        byte[] b=which==BatteryProtocols.JBD?BatteryProtocols.jbdRead(reg):BatteryProtocols.dalyRead(reg);
        enqueue(new Op(2,tx,b,true));return true;
    }
    boolean send(byte[] b){if(batteryChannel!=0||localChannel||!protocolReady()||active!=null||!queue.isEmpty()||b.length==0||b.length>20)return false;enqueue(new Op(2,tx,b.clone(),true));return true;}
    private void enqueue(Op o){if(queue.size()>=20){l.log("Fila cheia");return;}queue.add(o);next();}
    private void next(){
        if(gatt==null||active!=null||pace!=null||queue.isEmpty())return;Op o=queue.remove();active=o;boolean accepted=false;int apiResult=-999;
        try{
            if(o.kind==1)accepted=gatt.readCharacteristic(o.c);
            else if(o.kind==2){
                int type=rx!=null&&(o.c.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0&&(!localChannel||(o.c.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)==0)?BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT:BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
                if(Build.VERSION.SDK_INT>=33){apiResult=gatt.writeCharacteristic(o.c,o.bytes,type);accepted=apiResult==BluetoothStatusCodes.SUCCESS;}
                else{o.c.setWriteType(type);o.c.setValue(o.bytes);accepted=gatt.writeCharacteristic(o.c);}
                if(localChannel)trace("TX local "+o.bytes.length+" bytes • tipo="+type+" • aceito="+accepted+(apiResult==-999?"":" • API="+apiResult));
                if(accepted)l.log(localChannel?"TX protocolo local (conteúdo protegido do log)":"TX "+Protocols.hex(o.bytes)+" (transporte, não confirmação)");
            }else{
                BluetoothGattDescriptor d=o.c.getDescriptor(CCCD);
                byte[] v=(o.c.getProperties()&16)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
                if(gatt.setCharacteristicNotification(o.c,true)){
                    if(Build.VERSION.SDK_INT>=33){apiResult=gatt.writeDescriptor(d,v);accepted=apiResult==BluetoothStatusCodes.SUCCESS;}
                    else{d.setValue(v);accepted=gatt.writeDescriptor(d);}
                }
            }
        }catch(Exception e){l.log("GATT: "+e.getMessage());}
        if(o.kind==3)trace("CCCD solicitado • aceito="+accepted+(apiResult==-999?"":" • API="+apiResult));
        if(!accepted){
            if(o.kind==1&&o.c.getUuid().toString().equals(TuyaFingerprint.READ)){fd50Probe="Leitura FD50 recusada localmente";trace(fd50Probe);active=null;l.state(fd50Probe);next();return;}
            fail("Operação GATT "+o.kind+" recusada"+(apiResult==-999?"":" (API "+apiResult+")")+" • reconecte");return;
        }
        armDeadline("GATT "+o.kind+" "+o.c.getUuid(),8000);
    }
    private void finish(BluetoothGatt g,int kind,BluetoothGattCharacteristic c,int status){
        if(g!=gatt||active==null||active.kind!=kind||!sameAttribute(active.c,c))return;
        Op o=active;active=null;cancelDeadline();
        trace("Operação GATT "+kind+" • status "+status);l.log("GATT "+kind+" status "+status);
        if(kind==3&&status==0){subscribed.add(c);if(o.protocol&&sameAttribute(c,rx)){ready=true;l.ready(true);}}
        if(status!=0&&(localChannel||o.protocol)){finishConnectionFailure("Operação de protocolo rejeitada pelo GATT: "+status+"; resultado não confirmado.");return;}
        if(status!=0){l.log("Operação rejeitada pelo dispositivo; nenhum ajuste confirmado.");if(kind==3&&o.protocol){ready=false;l.ready(false);}}
        if(localChannel&&kind==2){long epoch=connectionEpoch;pace=()->{pace=null;if(epoch==connectionEpoch)next();};handler.postDelayed(pace,55);}else next();
    }
}
