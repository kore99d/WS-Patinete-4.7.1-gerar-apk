package com.oficina.patinetetool;

import android.Manifest;
import android.app.*;
import android.bluetooth.BluetoothAdapter;
import android.companion.*;
import android.location.LocationManager;
import android.provider.Settings;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity implements BleLink.Listener {
    static final int BG=0xff0b1522,PANEL=0xff172638,WHITE=0xfff1f6fb,MUTED=0xffa1b4c7,TEAL=0xff51e0c4,RED=0xffff777b,AMBER=0xffffc66d,LINE=0xff294057,INK=0xff08231e;
    static final String[] MODES={"Explorador passivo","Xiaomi M365 legado 1.3.4","VESC — leitura e limites","VoltBench ESP32 — emulador","Hiboy S2 Pro — ajuste experimental","JBD / Xiaoxiang BMS — leitura","Daly BMS A5 — leitura","Bafang BBS UART — configuração lida","Kunteng KT — escuta UART","JN / S866 UART 2 — escuta","Cycle Analyst 3.1 — km/h","Cycle Analyst 3.1 — mph","CAN SLCAN — escuta de adaptador","FarDriver — escuta binária","Modbus RTU — escuta (Sabvoton/ASI candidato)"};
    static final String[] SERVICES={"Nordic UART (NUS)","FFE0 / FFE1 (HM-10 e similares)","FFF0 / FFF1 (variante)","F1F0 / F1F1 (Hiboy — captura)"};
    static final String USB_PERMISSION="com.ws.eletronica.voltbench.USB_PERMISSION";
    final Handler h=new Handler(Looper.getMainLooper());
    BleLink ble; ClassicLink classic; UsbSerialLink usb; UsbManager usbManager; UsbDevice selectedUsb; int baud=115200;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final ExecutorService fileWorker=Executors.newSingleThreadExecutor();
    boolean profileImporting=false;
    final ArrayList<BleLink.Device> found=new ArrayList<>();
    final ArrayList<BleLink.Characteristic> chars=new ArrayList<>();
    final ArrayDeque<String> logs=new ArrayDeque<>();
    final ArrayList<Protocols.Sample> samples=new ArrayList<>();
    final BenchSim sim=new BenchSim();
    final ArrayList<String> profiles=new ArrayList<>();
    final ParameterDraft drafts=new ParameterDraft();
    final Runnable saveDraftTask=()->saveDraft();
    final ArrayList<JSONObject> parameterProfiles=new ArrayList<>();
    String loadedProfileId="";
    boolean longBleSearch=false;
    private String focusedAddress="";
    TextView handoffStatusView; Button handoffButton;
    boolean handoffAway=false,handoffStarting=false,handoffDialogOpen=false;
    long handoffReturnUntil=0; Runnable handoffResumeAction;
    String handoffSelectedAddress="",handoffSelectedName=""; boolean handoffAttempt=false;
    TuyaLocalVault localVault;
    TuyaV4Vault v4Vault;
    TuyaV4Session v4Session;
    TuyaV4Protocol.Credentials v4Credentials;
    boolean v4SecurityV2;
    String v4Status="Não tentada",v4Address="",importV4Address,v4Evidence="";
    long v4BackgroundToken=0;
    static final int REQ_IMPORT_V4=24;
    boolean hasLocalSession(){return localSession!=null||v4Session!=null||v4Credentials!=null;}

    TuyaLocalSession localSession;
    BleLink.Device localTarget;
    TuyaLocalProtocol.Credentials localCredentials;
    boolean localNewPair=false, localConnecting=false, foreground=false;
    long localEpoch=0;
    String localDeviceName="";
    JSONObject localDps=new JSONObject();
    final TuyaDpMonitor dpMonitor=new TuyaDpMonitor();
    TextView dpSummary,dpRows,dpAdjustState,dpChartLabel; Button dpAutoButton; TuyaChart dpChart; int dpChartId=-1;
    boolean dpAuto=false; long nextDpQuery=0,lastDpDisplay=0;
    String dpRenderCache="";
    TuyaDpMap dpMap,builtinMobility;
    TextView dpDashboard;
    final Map<Integer,TextView> dpAdjustValues=new HashMap<>();
    final Map<Integer,ArrayList<Button>> dpAdjustButtons=new HashMap<>();
    boolean builtInPrompted=false;
    void loadBuiltinMobility(){
        try(InputStream in=getAssets().open("tuya-smart-mobility-7k4r1iry.json")){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[4096];int n;
            while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
            builtinMobility=TuyaDpMap.parse(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)));
        }catch(Exception e){builtinMobility=null;log("Perfil Smart Mobility indisponível.");}
    }
    boolean builtinMatches(){return localOnline()&&v4Session!=null&&builtinMobility!=null&&builtinMobility.completeMatch(dpMonitor);}
    void bindBuiltinMobility(){
        if(!builtinMatches()){toast("Aguardando os 14 DPs compatíveis do perfil Smart Mobility.");return;}
        final long epoch=localEpoch;final String key=dpMapKey();
        new AlertDialog.Builder(this).setTitle("Usar perfil Smart Mobility?")
            .setMessage("Produto 7k4r1iry • 14 definições do fabricante e tipos conferidos com o equipamento conectado. Confirme que este é seu Smart Mobility. Vincular não envia nenhum comando.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Usar perfil",(d,w)->{
                if(epoch!=localEpoch||!builtinMatches()||!key.equals(dpMapKey())||key.isEmpty())return;
                try{if(!getPreferences(0).edit().putString(key,builtinMobility.normalized().toString()).commit()){toast("Falha ao salvar");return;}dpMap=builtinMobility;dpMapKey=key;show(5);toast("Perfil ativado: 7 comandos de fábrica.");}catch(Exception e){toast("Falha ao vincular");}
            }).show();
    }
    TuyaDpMap readMap(){return dpMap!=null?dpMap:builtinMatches()?builtinMobility:null;}
    String dpMetric(String code){
        TuyaDpMap map=readMap();if(map==null)return "—";
        for(TuyaDpDefinition d:map.entries.values())if(d.code.equals(code)){
            TuyaDpMonitor.Item i=dpMonitor.latest.get(d.id);
            if(i==null||i.type!=d.type)return "—";
            long sec=dpMonitor.age(SystemClock.elapsedRealtime(),i)/1000;
            return d.value(i.value)+(sec>10?"  • último dado "+sec+" s":"");
        }
        return "Não fornecido";
    }
    String dpMapKey="";
    static final int REQ_DP_MAP=25;
    long dpMapImportEpoch=-1;
    String dpMapKey(){
        if(v4Credentials==null||!localOnline())return "";
        try{return "tuya_dp_map_"+Protocols.hex(java.security.MessageDigest.getInstance("SHA-256").digest(v4Credentials.virtualId()));}catch(Exception e){return "";}
    }
    void loadDpMap(){
        dpMap=null;dpMapKey=dpMapKey();if(dpMapKey.isEmpty())return;
        try{String raw=getPreferences(0).getString(dpMapKey,"");if(!raw.isEmpty())dpMap=TuyaDpMap.fromNormalized(new JSONObject(raw));}catch(Exception e){log("Mapa DP salvo inválido; importação necessária.");}
    }
    void importDpMap(){
        if(!localOnline()||v4Session==null){toast("Autentique o dispositivo FD50 antes de vincular o mapa.");return;}if(v4Session.writing()||v4Session.preparing()){toast("Aguarde o ajuste atual.");return;}
        dpMapImportEpoch=localEpoch;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,REQ_DP_MAP);}catch(Exception e){toast("Seletor de arquivos indisponível");}
    }
    void readDpMap(Uri uri,long epoch){
        fileWorker.execute(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Arquivo indisponível");
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>512*1024)throw new IOException("Mapa excede 512 KB");out.write(buffer,0,n);}
                TuyaDpMap m=TuyaDpMap.parse(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)));
                h.post(()->{
                    if(destroyed||epoch!=localEpoch||!localOnline()||v4Session==null){toast("Sessão mudou; importe novamente.");return;}
                    int matched=0;for(TuyaDpDefinition def:m.entries.values()){TuyaDpMonitor.Item r=dpMonitor.latest.get(def.id);if(r!=null){if(r.type!=def.type){toast("Mapa incompatível: tipo do DP "+def.id+" diverge.");return;}matched++;}}
                    if(matched<3){toast("Mapa não conferiu com os DPs lidos; consulte o equipamento primeiro.");return;}
                    final String key=dpMapKey();if(key.isEmpty())return;
                    new AlertDialog.Builder(this).setTitle("Vincular mapa ao equipamento autenticado?")
                        .setMessage(m.entries.size()+" definições, "+matched+" tipos conferidos. Produto: "+(m.product.isEmpty()?"não informado":m.product)+". Confirme que o arquivo veio das funções do fabricante DESTE equipamento. O mapa não contém chaves e não escreve nada ao ser salvo.")
                        .setNegativeButton("Cancelar",null).setPositiveButton("Vincular",(d,w)->{
                            if(epoch!=localEpoch||!localOnline()||!key.equals(dpMapKey()))return;
                            try{if(!getPreferences(0).edit().putString(key,m.normalized().toString()).commit()){toast("Falha ao salvar mapa");return;}dpMap=m;dpMapKey=key;show(5);toast("Mapa vinculado à identidade autenticada");}catch(Exception e){toast("Mapa não salvo");}
                        }).show();
                });
            }catch(Exception e){h.post(()->{if(!destroyed)toast("Mapa inválido ou incompatível. Use somente o arquivo de funções exportado.");});}
        });
    }
    TuyaDpDefinition dpDef(TuyaDpMonitor.Item i){
        TuyaDpMap map=readMap();if(map==null||i==null)return null;TuyaDpDefinition d=map.entries.get(i.id);return d!=null&&d.type==i.type?d:null;
    }
    boolean canSettingWrite(TuyaDpDefinition d){
        if(!foreground||!localOnline()||v4Session==null||v4Session.writing()||v4Session.preparing()||d==null||dpMap==null||dpMap.entries.get(d.id)!=d||!d.supportedWrite())return false;
        if("7k4r1iry".equals(dpMap.product)&&!dpMap.completeMatch(dpMonitor))return false;
        TuyaDpMonitor.Item i=dpMonitor.latest.get(d.id);
        if(i==null||i.type!=d.type||!d.displayValueValid(i.value))return false;
        return !d.needsStationary()||dpMap.speed()!=null;
    }
    TextView dpLive;
    void sendSetting(TuyaDpDefinition def,String raw,int tries){
        if(!canSettingWrite(def)){toast("Aguarde o ajuste anterior ou a leitura do equipamento.");return;}
        if(v4Session.queryPending&&tries>0){final long epoch=localEpoch;h.postDelayed(()->{if(epoch==localEpoch)sendSetting(def,raw,tries-1);},500);return;}
        if(!v4Session.prepareSetting(def,raw,dpMap.speed(),true))toast("Não enviado: o patinete precisa estar parado e conectado.");
    }
    void addSwitches(LinearLayout c,TuyaDpDefinition def){
        ArrayList<Button> list=new ArrayList<>();
        int count=def.diagnosticWrite()?1:def.type==1?2:def.options.size();
        LinearLayout row=new LinearLayout(this);c.addView(row,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<count;i++){
            final String raw=def.diagnosticWrite()?"true":def.type==1?(i==0?"true":"false"):Integer.toString(i);
            String name=def.diagnosticWrite()?"Diagnosticar":def.type==1?(i==0?"LIGAR":"DESLIGAR"):TuyaDpDefinition.optionLabel(def.options.get(i));
            Button b=button(name,()->sendSetting(def,raw,10));b.setTag(raw);b.setTextSize(count>2?12:15);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(56),1);p.setMargins(dp(3),dp(6),dp(3),dp(2));
            row.addView(b,p);list.add(b);
        }
        dpAdjustButtons.put(def.id,list);
    }
    void refreshAdjustValues(){
        for(Map.Entry<Integer,TextView> e:dpAdjustValues.entrySet()){
            int id=e.getKey();TuyaDpDefinition def=dpMap==null?null:dpMap.entries.get(id);TuyaDpMonitor.Item i=dpMonitor.latest.get(id);
            if(def==null)continue;
            String value=!localOnline()||i==null?"Sem leitura":i.type==def.type?def.value(i.value):"Tipo divergente";
            e.getValue().setText(value);
            ArrayList<Button> list=dpAdjustButtons.get(id);
            if(list!=null)for(Button b:list){
                boolean on=i!=null&&b.getTag().equals(i.value)&&!def.diagnosticWrite(),can=canSettingWrite(def);
                int color="false".equals(b.getTag())?RED:TEAL;
                b.setEnabled(can);b.setAlpha(can?1f:0.45f);b.setTextColor(on?INK:color);
                b.setBackground(pill(on?color:PANEL,on?0:color,14));
            }
            if(dpLive!=null)dpLive.setText(localOnline()?dpMetric("speed")+"   •   bateria "+dpMetric("battery_percentage"):"Desconectado");
        }
    }
    String connectionShown(){return localOnline()?"BLE autenticado • "+localDps.length()+" parâmetros recebidos":connection;}
    String connectionDetailShown(){return localOnline()?"Sessão criptografada autenticada; leitura de aplicação confirmada.":ble.connectionDetail();}
    void dpPoints(List<TuyaLocalProtocol.Point> points){dpMonitor.add(points,System.currentTimeMillis(),SystemClock.elapsedRealtime());}
    void queryTuya(){if(!localOnline()){toast("Conecte e autentique o equipamento primeiro.");return;}
        if(v4Session!=null)v4Session.query();else if(localSession!=null)localSession.query();
        nextDpQuery=SystemClock.elapsedRealtime()+10000;
    }
    void copyTuyaPoints(){android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(cm!=null){try{cm.setPrimaryClip(ClipData.newPlainText("Parâmetros recebidos",localDps.toString(2)));toast("Parâmetros copiados");}catch(Exception e){toast("Não foi possível copiar.");}}
    }
    void dpMonitorTab(){
        LinearLayout p=card("Monitor Tuya • BLE local");dpSummary=text("",15,TEAL);p.addView(dpSummary);
        dpDashboard=text("",18,WHITE);p.addView(dpDashboard);
        if(dpMap==null&&v4Session!=null)addButton(p,"Ativar os 7 ajustes Smart Mobility",this::bindBuiltinMobility);
        addButton(p,"Abrir ajustes do equipamento",()->show(5));
        addButton(p,"Consultar agora",this::queryTuya);
        dpAutoButton=button("Ativar consulta periódica",()->{dpAuto=!dpAuto;if(dpAuto)queryTuya();refresh();});p.addView(dpAutoButton);
        addButton(p,"Salvar parâmetros como perfil",this::saveParameterProfileDialog);
        addButton(p,"Exportar registro CSV",()->{if(dpMonitor.history.isEmpty()){toast("Nenhum dado recebido.");return;}export("ws-tuya-telemetria.csv","text/csv",dpMonitor.csv());});
        addButton(p,"Copiar parâmetros lidos",this::copyTuyaPoints);
        if(v4Session!=null){addButton(p,"Salvar referência para comparar limites no Tuya",this::saveSpeedReference);addButton(p,"Comparar com referência salva",this::compareSpeedReference);}
        if(v4Session!=null)addButton(p,"Importar mapa de funções",this::importDpMap);
        addButton(p,"Marcar valores de referência",()->{dpMonitor.mark();dpRenderCache="";refresh();toast("Referência marcada. As mudanças serão destacadas.");});
        LinearLayout g=card("Gráfico de Data Points");
        dpChartLabel=text("Selecione um parâmetro numérico",14,TEAL);g.addView(dpChartLabel);
        addButton(g,"Selecionar parâmetro para gráfico",this::chooseDpChart);
        dpChart=new TuyaChart();g.addView(dpChart,new LinearLayout.LayoutParams(-1,dp(175)));
        note(g,"Amostras reais recebidas; sem interpolar dados ausentes. Escala bruta até importar o mapa.");
        LinearLayout q=card("Todos os parâmetros recebidos");
        note(q,"Mapeamento pelo esquema do produto quando identificado; os demais DPs continuam brutos. A idade de cada leitura é exibida.");
        dpRows=text("",14,WHITE);dpRows.setTextIsSelectable(true);q.addView(dpRows);
        addButton(q,"Abrir ajustes Tuya",()->show(5));
        addButton(q,"Diagnóstico BLE",()->show(10));
        refresh();
    }
    void chooseDpChart(){
        ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        for(TuyaDpMonitor.Item i:dpMonitor.latest.values())if(i.type==2){ids.add(i.id);TuyaDpDefinition d=dpDef(i);labels.add("DP "+i.id+(d==null?"": " • "+d.label()));}
        if(ids.isEmpty()){toast("Nenhum dado numérico recebido.");return;}
        new AlertDialog.Builder(this).setTitle("Parâmetro para gráfico").setItems(labels.toArray(new String[0]),(d,w)->{dpChartId=ids.get(w);lastDpDisplay=0;refresh();}).show();
    }
    final class TuyaChart extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        TuyaChart(){super(MainActivity.this);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);c.drawColor(BG);float w=getWidth(),h=getHeight(),left=dp(12),right=w-dp(12),top=dp(24),bottom=h-dp(26);
            List<TuyaDpMonitor.Item> points=dpMonitor.numericSeries(dpChartId,180);
            paint.setColor(LINE);paint.setStrokeWidth(dp(1));for(int j=0;j<=4;j++){float y=top+j*(bottom-top)/4;c.drawLine(left,y,right,y,paint);}
            paint.setColor(MUTED);paint.setTextSize(dp(12));
            if(points.size()<2){c.drawText("Aguardando pelo menos duas leituras",left,top+dp(16),paint);return;}
            long min=Long.MAX_VALUE,max=Long.MIN_VALUE;
            for(TuyaDpMonitor.Item i:points){long n=Long.parseLong(i.value);min=Math.min(n,min);max=Math.max(n,max);}
            long start=points.get(0).elapsed,end=points.get(points.size()-1).elapsed;
            double range=Math.max(1,(double)max-min),span=Math.max(1,end-start);
            TuyaDpDefinition def=dpDef(dpMonitor.latest.get(dpChartId));
            String a=def==null?Long.toString(min):def.value(Long.toString(min)),b=def==null?Long.toString(max):def.value(Long.toString(max));
            c.drawText("Máx "+b,left,dp(15),paint);c.drawText("Mín "+a+" • "+points.size()+" amostras",left,h-dp(8),paint);
            paint.setColor(TEAL);paint.setStrokeWidth(dp(2));Path path=new Path();boolean first=true;
            for(TuyaDpMonitor.Item i:points){float x=left+(float)((i.elapsed-start)/span)*(right-left),y=bottom-(float)((Long.parseLong(i.value)-min)/range)*(bottom-top);
                if(first){path.moveTo(x,y);first=false;}else path.lineTo(x,y);c.drawCircle(x,y,dp(2),paint);}
            paint.setStyle(Paint.Style.STROKE);c.drawPath(path,paint);paint.setStyle(Paint.Style.FILL);
        }
    }
    void copyAdjustmentEvidence(){
        if(v4Session==null){toast("Sessão não disponível");return;}
        android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico de ajuste sem credenciais",v4Session.evidence()));toast("Diagnóstico copiado. Envie para análise.");}
    }
    String speedRefKey(){String k=dpMapKey();return k.isEmpty()?"":"speed_ref_"+k;}
    void saveSpeedReference(){
        String k=speedRefKey();if(k.isEmpty()||v4Session==null){toast("Autentique e leia dados primeiro.");return;}
        JSONObject saved=new JSONObject();int count=0;
        try{for(TuyaDpMonitor.Item i:dpMonitor.latest.values())if(i.type==2&&dpMonitor.age(SystemClock.elapsedRealtime(),i)<=30000){saved.put(Integer.toString(i.id),i.value);count++;}
            if(count==0){toast("Consulte os dados primeiro.");return;}
            if(!getPreferences(0).edit().putString(k,saved.toString()).commit()){toast("Não foi possível salvar referência.");return;}
            new AlertDialog.Builder(this).setTitle("Referência salva").setMessage("Desconecte o WS, abra o Tuya e diminua somente um limite de velocidade, com o veículo parado. Depois desconecte o Tuya, reconecte o WS, consulte os dados e toque em Comparar com referência salva. A comparação não transmite comandos.").setPositiveButton("OK",null).show();
        }catch(Exception e){toast("Erro ao salvar referência.");}
    }
    void compareSpeedReference(){
        String k=speedRefKey();if(k.isEmpty()){toast("Autentique o mesmo equipamento primeiro.");return;}
        try{String raw=getPreferences(0).getString(k,"");if(raw.isEmpty()){toast("Nenhuma referência salva para este equipamento.");return;}
            JSONObject before=new JSONObject(raw);StringBuilder result=new StringBuilder("Comparação de valores inteiros brutos (sem função ou unidade presumida):\n");
            int changed=0,matched=0;
            for(TuyaDpMonitor.Item i:dpMonitor.latest.values())if(i.type==2&&before.has(Integer.toString(i.id))&&dpMonitor.age(SystemClock.elapsedRealtime(),i)<=30000){
                String prev=before.getString(Integer.toString(i.id));matched++;if(!prev.equals(i.value)){changed++;result.append("DP ").append(i.id).append(": ").append(prev).append(" → ").append(i.value).append("\n");}}
            if(matched==0){toast("Consulte os dados atuais antes de comparar.");return;}
            if(changed==0)result.append("Nenhum valor alterado entre as leituras.\n");
            result.append("Comparados: ").append(matched).append(" • alterados: ").append(changed);
            String text=result.toString();
            new AlertDialog.Builder(this).setTitle("Comparação de limites").setMessage(text).setNegativeButton("Fechar",null).setPositiveButton("Copiar",(d,w)->{
                android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Comparação anônima",text));toast("Comparação copiada");}}).show();
        }catch(Exception e){toast("Não foi possível comparar.");}
    }
    void dpAdjustTab(){
        LinearLayout p=card("Ajustes Tuya");dpAdjustState=text(v4Status,14,TEAL);p.addView(dpAdjustState);
        note(p,"Ajustes de fábrica • veículo estacionado. Alterações são feitas individualmente, sem reaplicar perfis automaticamente.");
        addButton(p,"Atualizar dados do equipamento",this::queryTuya);
        if(v4Session!=null)addButton(p,"Copiar diagnóstico do ajuste",this::copyAdjustmentEvidence);
        addButton(p,"Planejar ensaio 70 km/h / 100 A",()->show(11));
        profileActions(p);
        if(dpMap==null){
            LinearLayout q=card("Vincular funções");
            if(v4Session!=null&&builtinMatches())addButton(q,"Usar perfil Smart Mobility (7 ajustes)",this::bindBuiltinMobility);
            else note(q,"Aguardando mapa compatível. Consulte os parâmetros.");
            if(v4Session!=null)addButton(q,"Importar outro mapa de funções JSON",this::importDpMap);
        }else{
            LinearLayout live=card("Velocidade agora");dpLive=text("—",30,TEAL);live.addView(dpLive);
            note(live,"Este modelo não informa amperagem nem permite alterar o limite de velocidade por Bluetooth.");
            LinearLayout q=card("Comandos de fábrica");
            note(q,"Produto "+dpMap.product+" • valores atuais, resposta e releitura. Toque para enviar na hora. Trava, modo, cruzeiro, partida e diagnóstico só são enviados com o patinete parado.");
            for(TuyaDpDefinition def:dpMap.entries.values()){
                if(!def.writable)continue;
                LinearLayout c=card(def.label());note(c,"DP "+def.id);
                TextView val=text("",18,WHITE);c.addView(val);dpAdjustValues.put(def.id,val);
                if(def.supportedWrite())addSwitches(c,def);
                else note(c,"Escrita declarada, mas não habilitada nesta versão.");
            }
            LinearLayout r=card("Outras configurações");
            note(r,"O fabricante não declarou aumento de limite de velocidade ou amperagem neste produto. Os DPs personalizados só podem ser monitorados enquanto não houver definição.");
            addButton(r,"Importar outro mapa JSON",this::importDpMap);
            addButton(r,"Remover mapa deste equipamento",()->{String k=dpMapKey();if(v4Session!=null&&(v4Session.writing()||v4Session.preparing())){toast("Aguarde o ajuste atual.");return;}if(!k.isEmpty()&&getPreferences(0).edit().remove(k).commit()){dpMap=null;show(5);}});
        }
        addButton(p,"Exportar diagnóstico",this::exportJson);
        refreshAdjustValues();
    }
    void refreshDp(){
        if(dpSummary==null||dpRows==null)return;
        long now=SystemClock.elapsedRealtime();
        if(now-lastDpDisplay<700)return;
        lastDpDisplay=now;
        String title=localOnline()?localDeviceName+" • "+dpMonitor.latest.size()+" parâmetros\n"+firmware:"Sessão encerrada. Reconecte para novas leituras.";
        dpSummary.setText(title+"\n"+dpMonitor.history.size()+" registros nesta sessão");
        if(dpDashboard!=null)dpDashboard.setText(!localOnline()?"Sem leituras ao vivo":readMap()==null?"Aguardando mapa de funções":"Velocidade  "+dpMetric("speed")+"\nBateria  "+dpMetric("battery_percentage")+"\nQuilometragem  "+dpMetric("mileage_total")+"\nDistância da viagem  "+dpMetric("mileage_once")+"\nTempo da viagem  "+dpMetric("ridetime_once")+"\nEstado  "+dpMetric("status")+"\nBateria: "+dpMetric("battery_status"));
        if(dpAutoButton!=null){dpAutoButton.setText(dpAuto?"Pausar consulta periódica":"Ativar consulta periódica (10 s)");dpAutoButton.setEnabled(localOnline());}
        if(dpChart!=null&&dpChartLabel!=null){
            if(dpChartId<0){for(TuyaDpMonitor.Item i:dpMonitor.latest.values())if(i.type==2){dpChartId=i.id;break;}}
            TuyaDpMonitor.Item item=dpMonitor.latest.get(dpChartId);TuyaDpDefinition d=dpDef(item);
            dpChartLabel.setText(item==null?"Selecione um parâmetro numérico":"DP "+dpChartId+(d==null?" • valor bruto":" • "+d.label())+" • "+(d==null?item.value:d.value(item.value)));
            dpChart.invalidate();
        }
        StringBuilder b=new StringBuilder();
        for(TuyaDpMonitor.Item i:dpMonitor.latest.values()){
            if(b.length()>0)b.append("\n\n");
            b.append("DP ").append(i.id).append(" • ").append(TuyaDpMonitor.kind(i.type)).append("\n");
            b.append(TuyaDpMonitor.display(i)).append("   •   ").append(dpMonitor.age(now,i)/1000).append(" s atrás");
            if(dpMonitor.changed(i.id))b.append("   •   ALTERADO (antes ").append(TuyaDpMonitor.display(dpMonitor.baseline.get(i.id))).append(")");
            TuyaDpDefinition def=dpDef(i);
            if(def!=null)b.append("\n").append(def.label()).append(" • ").append(def.value(i.value));
            else b.append("\nFunção não definida no mapa");
        }
        String rendered=b.length()==0?"Aguardando relatórios autenticados…":b.toString();
        if(!dpRenderCache.equals(rendered)){dpRenderCache=rendered;dpRows.setText(rendered);}
    }
    boolean localOnline(){return (localSession!=null&&localSession.online())||(v4Session!=null&&v4Session.online());}
    Protocols.Decoder decoder=new Protocols.Decoder(false);
    BatteryProtocols.Decoder batteryDecoder=new BatteryProtocols.Decoder(true);
    final LinkedHashMap<String,String> identityFields=new LinkedHashMap<>();
    String batteryCells="",kcqGears=""; boolean kcqCapture=false; KcqProtocol.Decoder kcqDecoder=new KcqProtocol.Decoder(); TextView identityView,batteryCellsView;
    final LinkedHashMap<String,String> ebikeConfig=new LinkedHashMap<>();
    final EbikeProtocols.Decoder ebikeDecoder=new EbikeProtocols.Decoder();
    boolean bafangIdentity=false; int usbProfile=-1; TextView ebikeView; long ebikeLast=0;
    StringBuilder ascii=new StringBuilder();
    String connection="Desconectado", firmware="—", confirmed="Protocolo não confirmado", activeTransport="Nenhum", lastAlarm="", gattHints="";
    int mode=0,service=0, selectedDevice=-1,selectedChar=-1,tab=0, pollStep=0; volatile int usbEpoch=0;
    boolean bound=false,poll=false,waiting=false,usbConnecting=false, destroyed=false;
    int expected=-1, expectedAddr=-1;
    int fwMajor=-1,fwMinor=-1,m365Version=-1,parking=-1,parkingTarget=-1;
    final Stationary still=new Stationary();
    final PassiveDisplays passiveDisplays=new PassiveDisplays();
    boolean limitsInvalid=false;
    VescLimits originalLimits,currentLimits,pendingLimits;
    String vescStage="",adjustment="Nenhum ajuste confirmado";
    long controlEpoch=0;
    TextView adjustStatus,m365Status,hiboyStatus;
    Button limitsRead,limitsApply,limitsRestore,parkingOn,parkingOff,hiboyApply;
    EditText limitSpeed,limitBattery,limitMotor,hiboySpeed;
    long requestDeadline=0,lastSample=0,nextBatteryPoll=0;
    int labGeneration=0,labMaxDeciA=0; boolean labVerified=false;int labA=-1,labS=-1,pendingA=-1,pendingS=-1;String labPhase="";
    double wheel=10,gear=1,alarmA=Double.NaN,alarmT=Double.NaN;int poles=15;
    Protocols.Sample latest;
    TextView status,protocolState,fw,kpi,summary,alarmText,logView,calcText,simStatus,labStatus,listHint,gattHintView;
    LinearLayout body,root,deviceList,charList;
    Spinner modeView,svcView,deviceSpinner,charSpinner;
    Button queryButton,pollButton,bindButton,readButton,subButton,labApply,labRead;
    EditText wheelEdit,gearEdit,polesEdit,alarmAEdit,alarmTEdit,labCurrent,labSpeed,simCurrent,simSpeed,simCutA,simCutT;
    ChartView chart;
    TextView scanHealth;EditText deviceSearch;
    String deviceFilter="";
    Button scanStandard,scanExtended,scanClassic,scanStop,connectBleButton,connectSppButton;
    Runnable pendingBluetoothAction;
    SearchFlow searchFlow;
    String searchMessage="Toque em Buscar equipamentos para iniciar.";
    FrameLayout content;
    LinearLayout navigation;
    TextView searchState,resultsCount,radioState,linkBadge,connectionEmpty;
    String lastSearchEvidence="Nenhuma pesquisa executada";
    PendingIntent usbPermissionIntent;
    ProgressBar searchProgress;
    Button mainSearch,disconnectButton,openDeviceButton;
    ListView resultList;
    ResultAdapter resultAdapter;
    boolean pickerActive=false;String pickerAddress="";int pickerGeneration=0,pickerRequest=0;
    final PickerFlow pickerFlow=new PickerFlow();
    BleLink.Device pickerCandidate;
    String pickerLastResult="Nenhum seletor iniciado";
    long pickerTicket=0;
    int buttonPresses=0;
    static final int REQ_PICKER=21, REQ_IMPORT_PROFILE=22;

    boolean pendingDiscovery;
    static final int REQ_BLUETOOTH_PERMS=8,REQ_ENABLE_BT=19,REQ_LOCATION=20;

    byte[] exportData;String exportMime;
    final Runnable tick=new Runnable(){public void run(){if(destroyed)return;
        if(waiting&&android.os.SystemClock.elapsedRealtime()>requestDeadline){waiting=false;poll=false;pendingA=pendingS=-1;labPhase="";decoder.clear();ascii.setLength(0);log("Resposta de aplicação não recebida; operação interrompida. Se houve escrita, resultado desconhecido; confira no equipamento.");disconnectAll();confirmed="Sem resposta confirmada — reconecte";refresh();}
        if(poll&&!waiting&&transportReady()&&!sim.running)queryNext();
        if((dpAuto&&tab==1||tab==5&&v4Session!=null&&!v4Session.writing()&&!v4Session.preparing())&&foreground&&localOnline()&&SystemClock.elapsedRealtime()>=nextDpQuery)queryTuya();
        if(sim.running){Protocols.Sample s=sim.step(.25,wheel,gear,poles);append(s);if(sim.fault)lastAlarm="SIMULAÇÃO: proteção latched, alvo zerado.";}
        refresh();maybeOfferHandoff();h.postDelayed(this,250);
    }};
    final BroadcastReceiver usbReceiver=new BroadcastReceiver(){public void onReceive(Context c,Intent in){
        if(USB_PERMISSION.equals(in.getAction())){
            UsbDevice d=in.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if(!usbConnecting||in.getIntExtra("ws_usb_epoch",-1)!=usbEpoch||d==null||selectedUsb==null||!d.equals(selectedUsb))return;
            clearUsbPermission();if(in.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED,false)&&usbManager.hasPermission(d))openUsb(d);else {usbConnecting=false;selectedUsb=null;usbProfile=-1;state("Permissão USB negada");}
        }else if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(in.getAction())){
            UsbDevice d=in.getParcelableExtra(UsbManager.EXTRA_DEVICE);if(d!=null&&d.equals(selectedUsb)){disconnectAll();state("USB retirado");}
        }
    }};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ble=new BleLink(this,this);localVault=new TuyaLocalVault(this);v4Vault=new TuyaV4Vault(this);loadBuiltinMobility();
        classic=new ClassicLink(new ClassicLink.Listener(){
            public void state(String why){MainActivity.this.state(why);log(why);}
            public void data(byte[] b){log("SPP RX "+Protocols.hex(b));MainActivity.this.data(b,false);}
            public void closed(String why){activeTransport="Nenhum";resetProtocol();MainActivity.this.state(why);log(why);}
        });
        searchFlow=new SearchFlow(new SearchFlow.Port(){
            public void stageStarted(long ticket,SearchFlow.Stage stage){
                searchMessage=stage==SearchFlow.Stage.CONTROLLERS?"Buscando serviços de controladoras e BMS conhecidos…":stage==SearchFlow.Stage.TUYA||stage==SearchFlow.Stage.TUYA_EXTENDED?"Procurando anúncios Tuya por serviço/fabricante…":stage==SearchFlow.Stage.TUYA_INTENT?"Procurando Tuya pela entrega alternativa do Android…":stage==SearchFlow.Stage.ADDRESS?"Procurando endereço selecionado…":stage==SearchFlow.Stage.BLE?(longBleSearch?"Busca BLE prolongada (2 min)…":"Buscando anúncios BLE…"):stage==SearchFlow.Stage.EXTENDED?"Buscando BLE estendido…":"Buscando Bluetooth clássico…";
                log("BUSCA etapa "+stage);refresh();
                // Dispatch after drawing the immediate feedback. Ignore stale tickets.
                h.post(()->launchScanStage(ticket,stage));
            }
            public void completed(String detail,boolean cancelled){
                lastSearchEvidence=detail;log("BUSCA "+detail);
                searchMessage=cancelled?"Busca interrompida.":found.isEmpty()?"Nenhum equipamento encontrado. Consulte Diagnóstico Bluetooth. Última etapa: "+ble.scanDetail():"Busca concluída • "+found.size()+" equipamentos.";
                state(searchMessage);refresh();
            }
            public void cancelRadio(){ble.stopScan();}
        });
        usbManager=(UsbManager)getSystemService(USB_SERVICE);
        IntentFilter filter=new IntentFilter();filter.addAction(USB_PERMISSION);filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(usbReceiver,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(usbReceiver,filter);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);setContentView(root);
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);header.setPadding(dp(18),dp(12),dp(18),dp(10));header.setBackgroundColor(BG);
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text("WS PATINETE",18,WHITE);title.setTypeface(null,Typeface.BOLD);brand.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        linkBadge=text("OFFLINE",11,MUTED);linkBadge.setTypeface(null,Typeface.BOLD);linkBadge.setPadding(dp(10),dp(5),dp(10),dp(5));linkBadge.setBackground(pill(PANEL,LINE,100));brand.addView(linkBadge);
        header.addView(brand);status=text("Desconectado",12,MUTED);status.setMaxLines(2);header.addView(status);root.addView(header);
        View line=new View(this);line.setBackgroundColor(LINE);root.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        navigation=new LinearLayout(this);navigation.setBackgroundColor(PANEL);navigation.setPadding(dp(8),dp(5),dp(8),dp(6));root.addView(navigation,new LinearLayout.LayoutParams(-1,-2));
        loadProfiles();loadParameterProfiles();restoreDraft();show(0);h.post(tick);
    }
    void launchScanStage(long ticket,SearchFlow.Stage stage){
                    if(!searchFlow.accepts(ticket)||destroyed)return;
                    long wait=stage==SearchFlow.Stage.CLASSIC?0:ble.nextScanWaitMs();
                    if(wait>0){searchMessage="Aguardando liberação do scanner Android ("+((wait+999)/1000)+" s). A busca continuará automaticamente.";refresh();h.postDelayed(()->launchScanStage(ticket,stage),Math.min(wait+50,1000));return;}
                    if(stage==SearchFlow.Stage.CLASSIC)ble.startClassicScan(true,detail->stageDone(ticket,detail));
                    else if(stage==SearchFlow.Stage.TUYA||stage==SearchFlow.Stage.TUYA_EXTENDED||stage==SearchFlow.Stage.TUYA_INTENT)
                        ble.startFocusedScan(stage==SearchFlow.Stage.TUYA_EXTENDED,stage==SearchFlow.Stage.TUYA_INTENT,"",stage==SearchFlow.Stage.TUYA_INTENT?35000:20000,detail->stageDone(ticket,detail));
                    else if(stage==SearchFlow.Stage.CONTROLLERS)ble.startControllerScan(30000,detail->stageDone(ticket,detail));
                    else if(stage==SearchFlow.Stage.ADDRESS)ble.startFocusedScan(false,false,focusedAddress,60000,detail->stageDone(ticket,detail));
                    else ble.startScan(stage==SearchFlow.Stage.EXTENDED,true,stage==SearchFlow.Stage.BLE?(longBleSearch?120000:18000):12000,detail->stageDone(ticket,detail));
    }
    String bluetoothReport(){
        String[] missing=missingBluetoothPermissions(true);
        return "WS Patinete 4.7.1 • Android API "+Build.VERSION.SDK_INT+"\nBluetooth: "+(ble.bluetoothOn()?"ligado":"desligado ou sem permissão")+"\nPermissões pendentes: "+(missing.length==0?"nenhuma":String.join(", ",missing))+"\nLocalização: "+(locationOn()?"ligada":"desligada")+"\n\nEstado atual: "+connectionShown()+"\nEtapa GATT: "+ble.connectionStage()+"\nÚltimo código GATT: "+(ble.lastGattStatus()==-999?"nenhum":ble.lastGattStatus())+"\n"+connectionDetailShown()+"\nSessão de aplicação: "+(localOnline()?"Tuya local autenticada":"não confirmada")+"\nFD50: "+((!v4Address.isEmpty()&&ble.lastAddress().equalsIgnoreCase(v4Address))?v4Status+"\n"+(v4Session!=null?v4Session.evidence():v4Evidence):"Não tentada para este alvo")+"\nVínculo Android: "+ble.bondState()+"\n"+ble.fd50Probe()+"\n\nALVO\n"+ble.targetEvidence()+"\n\n"+ble.connectionEvidence()+"\n\nIdentidade SIG: "+identityText()+"\n\nÚltima busca: "+lastSearchEvidence+"\nEventos recebidos: "+ble.scanEvents()+"\nTuya: "+HandoffService.status().detail;
    }
    void copyBluetoothReport(){
        android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico Bluetooth",bluetoothReport()));toast("Relatório copiado. Cole na conversa.");}
    }
    void bluetoothDiagnostic(){show(10);}
    TextView diagnosticResult,diagnosticReport;
    Button diagnosticDisconnect,diagnosticRetry,diagnosticIdentity,diagnosticAdvanced;
    void diagnosticTab(){
        LinearLayout p=card("Conexão BLE • diagnóstico ao vivo");
        diagnosticResult=text("",17,TEAL);p.addView(diagnosticResult);
        addButton(p,"Autenticar / reconectar Tuya FD50",this::offerV4);
        addButton(p,"Consultar dados Tuya autenticados",this::showTuyaData);
        addButton(p,"Copiar relatório completo (sem chaves)",this::copyBluetoothReport);
        addButton(p,"Consultar recurso FD50 de leitura",()->{if(!ble.probeFd50())toast("Conecte em modo diagnóstico (GATT), sem sessão ativa. Recurso de leitura deve estar presente.");});
        diagnosticDisconnect=button("Cancelar tentativa / desconectar",()->{disconnectAll();refresh();});p.addView(diagnosticDisconnect);
        diagnosticRetry=button("Reconectar sem autenticar (diagnóstico)",this::retryDiagnostic);p.addView(diagnosticRetry);
        diagnosticIdentity=button("Ler identificação padrão (se disponível)",this::readStandardIdentity);p.addView(diagnosticIdentity);
        diagnosticAdvanced=button("Abrir serviços e perfis",()->show(6));p.addView(diagnosticAdvanced);
        addButton(p,"Voltar aos dispositivos encontrados",()->show(0));
        LinearLayout report=card("Relatório do equipamento");
        diagnosticReport=text("",12,WHITE);diagnosticReport.setTypeface(Typeface.MONOSPACE);diagnosticReport.setTextIsSelectable(true);report.addView(diagnosticReport);
    }
    void retryDiagnostic(){
        if(ble.connecting()||linkConnected()||localConnecting||pendingBluetoothAction!=null||pickerActive||usbConnecting||classic.connecting()){toast("Desconecte ou aguarde antes de tentar novamente.");return;}
        String address=ble.lastAddress();
        if(!BluetoothAdapter.checkBluetoothAddress(address)){toast("Selecione um equipamento na busca.");return;}
        withBluetooth(false,()->{BleLink.Device dev=ble.diagnosticTarget(address);if(dev!=null)connectDiagnostic(dev,false);else toast("Endereço indisponível; faça nova busca.");});
    }
    void connectDiagnostic(BleLink.Device dev,boolean wait){
        if(ble.sameActiveTarget(dev.address)){show(10);return;}
        connectDevice(dev,false,wait);if(foreground)show(10);
    }
    void saveDraft(){
        if(!drafts.invalid().isEmpty())return;
        getPreferences(0).edit().putString("draft_cache_v1",new JSONObject(drafts.snapshot()).toString()).putString("draft_profile_id",loadedProfileId).apply();
    }
    void restoreDraft(){
        try{JSONObject j=new JSONObject(getPreferences(0).getString("draft_cache_v1","{}"));Map<String,String> values=new LinkedHashMap<>();
            for(Iterator<String> it=j.keys();it.hasNext();){String k=it.next();values.put(k,j.getString(k));}
            if(drafts.restore(values)){String id=getPreferences(0).getString("draft_profile_id","");if(profileById(id)!=null)loadedProfileId=id;}
        }catch(Exception ignored){}
    }
    void stageDone(long ticket,String detail){
        // Wait briefly between radio methods to let firmware release the controller.
        h.postDelayed(()->{if(searchFlow.accepts(ticket))searchFlow.finished(ticket,detail);},500);
    }
    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(3),0,dp(3));return t;}
    GradientDrawable pill(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    GradientDrawable bg(int color){return pill(color,LINE,14);}
    LinearLayout card(String label){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(15),dp(12),dp(15),dp(12));l.setBackground(bg(PANEL));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(12));body.addView(l,p);
        if(!label.isEmpty()){TextView t=text(label,18,WHITE);t.setTypeface(null,Typeface.BOLD);l.addView(t);}return l;
    }
    Button button(String label,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(14);b.setTextColor(TEAL);b.setMinHeight(dp(48));b.setPadding(dp(10),0,dp(10),0);
        android.content.res.ColorStateList ripple=android.content.res.ColorStateList.valueOf(0x3351e0c4);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ripple,pill(PANEL,LINE,12),null));b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));p.setMargins(0,dp(5),0,dp(3));b.setLayoutParams(p);return b;
    }
    Button primary(String label,Runnable action){
        Button b=button(label,action);b.setTextSize(17);b.setTypeface(null,Typeface.BOLD);b.setTextColor(INK);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33000000),pill(TEAL,0,14),null));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(58));p.setMargins(0,dp(9),0,dp(5));b.setLayoutParams(p);return b;
    }
    void addButton(LinearLayout p,String label,Runnable action){p.addView(button(label,action));}
    void note(LinearLayout p,String s){p.addView(text(s,13,MUTED));}
    EditText edit(LinearLayout p,String label,String val,boolean numeric){
        if(!label.isEmpty())p.addView(text(label,12,MUTED));
        EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setText(val);e.setTextSize(14);e.setPadding(dp(12),dp(10),dp(12),dp(10));e.setBackground(pill(BG,LINE,10));if(numeric)e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(46));lp.setMargins(0,dp(4),0,dp(5));p.addView(e,lp);return e;
    }
    EditText draftEdit(LinearLayout p,String label,String key){
        EditText e=edit(p,label,drafts.get(key),true);
        e.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int start,int count,int after){}
            public void onTextChanged(CharSequence t,int start,int before,int count){drafts.set(key,t.toString());h.removeCallbacks(saveDraftTask);h.postDelayed(saveDraftTask,500);}
            public void afterTextChanged(android.text.Editable e){}
        });
        return e;
    }
    Spinner spinner(LinearLayout p,String[] values,int sel,java.util.function.IntConsumer set){
        Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,values);s.setAdapter(a);s.setSelection(Math.max(0,Math.min(values.length-1,sel)));
        s.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> v,View view,int pos,long id){set.accept(pos);}public void onNothingSelected(AdapterView<?> v){}});p.addView(s);return s;
    }
    void show(int n){
        if(n!=5&&v4Session!=null)v4Session.cancelPendingSetting();tab=n;content.removeAllViews();dpAdjustValues.clear();dpAdjustButtons.clear();dpDashboard=null;dpSummary=dpRows=dpAdjustState=dpChartLabel=null;dpAutoButton=null;dpChart=null;dpRenderCache="";lastDpDisplay=0;diagnosticResult=diagnosticReport=null;diagnosticDisconnect=diagnosticRetry=diagnosticIdentity=diagnosticAdvanced=null;scanHealth=null;deviceSearch=null;scanStandard=scanExtended=scanClassic=scanStop=connectBleButton=connectSppButton=null;
        handoffStatusView=null;handoffButton=null;mainSearch=disconnectButton=openDeviceButton=null;searchState=resultsCount=radioState=connectionEmpty=null;searchProgress=null;resultList=null;resultAdapter=null;
        identityView=batteryCellsView=null;protocolState=fw=kpi=summary=alarmText=logView=calcText=simStatus=labStatus=listHint=gattHintView=null;chart=null;adjustStatus=m365Status=hiboyStatus=null;limitsRead=limitsApply=limitsRestore=parkingOn=parkingOff=hiboyApply=null;deviceSpinner=charSpinner=modeView=svcView=null;charList=null;
        queryButton=pollButton=bindButton=readButton=subButton=labApply=labRead=null;ebikeView=null;
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(12),dp(16),dp(12));
        if(n==0){content.addView(body,new FrameLayout.LayoutParams(-1,-1));connectionTab();}
        else{ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.addView(body);content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
            if(n==1&&localOnline()){dpMonitorTab();}
            else if(n==1){LinearLayout section=card("Equipamento conectado");note(section,"Selecione um perfil somente após identificar o controlador.");if(ble.tuyaSession())addButton(section,"Ver dados BLE locais",this::showTuyaData);else addButton(section,"Identificar protocolo e serviços Bluetooth",()->show(6));dataTab();}
            else if(n==2)simulationTab();else if(n==3)profileTab();else if(n==5){if(localOnline())dpAdjustTab();else adjustTab();}else if(n==6)deviceTab();else if(n==7)workshopTab();else if(n==8)parameterProfilesTab();else if(n==9)firmwareCatalogTab();else if(n==10)diagnosticTab();else if(n==11)benchPlanTab();else logsTab();
        }
        navigation.removeAllViews();
        String[] titles={"Conectar","Monitor","Ajustes","Oficina"};int[] targets={0,1,5,7};
        int selected=(n==0||n==10?0:n==1||n==6?1:n==5?2:3);
        for(int i=0;i<titles.length;i++){final int target=targets[i];Button v=button(titles[i],()->show(target));v.setTextSize(12);v.setPadding(0,0,0,0);
            v.setTextColor(i==selected?INK:MUTED);v.setBackground(pill(i==selected?TEAL:PANEL,0,12));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),0,dp(3),0);navigation.addView(v,lp);}
        refresh();
    }
    void connectionTab(){
        LinearLayout outer=body;body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout hero=card("");
        TextView heading=text("Conecte seu equipamento",23,WHITE);heading.setTypeface(null,Typeface.BOLD);hero.addView(heading);
        radioState=text("",12,MUTED);hero.addView(radioState);
        mainSearch=primary("Buscar equipamentos",this::primarySearch);mainSearch.setId(android.view.View.generateViewId());hero.addView(mainSearch);
        handoffButton=button("Reconectar após usar o Tuya",this::handoffMenu);hero.addView(handoffButton);
        handoffStatusView=text("",12,MUTED);handoffStatusView.setMaxLines(3);hero.addView(handoffStatusView);
        addButton(hero,"Conectar Tuya com perfil salvo",this::offerV4);
        addButton(hero,"GATT já conectado (Tuya)",this::chooseActiveGatt);
        searchProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);searchProgress.setIndeterminate(true);searchProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(TEAL));hero.addView(searchProgress,new LinearLayout.LayoutParams(-1,dp(4)));
        searchState=text(searchMessage,13,MUTED);searchState.setMaxLines(4);hero.addView(searchState);
        LinearLayout controls=new LinearLayout(this);
        Button other=button("Outros meios",this::otherMethods);controls.addView(other,new LinearLayout.LayoutParams(0,dp(46),1));
        disconnectButton=button("Desconectar",()->{disconnectAll();searchMessage="Desconectado. Pronto para nova busca.";refresh();});Button diag=button("Diagnóstico BLE",this::bluetoothDiagnostic);controls.addView(diag,new LinearLayout.LayoutParams(0,dp(46),1));
        hero.addView(controls);hero.addView(disconnectButton);
        openDeviceButton=button("Abrir dispositivo conectado",()->{if(localOnline())showTuyaData();else show(6);});hero.addView(openDeviceButton);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=text("Dispositivos encontrados",17,WHITE);label.setTypeface(null,Typeface.BOLD);head.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        resultsCount=text("0",14,TEAL);head.addView(resultsCount);body.addView(head);
        deviceSearch=edit(body,"",deviceFilter,false);deviceSearch.setHint("Filtrar por nome ou endereço");
        deviceSearch.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int start,int count,int after){}public void onTextChanged(CharSequence t,int start,int before,int count){deviceFilter=t.toString();renderDevices();}public void afterTextChanged(android.text.Editable e){}});
        connectionEmpty=text("Nenhum dispositivo encontrado.",14,MUTED);body.addView(connectionEmpty);
        LinearLayout listHeader=body;body=outer;
        resultList=new ListView(this);resultList.setDivider(null);resultList.setVerticalScrollBarEnabled(true);resultList.setFastScrollEnabled(false);resultList.setClipToPadding(false);resultList.setItemsCanFocus(true);body.addView(resultList,new LinearLayout.LayoutParams(-1,0,1));
        resultList.addHeaderView(listHeader,null,false);resultAdapter=new ResultAdapter();resultList.setAdapter(resultAdapter);
        resultList.setOnItemClickListener((parent,v,pos,id)->{Object item=parent.getItemAtPosition(pos);if(item instanceof BleLink.Device)chooseResult((BleLink.Device)item);});
        renderDevices();refresh();
    }
    void workshopTab(){
        LinearLayout p=card("Ferramentas da oficina");
        addButton(p,"Conectar equipamento do catálogo (USB)",this::chooseEbike);
        addButton(p,"Conectar USB serial",this::chooseUsb);
        addButton(p,"Reconectar após usar o Tuya",this::handoffMenu);
        addButton(p,"Conexão Tuya — opções",this::tuyaOptions);
        addButton(p,"Perfis salvos de parâmetros",()->show(8));
        addButton(p,"Salvar parâmetros atuais como perfil",this::saveParameterProfileDialog);
        addButton(p,"Cadastro e catálogo de equipamentos",()->show(3));
        addButton(p,"Biblioteca de firmware e protocolos",()->show(9));
        addButton(p,"Bancada • velocidade e corrente",()->show(11));
        addButton(p,"Ensaio virtual",()->show(2));
        addButton(p,"Log e captura de comunicação",()->show(4));
        if(!dpMonitor.history.isEmpty())addButton(p,"Exportar último registro Tuya (CSV)",()->export("ws-tuya-telemetria.csv","text/csv",dpMonitor.csv()));
        addButton(p,"Exportar diagnóstico",this::exportJson);
        addButton(p,"Permissões do aplicativo",this::openAppSettings);
        note(p,"Bluetooth conectado não significa que os parâmetros do equipamento são conhecidos.");
    }
    void deviceTab(){
        LinearLayout header=card("Dispositivo e protocolo");
        note(header,"O link Bluetooth e a identificação do protocolo são etapas diferentes.");
        addButton(header,"Identificar fabricante / firmware BLE",this::readStandardIdentity);
        identityView=text(identityText(),13,TEAL);header.addView(identityView);
        addButton(header,"Monitor KCQ — leitura FFF7",this::captureKcq);
        note(header,"Identificação padrão e captura não alteram firmware nem parâmetros.");
        if(ble.tuyaSession()){note(header,localOnline()?"Sessão local autenticada. Data Points ainda não mapeados para parâmetros de motor.":"Canal Tuya candidato: GATT NÃO significa sessão autenticada.");addButton(header,"Dados BLE locais",this::showTuyaData);}
        addButton(header,"Voltar ao monitor",()->show(1));
        LinearLayout q=card("Perfil e canal");
        protocolState=text(confirmed,15,AMBER);q.addView(protocolState);
        note(q,"JBD e Daly: selecione somente com BMS correspondente. Use o perfil e vincule o canal; não precisa escolher UUID manualmente. O modo passivo funciona com GATT desconhecido. Firmware autenticado de Xiaomi/Ninebot não usa automaticamente o perfil legado.");
        modeView=spinner(q,MODES,mode,m->{if(m!=mode){if(usb!=null||usbConnecting||selectedUsb!=null){toast("Desconecte e use o assistente de conexão USB");show(6);return;}if(hasLocalSession()){toast("Desconecte a sessão local antes de trocar o perfil.");show(6);return;}if(waiting)disconnectAll();else resetProtocol();mode=m;refresh();}});
        svcView=spinner(q,SERVICES,service,m->{if(m!=service){if(hasLocalSession()){toast("Desconecte a sessão local antes de trocar o canal.");return;}if(waiting)disconnectAll();else resetProtocol();service=m;refresh();}});
        bindButton=button("Vincular canal BLE selecionado",this::bind);q.addView(bindButton);
        queryButton=button("Consultar firmware / identificação",()->startRequest(true));q.addView(queryButton);
        pollButton=button("Iniciar leitura de telemetria",()->{if(poll){poll=false;refresh();return;}if(mode==0||mode==3||mode==4||mode>=EbikeProtocols.BAFANG||!transportReady()){toast("Vincule um perfil de leitura");return;}if(waiting)return;pollStep=0;poll=true;queryNext();refresh();});q.addView(pollButton);
        addButton(q,"Ler células JBD",()->{if(mode==BatteryProtocols.JBD&&transportReady()&&!waiting){poll=false;request(BatteryProtocols.jbdRead(4),4,-1);}else toast("Vincule JBD e aguarde");});
        batteryCellsView=text(batteryCells,12,MUTED);q.addView(batteryCellsView);
        LinearLayout eb=card("E-bike • identificação e parâmetros");
        note(eb,"Use o assistente de conexão USB. Bafang: cabo de programação UART e display desconectado. KT/JN: escuta RX apenas; CA3: cabo de registro TRS. CAN: adaptador SLCAN já configurado em escuta. A leitura não confirma autorização de ajuste.");
        addButton(eb,"Conectar equipamento do catálogo",this::chooseEbike);
        addButton(eb,"Bafang • ler identificação (51)",()->bafangRead(0x51));
        addButton(eb,"Bafang • ler configuração básica (52)",()->bafangRead(0x52));
        addButton(eb,"Bafang • ler configuração PAS (53)",()->bafangRead(0x53));
        addButton(eb,"Bafang • ler configuração acelerador (54)",()->bafangRead(0x54));
        ebikeView=text(ebikeText(),13,TEAL);eb.addView(ebikeView);profileActions(eb);
        LinearLayout g=card("Serviços GATT");
        note(g,"Listagem por UUID, leitura e inscrição explícita de notificações. Nenhum comando de motor arbitrário.");gattHintView=text(gattHints,13,TEAL);g.addView(gattHintView);
        charList=new LinearLayout(this);charList.setOrientation(LinearLayout.VERTICAL);g.addView(charList);renderChars();
        readButton=button("Ler característica",()->{if(selectedChar>=0&&selectedChar<chars.size())ble.read(chars.get(selectedChar));});g.addView(readButton);
        subButton=button("Inscrever notificações",()->{if(selectedChar>=0&&selectedChar<chars.size())ble.subscribe(chars.get(selectedChar),false);});g.addView(subButton);
        LinearLayout lab=card("Protótipo de bancada");
        note(lab,"Memória de testes do ESP32: VBEMU2 até 100 A, VBEMU1 legado até 30 A; ambos até 70 km/h. Não controla potência.");
        labStatus=text("Identificação necessária",13,AMBER);lab.addView(labStatus);
        labCurrent=draftEdit(lab,"Corrente pretendida (A, emulador até 100)","lab_A");labSpeed=draftEdit(lab,"Velocidade pretendida (km/h, emulador)","lab_kmh");
        labRead=button("Ler configuração do protótipo",()->{if(labVerified&&!waiting)scheduleLabRead("read");});lab.addView(labRead);
        labApply=button("Gravar e conferir configuração",this::applyLab);lab.addView(labApply);profileActions(lab);
    }
    void adjustTab(){
        LinearLayout p=card("VESC • limites temporários reais");
        addButton(p,"Bancada 70 km/h / 100 A",()->show(11));
        note(p,"USB direto, firmware compatível e resposta de configuração válida. O teto lido no controlador é o máximo desta sessão. Sem flash, sem comando de aceleração, sem encaminhar por CAN. A velocidade é derivada da geometria gravada na placa.");
        adjustStatus=text("",14,TEAL);p.addView(adjustStatus);
        limitsRead=button("Ler limites da placa",this::readLimits);p.addView(limitsRead);
        limitSpeed=draftEdit(p,"Limite avanço (km/h; até 70, dentro da leitura)","vesc_kmh");
        limitBattery=draftEdit(p,"Limite corrente positiva da bateria (A; até 100, dentro da leitura)","vesc_bateria_A");
        limitMotor=draftEdit(p,"Escala corrente positiva do motor (%; não A de fase)","vesc_motor_pct");
        limitsApply=button("Aplicar limites e conferir",()->confirmVesc(false));p.addView(limitsApply);
        limitsRestore=button("Restaurar limites originais desta sessão",()->confirmVesc(true));p.addView(limitsRestore);profileActions(p);
        note(p,"Aguarde telemetria sem rotação, corrente quase nula e sem falha por 1,5 s. A leitura inicial NÃO comprova que a configuração original é segura; valide as especificações da placa, bateria, motor e pneus.");
        LinearLayout m=card("Xiaomi M365 legado • estacionamento");
        m365Status=text("",14,TEAL);m.addView(m365Status);
        note(m,"Somente DRV 1.3.4 (0x0134) no M365 original e canal BLE NUS. Trava eletrônica de estacionamento, não freio de emergência; não substitui trava mecânica. O estado precisa ser lido da controladora.");
        parkingOn=button("Solicitar trava com eixo parado",()->confirmParking(true));m.addView(parkingOn);
        parkingOff=button("Solicitar destrava com eixo parado",()->confirmParking(false));m.addView(parkingOff);profileActions(m);
        LinearLayout b=card("Hiboy S2 Pro • velocidade");
        hiboyStatus=text("",14,AMBER);b.addView(hiboyStatus);
        note(b,"Experimento restrito ao S2 Pro com F1F0/F1F1. Faixa métrica 5–25 km/h. Não há leitura de retorno validada: confira no aplicativo original. Não envia senha, não contorna autenticação.");
        hiboySpeed=draftEdit(b,"Limite inteiro (km/h)","hiboy_kmh");
        hiboyApply=button("Enviar ajuste experimental",this::confirmHiboy);b.addView(hiboyApply);profileActions(b);
        note(b,"Antes de qualquer ajuste: equipamento próprio, bancada isolada e roda imobilizada/sem carga, parada física independente. Nunca bloquear em movimento.");
    }
    boolean usbDirect(){return usb!=null&&usb.connected();}
    boolean vescSupported(){return mode==2&&usbDirect()&&transportReady()&&!limitsInvalid&&VescLimits.supported(fwMajor,fwMinor);}
    boolean stationary(){return still.ready(android.os.SystemClock.elapsedRealtime());}
    boolean parkingSupported(){return mode==1&&!usbDirect()&&service==0&&transportReady()&&m365Version==0x0134;}
    void readLimits(){
        if(!vescSupported()||waiting){toast("Identifique firmware VESC compatível por USB e aguarde");return;}
        poll=false;vescStage="read";request(Protocols.vescRead(VescLimits.GET),VescLimits.GET,-1);
    }
    void confirmVesc(boolean restore){
        if(!vescSupported()||waiting||originalLimits==null||currentLimits==null||!stationary()){toast("Leia limites e aguarde imobilidade confirmada");return;}
        final VescLimits target;
        try{target=restore?originalLimits:originalLimits.restrict(number(limitSpeed),number(limitBattery),number(limitMotor));}
        catch(Exception e){toast("Valores fora dos limites lidos. Verifique os campos.");return;}
        final long epoch=controlEpoch;
        new AlertDialog.Builder(this).setTitle(restore?"Restaurar configuração inicial?":"Aplicar configuração temporária?")
            .setMessage("Confirme que esta placa é compatível, está na bancada, sem pessoa sobre o veículo, com saída do motor isolada e parada física independente. A alteração respeita o teto lido nesta sessão.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Confirmar bancada",(d,w)->{
                if(epoch!=controlEpoch||!vescSupported()||waiting||!stationary()||originalLimits==null||!target.allowedWithin(originalLimits)){toast("Estado mudou; operação recusada");return;}
                poll=false;pendingLimits=target;vescStage="preflight";request(Protocols.vescRead(VescLimits.GET),VescLimits.GET,-1);
            }).show();
    }
    void handleVescConfig(byte[] p){
        if(expected==VescLimits.SET){
            if(!vescStage.equals("ack")||p.length!=1)return;
            waiting=false;vescStage="verify";request(Protocols.vescRead(VescLimits.GET),VescLimits.GET,-1);return;
        }
        VescLimits got=VescLimits.parse(p);waiting=false;
        if(got==null){adjustment="Formato de limites desconhecido; ajuste desabilitado";currentLimits=null;originalLimits=null;pendingLimits=null;limitsInvalid=true;vescStage="";log(adjustment);return;}
        if(vescStage.equals("preflight")){
            if(!got.same(currentLimits)||!stationary()||pendingLimits==null||!pendingLimits.allowedWithin(originalLimits)){
                currentLimits=null;originalLimits=null;pendingLimits=null;limitsInvalid=true;vescStage="";adjustment="Mudança externa ou dado antigo; nenhuma escrita. Reconecte.";log(adjustment);return;
            }
            byte[] pkt=Protocols.vescConfig(pendingLimits,originalLimits);vescStage="ack";
            request(pkt,VescLimits.SET,-1);if(!waiting){pendingLimits=null;vescStage="";adjustment="Envio não iniciado";}return;
        }
        if(vescStage.equals("verify")){
            boolean ok=got.same(pendingLimits);adjustment=ok?"Parâmetros confirmados pela releitura da controladora":"Leitura divergente; nenhum sucesso presumido. Reconecte.";
            currentLimits=ok?got:null;if(!ok){originalLimits=null;limitsInvalid=true;}pendingLimits=null;log(adjustment);
        }else if(vescStage.equals("read")){
            if(originalLimits==null){originalLimits=got;currentLimits=got;adjustment="Limites originais lidos; aguarde imobilidade";}
            else if(got.same(currentLimits)){adjustment="Limites atuais conferidos";}
            else{adjustment="Configuração mudou fora desta sessão. Reconecte.";originalLimits=null;currentLimits=null;limitsInvalid=true;}
        }
        vescStage="";poll=mode==2&&currentLimits!=null;still.clear();
    }
    void confirmParking(boolean lock){
        if(!parkingSupported()||parking<0||parking==(lock?1:0)||waiting||!stationary()){toast("Identifique DRV 1.3.4, leia estado e aguarde eixo parado");return;}
        final long epoch=controlEpoch;
        new AlertDialog.Builder(this).setTitle(lock?"Trava eletrônica de estacionamento":"Liberar estacionamento")
            .setMessage("Confirme equipamento próprio, roda completamente parada, ninguém sobre o veículo e acelerador solto. Não é freio de emergência.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,w)->{
                if(epoch!=controlEpoch||!parkingSupported()||parking<0||waiting||!stationary()){toast("Estado mudou");return;}
                poll=false;if(!transmit(Protocols.m365Parking(lock))){toast("Canal ocupado; tente novamente");return;}
                parkingTarget=lock?1:0;parking=-1;waiting=true;expected=-1;requestDeadline=android.os.SystemClock.elapsedRealtime()+3000;
                h.postDelayed(new Runnable(){public void run(){
                    if(epoch!=controlEpoch||parkingTarget<0||!waiting||expected!=-1)return;
                    if(android.os.SystemClock.elapsedRealtime()>=requestDeadline)return;
                    if(transmit(Protocols.m365Read(0x20,0xb0,32))){expected=0xb0;expectedAddr=0x23;requestDeadline=android.os.SystemClock.elapsedRealtime()+3000;}
                    else h.postDelayed(this,100);
                }},250);
            }).show();
    }
    void confirmHiboy(){
        if(mode!=4||service!=3||usbDirect()||!transportReady()||waiting){toast("Vincule exclusivamente o canal Hiboy BLE");return;}
        final int speed;try{double d=number(hiboySpeed);if(d!=(int)d||d<5||d>25)throw new Exception();speed=(int)d;}catch(Exception e){toast("Use inteiro de 5 a 25 km/h");return;}
        final long epoch=controlEpoch;
        new AlertDialog.Builder(this).setTitle("Enviar ajuste experimental?")
            .setMessage("Confirme Hiboy S2 Pro identificado pela etiqueta, parado e sem carga. A faixa é limitada. O aplicativo não consegue ler a velocidade configurada de volta.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,w)->{
                if(epoch!=controlEpoch||mode!=4||service!=3||usbDirect()||!transportReady())return;
                if(transmit(Protocols.hiboyLimit(speed))){adjustment="Solicitação Hiboy "+speed+" km/h — NÃO confirmada pela placa";log(adjustment);refresh();}
                else toast("Canal ocupado ou inválido");
            }).show();
    }
    void dataTab(){
        LinearLayout p=card("Telemetria e identificação");
        fw=text("Firmware: "+firmware,15,TEAL);p.addView(fw);summary=text("Aguardando dados",13,MUTED);p.addView(summary);kpi=text("—",19,WHITE);p.addView(kpi);
        alarmText=text("",14,AMBER);p.addView(alarmText);note(p,"Valores ausentes ficam em —. Corrente da bateria e corrente do motor têm canais distintos. Dados reais não são substituídos por simulação.");
        if(mode>=EbikeProtocols.BAFANG){LinearLayout e=card("Últimos dados observados • e-bike");ebikeView=text(ebikeText(),13,TEAL);e.addView(ebikeView);profileActions(e);}
        LinearLayout c=card("Histórico da sessão");chart=new ChartView();c.addView(chart,new LinearLayout.LayoutParams(-1,dp(235)));note(c,"Tensão • azul | Corrente bateria • vermelho | Temperatura • laranja. Cada série tem escala própria indicada.");
        LinearLayout conf=card("Geometria / avisos locais");
        wheelEdit=draftEdit(conf,"Diâmetro externo da roda (pol)","roda_pol");gearEdit=draftEdit(conf,"Relação motor/roda","relacao");polesEdit=draftEdit(conf,"Pares de polos (não ímãs)","pares_polos");
        alarmAEdit=draftEdit(conf,"Aviso de corrente da bateria (A; vazio = desligado)","aviso_A");alarmTEdit=draftEdit(conf,"Aviso temperatura (°C; vazio = desligado)","aviso_C");
        addButton(conf,"Salvar parâmetros de cálculo / avisos",()->{try{double w=number(wheelEdit),g=number(gearEdit),pp=number(polesEdit);double a=optional(alarmAEdit),t=optional(alarmTEdit);if(w<=0||w>100||g<=0||g>100||pp<1||pp>100||pp!=(int)pp||(!Double.isNaN(a)&&a<=0)||(!Double.isNaN(t)&&t<=0))throw new Exception();wheel=w;gear=g;poles=(int)pp;alarmA=a;alarmT=t;toast("Salvo localmente, sem modificar equipamento");}catch(Exception e){toast("Valores inválidos");}});
        profileActions(conf);
        note(conf,"Avisos no celular não substituem proteção elétrica independente. Sem parada física de emergência, não use como proteção de uma máquina.");
        addButton(c,"Exportar CSV da sessão",this::exportCsv);addButton(c,"Exportar diagnóstico JSON",this::exportJson);
        addButton(c,"Limpar amostras",()->{samples.clear();latest=null;lastSample=0;lastAlarm="";if(chart!=null)chart.invalidate();refresh();});
    }
    void benchPlanTab(){
        LinearLayout p=card("Bancada • planejamento de limites");
        note(p,"Configure alvos de ensaio, não comandos de aceleração. Os campos são rascunhos e podem ser salvos como perfil. 70 km/h e 100 A são tetos de entrada, não capacidade certificada.");
        EditText targetSpeed=draftEdit(p,"Velocidade alvo (0–70 km/h)","ensaio_kmh");
        EditText targetA=draftEdit(p,"Corrente alvo da bateria (0–100 A)","ensaio_A");
        TextView plan=text("Informe os alvos",15,TEAL);p.addView(plan);
        Runnable review=()->{
            try{double s=number(targetSpeed),a=number(targetA);
                if(!BenchRange.valid(s,a))throw new IllegalArgumentException();
                double rpm=Protocols.rpm(s,wheel,gear);
                plan.setText("Alvos registrados: "+num(s)+" km/h • "+num(a)+" A\n"+num(rpm)+" RPM mecânico • "+num(rpm*poles)+" ERPM (estimativa com geometria do perfil)");
            }catch(Exception e){plan.setText("Informe velocidade 0–70 e corrente 0–100.");}
        };
        addButton(p,"Conferir alvos",review);review.run();profileActions(p);
        LinearLayout paths=card("Destino dos parâmetros");
        note(paths,"Simulação: sem conexão real. ESP32: somente memória do dispositivo de testes. VESC: configuração temporária em USB e somente dentro dos limites lidos. Smart Mobility: não há função de escrita documentada para estes dois campos.");
        addButton(paths,"Carregar na simulação",()->{
            try{double s=number(targetSpeed),a=number(targetA);if(!BenchRange.valid(s,a))throw new IllegalArgumentException();
                drafts.set("sim_kmh",Double.toString(s));drafts.set("sim_A",Double.toString(a));show(2);toast("Rascunho carregado. Configure o corte virtual e inicie a simulação.");
            }catch(Exception e){toast("Confira os alvos do ensaio.");}
        });
        addButton(paths,"Carregar nos ajustes VESC",()->{
            if(localOnline()){toast("O perfil Tuya conectado não oferece esses ajustes; desconecte e conecte um VESC compatível.");return;}
            try{double s=number(targetSpeed),a=number(targetA);if(!BenchRange.valid(s,a)||s<1||a<.1)throw new IllegalArgumentException();
                if(originalLimits!=null&&(s>originalLimits.maxKmh()+.00001||a>originalLimits.values[9])){toast("Alvos excedem os limites lidos no VESC.");return;}
                drafts.set("vesc_kmh",Double.toString(s));drafts.set("vesc_bateria_A",Double.toString(a));show(5);toast("Rascunho carregado; não foi enviado nenhum comando.");
            }catch(Exception e){toast("VESC requer pelo menos 1 km/h e 0,1 A.");}
        });
        addButton(paths,"Carregar no protótipo ESP32",()->{
            if(localOnline()){toast("Desconecte a sessão Tuya antes de selecionar o protótipo.");return;}
            try{double s=number(targetSpeed),a=number(targetA);if(!BenchRange.valid(s,a))throw new IllegalArgumentException();
                drafts.set("lab_kmh",Double.toString(s));drafts.set("lab_A",Double.toString(a));show(6);toast("Rascunho carregado. Identifique o emulador e leia a configuração.");
            }catch(Exception e){toast("Confira os alvos do ensaio.");}
        });
        addButton(paths,"Abrir monitoramento",()->show(1));
    }
    void simulationTab(){
        LinearLayout p=card("Dinamômetro virtual");
        note(p,"SIMULAÇÃO — os comandos desta tela nunca atravessam BLE/USB. Use para experimentar até 70 km/h, rampa, alarmes e imobilidade sem energizar motor.");
        simStatus=text("",15,TEAL);p.addView(simStatus);
        addButton(p,"Iniciar simulação (desconecta hardware)",()->new AlertDialog.Builder(this).setTitle("Iniciar sessão virtual?").setMessage("A simulação desconecta o hardware. Exporte as amostras atuais antes de iniciar: o gráfico e as amostras serão limpos.").setNegativeButton("Cancelar",null).setPositiveButton("Iniciar",(d,w)->{disconnectAll();clearSession();sim.reset();state("SIMULAÇÃO • sem conexão real");activeTransport="Simulação";firmware="SIM-2.1";}).show());
        simCurrent=draftEdit(p,"Corrente alvo virtual (0–100 A)","sim_A");simSpeed=draftEdit(p,"Velocidade alvo virtual (0–70 km/h)","sim_kmh");simCutA=draftEdit(p,"Corte virtual corrente (A)","sim_corte_A");simCutT=draftEdit(p,"Corte virtual temperatura (°C)","sim_corte_C");
        calcText=text("",13,MUTED);p.addView(calcText);
        addButton(p,"Aplicar alvos virtuais",()->simulationApply(false));addButton(p,"Rampa virtual gradual",()->simulationApply(true));
        addButton(p,"Parar rampa e zerar alvos",()->{sim.stop();refresh();});
        addButton(p,"Alternar bloqueio virtual",()->{if(!sim.toggleLock())toast("Aguarde eixo imóvel por 1,5 s, sem falha.");refresh();});
        Button e=button("Parada virtual • simular falha",()->{if(sim.running)sim.emergency();refresh();});e.setTextColor(RED);p.addView(e);
        addButton(p,"Rearmar proteção virtual",()->{if(!sim.rearm())toast("Rearme recusado: rotação, corrente ou temperatura");else lastAlarm="";refresh();});
        addButton(p,"Encerrar simulação",this::disconnectAll);profileActions(p);
        LinearLayout c=card("Curvas da simulação");chart=new ChartView();c.addView(chart,new LinearLayout.LayoutParams(-1,dp(230)));addButton(c,"Exportar CSV",this::exportCsv);
    }
    void simulationApply(boolean ramp){try{double a=number(simCurrent),s=number(simSpeed),ca=number(simCutA),ct=number(simCutT);if(!sim.set(a,s,ca,ct)){toast("Alvos inválidos, acima do corte ou simulação não iniciada");return;}if(ramp){sim.targetI=0;sim.rampGoal=a;sim.ramp=true;}else sim.ramp=false;refresh();}catch(Exception e){toast("Valores inválidos");}}
    void firmwareCatalogTab(){
        LinearLayout p=card("Biblioteca de firmware");note(p,"Referências e projetos por hardware. Não grava firmware; conexão depende do protocolo e da versão.");
        EditText search=edit(p,"Buscar firmware, placa, fabricante ou display","",false);
        LinearLayout results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);p.addView(results);
        ArrayList<String> entries=new ArrayList<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open("firmwares.tsv"),StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null)entries.add(line);}catch(IOException ex){note(p,"Biblioteca indisponível");}
        Runnable render=()->{results.removeAllViews();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);int n=0;
            for(String e:entries){String[] f=e.split("\\|",-1);if(f.length!=3||!e.toLowerCase(Locale.ROOT).contains(q))continue;n++;results.addView(text(f[0],15,WHITE));note(results,f[1]);addButton(results,"Abrir referência",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(f[2])));}catch(Exception ex){toast("Navegador indisponível");}});}
            if(n==0)note(results,"Nenhum resultado");
        };
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){render.run();}public void afterTextChanged(android.text.Editable e){}});render.run();
    }
    void profileTab(){
        LinearLayout p=card("Catálogo de famílias");
        note(p,"Pesquisa offline de equipamentos, controladoras e displays. Candidato não significa compatibilidade confirmada.");
        addButton(p,"Assistente de conexão por protocolo",this::chooseEbike);
        EditText search=edit(p,"Buscar marca, modelo, display ou protocolo","",false);
        LinearLayout results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);p.addView(results);
        ArrayList<String> catalog=new ArrayList<>();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(getAssets().open("compatibilidade.tsv"),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)catalog.add(line);}catch(IOException e){note(p,"Catálogo indisponível");}
        Runnable render=()->{String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);results.removeAllViews();int n=0;
            for(String line:catalog){if(!line.toLowerCase(Locale.ROOT).contains(q))continue;String[] fields=line.split("\\|",-1);if(fields.length!=3)continue;n++;results.addView(text(fields[0],14,WHITE));results.addView(text(fields[1]+" • "+fields[2],12,TEAL));}
            if(n==0)note(results,"Nenhum resultado. Use o explorador passivo.");
        };
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int start,int count,int after){}public void onTextChanged(CharSequence t,int start,int before,int count){render.run();}public void afterTextChanged(android.text.Editable e){}});render.run();
        LinearLayout c=card("Cadastro da oficina");EditText name=edit(c,"Marca / modelo / placa","",false),rev=edit(c,"Revisão / firmware","",false),a=edit(c,"Corrente nominal documentada (A)","",true),s=edit(c,"Velocidade nominal documentada (km/h)","",true);
        addButton(c,"Salvar ficha técnica local",()->{try{String nm=name.getText().toString().trim();if(nm.isEmpty())throw new Exception();JSONObject j=new JSONObject();j.put("nome",nm);j.put("revisao",rev.getText().toString());double aa=optional(a),ss=optional(s);if((Double.isFinite(aa)&&aa<=0)||(Double.isFinite(ss)&&ss<=0))throw new Exception();j.put("corrente_nominal_A",Double.isNaN(aa)?JSONObject.NULL:aa);j.put("velocidade_nominal_kmh",Double.isNaN(ss)?JSONObject.NULL:ss);profiles.add(j.toString());saveProfiles();show(3);}catch(Exception e){toast("Dados inválidos");}});
        for(String pstr:profiles){try{JSONObject j=new JSONObject(pstr);TextView item=text(j.getString("nome")+" • "+j.optString("revisao")+"\n"+j.optString("corrente_nominal_A","—")+" A / "+j.optString("velocidade_nominal_kmh","—")+" km/h",14,WHITE);c.addView(item);}catch(Exception ignored){}}
        note(c,"As fichas não autorizam comandos ativos, não representam limites verificados.");
        addButton(c,"Exportar fichas e diagnóstico JSON",this::exportJson);
    }
    void profileActions(LinearLayout p){
        addButton(p,"Salvar parâmetros como perfil",this::saveParameterProfileDialog);
        addButton(p,"Abrir perfis salvos",()->show(8));
    }
    JSONObject snapshotProfile(String id,String name) throws JSONException{
        JSONObject j=new JSONObject();j.put("formato","ws-patinete-perfil-v1");j.put("id",id);j.put("nome",name);j.put("salvo_em",System.currentTimeMillis());
        j.put("campos",new JSONObject(drafts.snapshot()));
        JSONObject local=new JSONObject().put("roda_pol",wheel).put("relacao",gear).put("pares_polos",poles);
        local.put("aviso_A",Double.isFinite(alarmA)?alarmA:JSONObject.NULL);local.put("aviso_C",Double.isFinite(alarmT)?alarmT:JSONObject.NULL);j.put("calculo_local_efetivo",local);
        JSONObject e=new JSONObject().put("firmware",firmware).put("transporte",activeTransport).put("modo",MODES[mode]).put("canal",SERVICES[service]).put("baud",baud).put("estado",confirmed).put("ajuste",adjustment).put("aguardando_resposta",waiting);
        e.put("identidade_sig",new JSONObject(identityFields));e.put("celulas_jbd",batteryCells);e.put("marchas_kcq",kcqGears);e.put("ebike_config_observada",new JSONObject(ebikeConfig));e.put("handoff_alvo_confirmado",handoffSelectedAddress);e.put("handoff_nome_confirmado",handoffSelectedName);e.put("endereco_ble",ble.lastAddress());e.put("trava_m365_lida",parking<0?JSONObject.NULL:parking);
        if(originalLimits!=null)e.put("vesc_original_hex",Protocols.hex(originalLimits.readback()));
        if(currentLimits!=null)e.put("vesc_atual_hex",Protocols.hex(currentLimits.readback())).put("vesc_atual_kmh",currentLimits.maxKmh()).put("vesc_atual_bateria_A",currentLimits.values[9]).put("vesc_atual_motor_pct",currentLimits.values[1]*100);
        if(labA>=0)e.put("emulador_lido_A",labA/10.0).put("emulador_lido_kmh",labS/10.0);
        if(localOnline()&&localDps!=null){e.put("tuya_dispositivo",localDeviceName).put("ble_dp_lidos",localDps);if(dpMap!=null)e.put("tuya_mapa",dpMap.normalized());}
        if(sim.running)e.put("simulacao_estado",new JSONObject().put("alvo_A",sim.targetI).put("alvo_kmh",sim.targetSpeed).put("rampa",sim.ramp).put("rampa_alvo_A",sim.rampGoal).put("corte_A",sim.limitA).put("corte_C",sim.limitT).put("trava_virtual",sim.locked).put("falha_virtual",sim.fault));
        j.put("evidencia_historica",e);return j;
    }
    JSONObject profileById(String id){for(JSONObject p:parameterProfiles)if(p.optString("id").equals(id))return p;return null;}
    void saveParameterProfileDialog(){
        if(!drafts.invalid().isEmpty()){toast("Corrija valores antes de salvar: "+String.join(", ",drafts.invalid()));return;}
        JSONObject loaded=profileById(loadedProfileId);
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Ex.: controladora 48 V — ensaio 01");if(loaded!=null)name.setText(loaded.optString("nome"));
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Salvar perfil completo").setMessage("Grava os campos das telas e, quando disponível, a última leitura da placa. Não grava na controladora.").setView(name)
            .setNegativeButton("Cancelar",null).setPositiveButton("Novo perfil",(d,w)->storeNamedProfile(name.getText().toString(),false));
        if(loaded!=null)b.setNeutralButton("Atualizar carregado",(d,w)->storeNamedProfile(name.getText().toString(),true));
        b.show();
    }
    void storeNamedProfile(String name,boolean replace){
        name=name.trim();if(name.isEmpty()||name.length()>100){toast("Informe nome de 1 a 100 caracteres");return;}
        if(!drafts.invalid().isEmpty()){toast("Campos inválidos");return;}
        JSONObject old=replace?profileById(loadedProfileId):null;
        if(old==null&&parameterProfiles.size()>=120){toast("Limite de 120 perfis; exporte e exclua um antes de criar outro");return;}
        try{
            String id=old==null?UUID.randomUUID().toString():old.optString("id");
            JSONObject next=snapshotProfile(id,name);if(next.toString().getBytes(StandardCharsets.UTF_8).length>24000){toast("Perfil contém evidência extensa demais; exporte o diagnóstico separado.");return;}int index=old==null?-1:parameterProfiles.indexOf(old);
            if(index>=0)parameterProfiles.set(index,next);else parameterProfiles.add(next);
            if(!persistParameterProfiles()){
                if(index>=0)parameterProfiles.set(index,old);else parameterProfiles.remove(next);
                toast("Não foi possível gravar o perfil");return;
            }
            loadedProfileId=id;saveDraft();toast("Perfil salvo: "+name);if(tab==8)show(8);
        }catch(Exception e){toast("Falha ao criar perfil: "+e.getMessage());}
    }
    boolean persistParameterProfiles(){
        return getPreferences(0).edit().putString("parameter_profiles_v1",new JSONArray(parameterProfiles).toString()).commit();
    }
    void loadParameterProfiles(){
        try{JSONArray arr=new JSONArray(getPreferences(0).getString("parameter_profiles_v1","[]"));
            for(int i=0;i<arr.length()&&parameterProfiles.size()<120;i++){JSONObject p=arr.optJSONObject(i);if(p!=null){try{validatedFields(p);parameterProfiles.add(p);}catch(Exception ignored){}}}
        }catch(Exception ignored){}
    }
    Map<String,String> validatedFields(JSONObject p) throws JSONException{
        if(!"ws-patinete-perfil-v1".equals(p.optString("formato")))throw new JSONException("Formato incompatível");
        String name=p.optString("nome","");if(name.trim().isEmpty()||name.length()>100)throw new JSONException("Nome inválido");
        JSONObject f=p.getJSONObject("campos");LinkedHashMap<String,String> data=new LinkedHashMap<>();
        for(Iterator<String> it=f.keys();it.hasNext();){String k=it.next();Object v=f.get(k);if(!(v instanceof String)||!ParameterDraft.valid(k,(String)v))throw new JSONException("Campo inválido: "+k);data.put(k,(String)v);}
        if(data.isEmpty())throw new JSONException("Perfil vazio");return data;
    }
    void loadParameterProfile(JSONObject p){
        try{
            if(!drafts.restore(validatedFields(p)))throw new JSONException("Perfil inválido");loadedProfileId=p.optString("id");saveDraft();
            toast("Perfil carregado nos campos. Nenhum comando enviado; confirme os limites do equipamento antes de aplicar.");
            show(8);
        }catch(Exception e){toast("Falha ao carregar: "+e.getMessage());}
    }
    void parameterProfilesTab(){
        LinearLayout h=card("Perfis de parâmetros");
        note(h,"Rascunhos válidos são guardados automaticamente. Campos inválidos não substituem o rascunho salvo. Carregar preenche os campos de ajuste, mas não altera a placa. Os estados lidos ficam como histórico, inclusive a trava de estacionamento. A geometria carregada só entra em uso quando confirmada na tela Monitor.");
        JSONObject current=profileById(loadedProfileId);note(h,current==null?"Nenhum perfil carregado":"Perfil selecionado: "+current.optString("nome"));
        addButton(h,"Salvar parâmetros atuais",this::saveParameterProfileDialog);addButton(h,"Importar perfil JSON",this::importProfile);
        addButton(h,"Exportar todos os perfis",()->{try{JSONObject j=new JSONObject().put("formato","ws-patinete-perfis-v1").put("perfis",new JSONArray(parameterProfiles));export("ws-perfis.json","application/json",j.toString(2));}catch(Exception e){toast("Falha ao exportar");}});
        addButton(h,"Limpar campos de edição (não exclui perfis)",()->new AlertDialog.Builder(this).setTitle("Restaurar campos padrão?").setMessage("Só limpa o rascunho. Não desfaz nenhum ajuste no equipamento.").setNegativeButton("Cancelar",null).setPositiveButton("Limpar",(d,w)->{drafts.reset();loadedProfileId="";saveDraft();show(8);}).show());
        if(parameterProfiles.isEmpty())note(h,"Nenhum perfil salvo.");
        for(JSONObject p:parameterProfiles){
            LinearLayout c=card(p.optString("nome"));JSONObject f=p.optJSONObject("campos");
            String date=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT).format(new Date(p.optLong("salvo_em",0)));
            note(c,date+" • "+(p.optString("id").equals(loadedProfileId)?"Selecionado":"Salvo"));
            if(f!=null)note(c,"VESC: "+display(f,"vesc_kmh")+" km/h • "+display(f,"vesc_bateria_A")+" A | Simulação: "+display(f,"sim_kmh")+" km/h • "+display(f,"sim_A")+" A | Roda "+display(f,"roda_pol")+" pol");
            addButton(c,"Carregar nos campos",()->loadParameterProfile(p));
            addButton(c,"Ver registros e parâmetros",()->{try{TextView t=text(p.toString(2),12,WHITE);t.setTextIsSelectable(true);ScrollView scroll=new ScrollView(this);scroll.addView(t);new AlertDialog.Builder(this).setTitle("Registro histórico").setView(scroll).setPositiveButton("Fechar",null).show();}catch(Exception ignored){}});
            addButton(c,"Exportar este perfil",()->{try{export("ws-perfil-"+p.optString("id").replaceAll("[^a-zA-Z0-9-]","")+".json","application/json",p.toString(2));}catch(Exception e){toast("Falha ao exportar");}});
            addButton(c,"Excluir perfil",()->new AlertDialog.Builder(this).setTitle("Excluir perfil local?").setMessage(p.optString("nome")).setNegativeButton("Cancelar",null).setPositiveButton("Excluir",(d,w)->{int i=parameterProfiles.indexOf(p);parameterProfiles.remove(p);if(!persistParameterProfiles()){parameterProfiles.add(Math.max(0,i),p);toast("Falha ao excluir");}else if(p.optString("id").equals(loadedProfileId)){loadedProfileId="";saveDraft();}show(8);}).show());
        }
    }
    String display(JSONObject p,String key){String v=p.optString(key,"");return v.isEmpty()?"—":v;}
    void importProfile(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,REQ_IMPORT_PROFILE);}catch(Exception e){toast("Seletor de arquivos indisponível");}
    }
    void readProfileImport(Uri uri){
        if(profileImporting){toast("Aguarde a importação anterior.");return;}
        profileImporting=true;toast("Lendo arquivo de perfis…");
        fileWorker.execute(()->{try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException("Arquivo indisponível");
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
            while((n=in.read(buffer))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("Arquivo excede 4 MB");out.write(buffer,0,n);}
            JSONObject root=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));h.post(()->{if(!destroyed){profileImporting=false;importProfileObject(root);}});
        }catch(Exception e){h.post(()->{profileImporting=false;if(!destroyed)toast("Importação recusada: "+e.getMessage());});}});
    }
    void importProfileObject(JSONObject root){
        try{JSONArray list;
            if("ws-patinete-perfis-v1".equals(root.optString("formato")))list=root.getJSONArray("perfis");else list=new JSONArray().put(root);
            if(list.length()==0||parameterProfiles.size()+list.length()>120)throw new JSONException("Quantidade de perfis inválida");
            ArrayList<JSONObject> imports=new ArrayList<>();
            for(int i=0;i<list.length();i++){
                JSONObject p=list.getJSONObject(i);Map<String,String> m=validatedFields(p);
                JSONObject safe=new JSONObject().put("formato","ws-patinete-perfil-v1").put("id",UUID.randomUUID().toString()).put("nome",p.optString("nome")).put("salvo_em",p.optLong("salvo_em",System.currentTimeMillis())).put("campos",new JSONObject(m)).put("importado",true);
                // Historical observations remain informational. Discard arbitrary/unbounded nested data.
                for(String k:new String[]{"calculo_local_efetivo","evidencia_historica"}){JSONObject o=p.optJSONObject(k);if(o!=null&&o.toString().length()<=16000)safe.put(k,o);}
                imports.add(safe);
            }
            parameterProfiles.addAll(imports);if(!persistParameterProfiles()){parameterProfiles.removeAll(imports);throw new IOException("Falha ao salvar");}
            toast(imports.size()+" perfil(is) importado(s); nenhum parâmetro aplicado.");show(8);
        }catch(Exception e){toast("Importação recusada: "+e.getMessage());}
    }
    void logsTab(){LinearLayout p=card("Registro de comunicação");note(p,"Horário local • eventos de transporte e bytes recebidos. Exportar para analisar novos protocolos.");logView=text("",12,WHITE);logView.setTypeface(Typeface.MONOSPACE);logView.setTextIsSelectable(true);p.addView(logView);addButton(p,"Exportar diagnóstico JSON",this::exportJson);addButton(p,"Limpar log",()->{logs.clear();refresh();});}
    void loadProfiles(){try{JSONArray j=new JSONArray(getPreferences(0).getString("profiles","[]"));for(int i=0;i<j.length();i++)profiles.add(j.getJSONObject(i).toString());}catch(Exception ignored){}}
    void saveProfiles(){JSONArray j=new JSONArray();for(String p:profiles)try{j.put(new JSONObject(p));}catch(Exception ignored){}getPreferences(0).edit().putString("profiles",j.toString()).apply();}
    String[] missingBluetoothPermissions(boolean discovery){
        ArrayList<String> p=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31){
            if(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.BLUETOOTH_CONNECT);
            if(discovery&&checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.BLUETOOTH_SCAN);
        }
        if(discovery&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            // Android 12+ requires the coarse and fine requests together.
            p.add(Manifest.permission.ACCESS_COARSE_LOCATION);p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        return p.toArray(new String[0]);
    }
    boolean locationOn(){
        try{LocationManager m=(LocationManager)getSystemService(LOCATION_SERVICE);
            if(Build.VERSION.SDK_INT>=28)return m!=null&&m.isLocationEnabled();
            return Settings.Secure.getInt(getContentResolver(),Settings.Secure.LOCATION_MODE,0)!=0;
        }catch(RuntimeException e){return false;}
    }
    void withBluetooth(boolean discovery,Runnable action){
        if(pendingBluetoothAction!=null){toast("Aguarde a autorização anterior");return;}
        if(!ble.bluetoothAvailable()){searchMessage="Este aparelho não possui adaptador Bluetooth";state(searchMessage);return;}
        pendingBluetoothAction=action;pendingDiscovery=discovery;
        String[] missing=missingBluetoothPermissions(discovery);
        if(missing.length>0){
            searchMessage="Autorize dispositivos próximos e, para pesquisa ampla, localização precisa. O app não lê coordenadas.";
            state(searchMessage);log("Permissões solicitadas: "+Arrays.toString(missing));
            try{requestPermissions(missing,REQ_BLUETOOTH_PERMS);}catch(RuntimeException e){pendingBluetoothAction=null;searchMessage="Falha ao abrir permissões: "+e.getMessage();state(searchMessage);}
            return;
        }
        continueBluetooth();
    }
    void continueBluetooth(){
        if(pendingBluetoothAction==null)return;
        if(missingBluetoothPermissions(pendingDiscovery).length>0){pendingBluetoothAction=null;searchMessage="Permissões insuficientes. Abra Outros meios > Permissões do aplicativo.";state(searchMessage);log(connection);return;}
        if(!ble.bluetoothOn()){
            try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),REQ_ENABLE_BT);searchMessage="Aguardando ativar Bluetooth";state(searchMessage);}
            catch(RuntimeException e){pendingBluetoothAction=null;searchMessage="Ative Bluetooth nas configurações";state(searchMessage);}
            return;
        }
        if(pendingDiscovery&&!locationOn()){
            new AlertDialog.Builder(this).setTitle("Ative o serviço de localização")
                .setMessage("A busca ampla pode ser bloqueada pelo Android quando a localização está desligada. O app não lê coordenadas.")
                .setNegativeButton("Cancelar",(d,w)->{pendingBluetoothAction=null;searchMessage="Busca cancelada: localização desligada";state(searchMessage);})
                .setOnCancelListener(d->{pendingBluetoothAction=null;searchMessage="Busca cancelada";state(searchMessage);})
                .setPositiveButton("Abrir configurações",(d,w)->{try{startActivityForResult(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),REQ_LOCATION);}catch(RuntimeException e){pendingBluetoothAction=null;searchMessage="Ative localização nas configurações";state(searchMessage);}}).show();
            return;
        }
        Runnable r=pendingBluetoothAction;pendingBluetoothAction=null;r.run();
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] g){
        super.onRequestPermissionsResult(req,p,g);
        if(req==REQ_BLUETOOTH_PERMS){if(missingBluetoothPermissions(pendingDiscovery).length==0)continueBluetooth();
            else{pendingBluetoothAction=null;searchMessage="Permissão negada ou localização aproximada. Abra Outros meios > Permissões.";state(searchMessage);log(connection);}
            refresh();
        }
    }
    boolean searching(){return searchFlow!=null&&searchFlow.running();}
    boolean linkConnected(){return localOnline()||ble!=null&&ble.hasConnection()||classic!=null&&classic.connected()||usb!=null&&usb.connected();}
    void primarySearch(){
        buttonPresses++;log("UI: toque Buscar equipamentos #"+buttonPresses);
        if(searching()){searchFlow.stop();refresh();return;}
        if(pendingBluetoothAction!=null){toast("Responda à autorização exibida pelo Android");return;}
        if(pickerActive){toast("Aguarde a escolha no Android");return;}
        startSearch(null);
    }
    void startSearch(SearchFlow.Stage single){startSearch(single,false);}
    void startSearch(SearchFlow.Stage single,boolean extendedWait){
        if(searching()||pickerActive||localConnecting){toast("Pare a busca ou conexão atual primeiro");return;}
        if(waiting){toast("Aguarde a resposta ou desconecte antes de buscar");return;}
        if(linkConnected()){
            new AlertDialog.Builder(this).setTitle("Iniciar nova busca?").setMessage("A conexão atual será encerrada.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(d,w)->beginSearch(single,extendedWait)).show();
            return;
        }
        beginSearch(single,extendedWait);
    }
    void beginSearch(SearchFlow.Stage single,boolean extendedWait){
        searchMessage="Preparando busca e verificando permissões…";state(searchMessage);refresh();
        withBluetooth(true,()->{
            disconnectAll();deviceFilter="";if(deviceSearch!=null)deviceSearch.setText("");
            ble.clearInventory();activeTransport="Busca Bluetooth";longBleSearch=extendedWait;
            if(single==null)searchFlow.start(ble.supportsExtended());else searchFlow.single(single);
            refresh();
        });
    }
    void openAppSettings(){try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(RuntimeException e){toast("Abra configurações do aplicativo");}}
    void otherMethods(){
        String[] options={"Buscar pelo seletor Bluetooth do Android","Buscar só BLE padrão","Buscar só BLE estendido","Buscar só Bluetooth clássico","Dispositivos pareados / GATT ativos","Conectar por endereço conhecido","USB serial (OTG)","Permissões do aplicativo","Exportar diagnóstico","Tuya: busca BLE prolongada e reconexão","Reconectar dispositivo associado ao WS","Busca avançada Tuya (filtros + Android)","Buscar pelo endereço do equipamento","Buscar por serviços de protocolos conhecidos"};
        new AlertDialog.Builder(this).setTitle("Outros meios de conexão").setItems(options,(d,i)->{
            switch(i){
                case 0:systemPicker();break;
                case 1:startSearch(SearchFlow.Stage.BLE);break;
                case 2:if(ble.supportsExtended())startSearch(SearchFlow.Stage.EXTENDED);else toast("BLE estendido não suportado pelo telefone");break;
                case 3:startSearch(SearchFlow.Stage.CLASSIC);break;
                case 4:withBluetooth(false,()->{disconnectAll();ble.listPaired();searchMessage=ble.scanDetail();refresh();});break;
                case 5:directDialog();break;
                case 6:chooseUsb();break;
                case 7:openAppSettings();break;
                case 8:exportJson();break;
                case 9:tuyaOptions();break;
                case 10:withBluetooth(false,this::associatedDevices);break;
                case 11:startFocusedSearch("");break;
                case 12:focusedAddressDialog();break;
                case 13:startSearch(SearchFlow.Stage.CONTROLLERS);break;
            }
        }).show();
    }
    void focusedAddressDialog(){
        EditText mac=new EditText(this);mac.setSingleLine(true);mac.setHint("AA:BB:CC:DD:EE:FF");mac.setText(getPreferences(0).getString("ultimo_android",""));
        new AlertDialog.Builder(this).setTitle("Busca pelo endereço do seu equipamento").setMessage("Informe o endereço fornecido pelo Android ou scanner, sem adivinhar. A busca verifica se esse endereço está anunciando. Endereços aleatórios podem mudar.").setView(mac)
            .setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(d,w)->{String address=mac.getText().toString().trim().toUpperCase(Locale.ROOT);if(PickerFlow.valid(address))startFocusedSearch(address);else toast("Endereço inválido");}).show();
    }
    void startFocusedSearch(String address){
        if(searching()||pickerActive||localConnecting||ble.connecting()||waiting){toast("Pare busca ou conexão atual primeiro.");return;}
        Runnable go=()->withBluetooth(true,()->{
            disconnectAll();deviceFilter="";if(deviceSearch!=null)deviceSearch.setText("");ble.clearInventory();activeTransport="Busca Bluetooth";focusedAddress=address;
            if(address.isEmpty())searchFlow.targeted(ble.supportsExtended());else searchFlow.single(SearchFlow.Stage.ADDRESS);
        });
        if(linkConnected())new AlertDialog.Builder(this).setTitle("Encerrar a conexão atual?").setMessage("Iniciar busca não transmite comandos de motor.").setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(d,w)->go.run()).show();else go.run();
    }
    void tuyaOptions(){
        String[] opts={"Busca avançada Tuya (filtros + Android)","Buscar BLE por 2 minutos (sem filtro)","Reconectar último endereço BLE (diagnóstico)","Dados locais da sessão atual","Exportar diagnóstico"};
        new AlertDialog.Builder(this).setTitle("Conexão BLE local • sem nuvem").setItems(opts,(d,i)->{
            if(i==0)startFocusedSearch("");else if(i==1)startSearch(SearchFlow.Stage.BLE,true);else if(i==2)reconnectLast();else if(i==3)showTuyaData();else exportJson();
        }).show();
    }
    void clearLocal(){
        if(v4Session!=null){v4Evidence=v4Session.evidence();if(v4Session.online())v4Status="Sessão autenticada anteriormente; link encerrado.";else if(v4Session.stage!=TuyaV4Session.Stage.FAILED)v4Status="Link encerrado durante "+v4Session.stage+"; autenticação não confirmada.";v4Session.close();}
        else if(v4Credentials!=null&&localConnecting)v4Status="Link encerrado antes da autenticação FD50.";
        v4Session=null;v4Credentials=null;v4SecurityV2=false;
        localEpoch++;if(localSession!=null)localSession.close();localSession=null;localTarget=null;localCredentials=null;
        localConnecting=false;localNewPair=false;localDps=new JSONObject();localDeviceName="";dpAuto=false;dpMap=null;dpMapKey="";
    }
    void showTuyaData(){
        if(!localOnline()){toast("Sessão local ainda não autenticada. Busque o equipamento e escolha conexão local.");return;}
        show(1);
    }
    void offerV4(){
        String address=ble.lastAddress();
        if(!BluetoothAdapter.checkBluetoothAddress(address))address=getPreferences(0).getString("ultimo_ble","");
        if(!BluetoothAdapter.checkBluetoothAddress(address)){toast("Selecione primeiro seu equipamento na busca.");return;}
        offerV4(address);
    }
    void offerV4(String address){
        if(localConnecting||ble.connecting()||pickerActive||usbConnecting||classic.connecting()){toast("Aguarde a conexão ou cancele a tentativa atual.");return;}
        if(localOnline()){showTuyaData();return;}
        if(searching())searchFlow.stop();
        try{
            TuyaV4Protocol.Credentials saved=v4Vault.load(address);
            if(saved!=null){
                BleLink.Device selected=ble.diagnosticTarget(address);
                if(selected!=null&&selected.fd50Security>=0&&(selected.fd50Security&8)!=0&&!saved.hasSecKey()){
                    toast("O perfil anterior não contém a chave Security V2. Importe o novo JSON.");
                    v4CredentialDialog(address);return;
                }
                new AlertDialog.Builder(this).setTitle("Perfil FD50 salvo")
                    .setMessage("Equipamento "+address+"\n"+(saved.hasSecKey()?"SecKey salva • compatível com Security V2":"Perfil antigo • chave clássica")+"\nO WS não altera o vínculo.")
                    .setPositiveButton("Conectar",(d,w)->withBluetooth(false,()->beginV4(address,saved)))
                    .setNeutralButton("Gerenciar",(d,w)->new AlertDialog.Builder(this).setTitle("Perfil FD50")
                        .setItems(new String[]{"Substituir credenciais","Apagar credenciais deste telefone"},(a,i)->{
                            if(i==0)v4CredentialDialog(address);else if(v4Vault.remove(address))toast("Credenciais apagadas apenas do WS; vínculo físico intacto.");else toast("Não foi possível apagar.");
                        }).setNegativeButton("Cancelar",null).show())
                    .setNegativeButton("Cancelar",null).show();return;
            }
        }catch(Exception e){toast("Perfil protegido indisponível. Você pode substituí-lo.");}
        v4CredentialDialog(address);
    }
    void v4CredentialDialog(String address){
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),dp(8));
        note(form,"FD50 • "+address+"\nImporte o JSON com local_key e sec_key. O WS escolhe a segurança conforme o anúncio do dispositivo. Não é a senha da conta Tuya.");
        EditText uuid=edit(form,"UUID de fábrica (16 caracteres)","",false);
        EditText key=edit(form,"local_key (16 caracteres)","",false);
        key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setSaveEnabled(false);uuid.setSaveEnabled(false);
        EditText sec=edit(form,"sec_key (16 caracteres; opcional no clássico)","",false);
        sec.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        sec.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);sec.setSaveEnabled(false);
        EditText id=edit(form,"ID virtual do dispositivo","",false);id.setSaveEnabled(false);
        note(form,"O perfil de autenticação fica protegido pelo Android Keystore, separado das exportações de ajustes. Não há reset, desbloqueio de vínculo ou escrita de comandos de motor.");
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Autenticar Tuya FD50").setView(scroll)
            .setNegativeButton("Cancelar",null).setNeutralButton("Importar JSON",(d,w)->pickV4Import(address))
            .setPositiveButton("Salvar e conectar",null).create();
        dlg.show();dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                TuyaV4Protocol.Credentials c=new TuyaV4Protocol.Credentials(uuid.getText().toString().trim(),key.getText().toString(),id.getText().toString().trim(),sec.getText().toString());
                if(!v4Vault.save(address,c)){toast("Não foi possível proteger o perfil. Nenhuma tentativa enviada.");return;}
                key.setText("");sec.setText("");dlg.dismiss();withBluetooth(false,()->beginV4(address,c));
            }catch(IllegalArgumentException e){toast(e.getMessage());}
        });
    }
    void pickV4Import(String address){
        if(importV4Address!=null){toast("Conclua a importação anterior.");return;}
        importV4Address=address;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,REQ_IMPORT_V4);}catch(Exception e){importV4Address=null;toast("Seletor de arquivos indisponível.");}
    }
    static TuyaV4Protocol.Credentials v4ImportParse(String raw,String address)throws JSONException{
        Object root=new JSONTokener(raw).nextValue();
        JSONArray list=null;JSONObject chosen=null;
        if(root instanceof JSONArray)list=(JSONArray)root;
        else if(root instanceof JSONObject){
            JSONObject o=(JSONObject)root;
            if(o.optJSONArray("devices")!=null)list=o.optJSONArray("devices");
            else if(o.optJSONArray("result")!=null)list=o.optJSONArray("result");
            else if(o.optJSONObject("result")!=null)chosen=o.optJSONObject("result");
            else chosen=o;
        }else throw new IllegalArgumentException();
        if(list!=null){
            for(int i=0;i<list.length();i++){
                JSONObject o=list.optJSONObject(i);if(o==null)continue;
                String mac=o.optString("mac",o.optString("address",""));
                if(address.equalsIgnoreCase(mac)){if(chosen!=null)throw new IllegalArgumentException();chosen=o;}
            }
            if(chosen==null&&list.length()==1)chosen=list.optJSONObject(0);
        }
        if(chosen==null)throw new IllegalArgumentException();
        String mac=chosen.optString("mac",chosen.optString("address",""));
        if(!mac.isEmpty()&&!address.equalsIgnoreCase(mac))throw new IllegalArgumentException();
        return new TuyaV4Protocol.Credentials(chosen.getString("uuid"),chosen.has("local_key")?chosen.getString("local_key"):chosen.getString("key"),chosen.has("device_id")?chosen.getString("device_id"):chosen.getString("id"),chosen.optString("sec_key",chosen.optString("secKey",null)));
    }
    void readV4Import(Uri uri,String address){
        fileWorker.execute(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException();
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>1048576)throw new IOException();out.write(b,0,n);}
                TuyaV4Protocol.Credentials c=v4ImportParse(new String(out.toByteArray(),StandardCharsets.UTF_8),address);
                h.post(()->{if(destroyed||isFinishing())return;
                    new AlertDialog.Builder(this).setTitle("Confirmar perfil FD50")
                        .setMessage("Perfil válido • "+(c.hasSecKey()?"SecKey incluída (Security V2)":"sem SecKey (clássico)")+"\nConfirme que pertence ao seu equipamento "+address+". As chaves ficam apenas neste telefone, protegidas pelo Android Keystore.")
                        .setNegativeButton("Cancelar",null).setPositiveButton("Salvar e conectar",(d,w)->{
                            if(!v4Vault.save(address,c)){toast("Falha ao proteger perfil; tentativa cancelada.");return;}withBluetooth(false,()->beginV4(address,c));
                        }).show();
                });
            }catch(Exception e){h.post(()->{if(!destroyed)toast("JSON não aceito: UUID, local_key e ID virtual obrigatórios; sec_key se Security V2; em uma lista, MAC correspondente. Não envie esse arquivo pelo chat.");});}
        });
    }
    void beginV4(String address,TuyaV4Protocol.Credentials c){
        if(destroyed||!foreground||pickerActive||localConnecting||ble.connecting()||usbConnecting||classic.connecting()){toast("Encerre a outra tentativa e tente novamente.");return;}
        if(searching())searchFlow.stop();
        BleLink.Device dev=ble.diagnosticTarget(address);
        if(dev==null||!dev.canBle()){toast("Endereço BLE indisponível; faça nova busca.");return;}
        boolean selectedV2;
        try{selectedV2=TuyaV4Protocol.selectV2(dev.fd50Security,c);}
        catch(IllegalArgumentException e){toast(e.getMessage());v4CredentialDialog(address);return;}
        boolean reuse=ble.sameActiveTarget(address)&&ble.hasConnection()&&!hasLocalSession()&&!waiting&&!poll&&mode==0;
        if(!reuse)connectDevice(dev,false,false);
        v4SecurityV2=selectedV2;v4Credentials=c;localConnecting=true;localDeviceName=dev.name;localDps=new JSONObject();dpMonitor.clear();dpChartId=-1;
        v4Address=address;v4Evidence="Nenhum pacote de aplicação enviado.";v4Status="Aguardando serviços FD50 • "+(v4SecurityV2?"Security V2":"clássico")+".";
        confirmed=v4Status;searchMessage=v4Status;
        if(foreground)show(10);
        if(reuse)startV4Channel();
        refresh();
    }
    void startV4Channel(){
        if(v4Credentials==null||v4Session!=null||!localConnecting)return;
        final long epoch=localEpoch;
        v4Session=new TuyaV4Session(new TuyaV4Session.Port(){
            public boolean send(List<byte[]> chunks){return epoch==localEpoch&&ble.localSend(chunks);}
            public boolean allowSetting(){return epoch==localEpoch&&foreground&&tab==5&&dpMap!=null&&localOnline()&&ble.hasConnection();}
            public void later(Runnable action,long ms){h.postDelayed(()->{if(epoch==localEpoch&&!destroyed)action.run();},ms);}
            public void state(String message){if(epoch==localEpoch){v4Status=message;confirmed=message;searchMessage=message;log(message);refresh();}}
            public void points(List<TuyaLocalProtocol.Point> points){
                if(epoch!=localEpoch)return;
                dpPoints(points);
                for(TuyaLocalProtocol.Point p:points)try{localDps.put(Integer.toString(p.id),new JSONObject().put("tipo",p.type).put("valor",p.value).put("recebido_ms",System.currentTimeMillis()));}catch(JSONException ignored){}
                if(!v4Session.writing()&&!v4Session.preparing())state("FD50 autenticado • "+localDps.length()+" Data Points lidos.");else refresh();
                if(foreground&&tab==10&&dpMonitor.history.size()==points.size())show(1);
            }
            public void authenticated(String fw){if(epoch==localEpoch){localConnecting=false;activeTransport="BLE local FD50 "+(v4SecurityV2?"Security V2":"clássico");firmware=fw;loadDpMap();state("FD50: sessão autenticada, vínculo existente confirmado.");}}
            public void failed(String message){if(epoch==localEpoch){v4Status=message;v4Evidence=v4Session==null?v4Evidence:v4Session.evidence();localFail(message);}}
        },v4Credentials,v4SecurityV2);
        if(!ble.bindLocalTuyaV4()){v4Session.fail("FD50: canal exato Write/Notify/CCCD ausente ou ocupado. Nenhuma credencial enviada.");return;}
        h.postDelayed(()->{if(epoch==localEpoch&&localConnecting&&v4Session!=null&&v4Session.stage==TuyaV4Session.Stage.IDLE){v4Session.fail("FD50: inscrição de notificações não confirmada.");}},12000);
    }
    void offerLocal(BleLink.Device dev){
        TuyaLocalProtocol.Identity id=dev.localIdentity;
        if(id==null||id.version!=3){toast("Este anúncio não comprova protocolo local A201 v3. Use diagnóstico BLE.");return;}
        if(SystemClock.elapsedRealtime()-dev.identitySeen>30000){toast("Anúncio antigo. Faça nova busca antes de conectar localmente.");return;}
        if(localConnecting){toast("Aguarde uma conexão ou desconecte.");return;}
        try{
            TuyaLocalProtocol.Credentials saved=localVault.load(id);
            if(saved!=null&&saved.attempted){withBluetooth(false,()->beginLocal(dev,saved,false));return;}
            if(id.bound){new AlertDialog.Builder(this).setTitle("Equipamento já vinculado").setMessage("Este dispositivo usa uma chave de outro vínculo. O WS não tem essa chave. Sem remover vínculos ou extrair credenciais, não pode autenticar. Use a conexão de diagnóstico ou o modo de pareamento autorizado pelo fabricante, se disponível.").setPositiveButton("OK",null).show();return;}
            new AlertDialog.Builder(this).setTitle("Parear com WS Patinete")
                .setMessage("Confirme que este é o seu equipamento, imobilizado e no modo de pareamento indicado pelo fabricante. O protocolo legado permite criar uma chave local sem conta. O vínculo será gravado no dispositivo; não use em local público. Não há reset, remoção de vínculo existente nem comando de motor.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Parear localmente",(d,w)->withBluetooth(false,()->{
                    if(SystemClock.elapsedRealtime()-dev.identitySeen>30000){toast("Anúncio expirou. Faça nova busca.");return;}
                    TuyaLocalProtocol.Credentials c=saved==null?TuyaLocalProtocol.Credentials.fresh(id):saved;
                    if(!localVault.save(c)){toast("Não foi possível guardar chave local; pareamento cancelado.");return;}
                    beginLocal(dev,c,true);
                })).show();
        }catch(Exception e){toast("Não foi possível recuperar a chave protegida. Nenhum vínculo foi alterado.");}
    }
    void beginLocal(BleLink.Device dev,TuyaLocalProtocol.Credentials c,boolean newPair){
        if(newPair&&(dev.localIdentity==null||dev.localIdentity.bound||!c.matches(dev.localIdentity)||SystemClock.elapsedRealtime()-dev.identitySeen>30000)){toast("Pareamento recusado: identidade vinculada/antiga.");return;}
        connectDevice(dev,false,false);
        // connectDevice clears the previous session synchronously, before asynchronous GATT discovery.
        localTarget=dev;localCredentials=c;localNewPair=newPair;localConnecting=true;localDeviceName=dev.name;localDps=new JSONObject();dpMonitor.clear();dpChartId=-1;
        searchMessage="Conectando localmente a "+dev.name;refresh();
    }
    void startLocalChannel(){
        final BleLink.Device dev=localTarget;final TuyaLocalProtocol.Credentials c=localCredentials;final boolean newPair=localNewPair;
        if(dev==null||c==null||localSession!=null)return;
        if(newPair&&(!foreground||SystemClock.elapsedRealtime()-dev.identitySeen>30000)){localFail("Pareamento expirou. Faça nova busca com o dispositivo em modo de pareamento.");return;}
        final long epoch=localEpoch;
        localSession=new TuyaLocalSession(new TuyaLocalSession.Port(){
            public boolean send(List<byte[]> chunks){return epoch==localEpoch&&ble.localSend(chunks);}
            public void later(Runnable action,long ms){h.postDelayed(()->{if(epoch==localEpoch&&!destroyed)action.run();},ms);}
            public boolean save(TuyaLocalProtocol.Credentials x){return epoch==localEpoch&&localVault.save(x);}
            public void reconnect(){
                if(epoch!=localEpoch||destroyed)return;
                try{TuyaLocalProtocol.Credentials saved=localVault.load(dev.localIdentity);if(saved==null||!saved.attempted){localFail("Chave local não encontrada.");return;}
                    beginLocal(dev,saved,false);
                }catch(Exception e){localFail("Falha na recuperação da chave para verificação.");}
            }
            public void state(String message){if(epoch==localEpoch){confirmed=message;searchMessage=message;log(message);refresh();}}
            public void points(List<TuyaLocalProtocol.Point> points){
                if(epoch!=localEpoch)return;
                dpPoints(points);
                for(TuyaLocalProtocol.Point p:points)try{localDps.put(Integer.toString(p.id),new JSONObject().put("tipo",p.type).put("valor",p.value).put("recebido_ms",System.currentTimeMillis()));}catch(JSONException ignored){}
                confirmed="Sessão local autenticada • "+localDps.length()+" Data Points lidos";searchMessage=confirmed;refresh();
            }
            public void authenticated(String fw){if(epoch==localEpoch){localConnecting=false;activeTransport="BLE local v3";firmware=fw;confirmed="Sessão BLE local autenticada";searchMessage=confirmed;log(confirmed);refresh();if(foreground)showTuyaData();}}
            public void failed(String message){if(epoch==localEpoch)localFail(message);}
        },c);
        if(!ble.bindLocalTuya()){localFail("Canal A201/2B10/2B11 não encontrado ou não está disponível. Sem tentativa de autenticar outro protocolo.");return;}
        h.postDelayed(()->{if(epoch==localEpoch&&localConnecting&&localSession!=null&&localSession.stage==TuyaLocalSession.Stage.IDLE)localFail("Inscrição de notificações não confirmada.");},12000);
    }
    void localFail(String message){
        boolean fd50=v4Credentials!=null||v4Session!=null;
        disconnectAll();if(fd50)v4Status=message;confirmed="Conexão local não confirmada";searchMessage=message;state(message);log(message);toast(message);
    }
    String handoffText(){
        HandoffService.Status s=HandoffService.status();
        if(handoffStarting&&!s.active)return "Preparando observação Bluetooth…";
        int released=HandoffTracker.released(s.candidates).size();
        int active=s.candidates.size()-released;
        if(s.active){
            long left=Math.max(0,(HandoffTracker.WINDOW_MS-(SystemClock.elapsedRealtime()-s.start)+999)/1000);
            return "Observando GATT • "+left+" s • "+released+" liberado(s), "+active+" conectado(s). "+(s.initialized?"Abra o Tuya, conecte e desconecte; volte ao WS.":"Aguarde a referência inicial.");
        }
        if(!s.candidates.isEmpty())return s.detail+" • "+released+" candidato(s) liberado(s). Toque para ver."+(s.overflow?" Limite de candidatos atingido.":"");
        if(s.finished>0)return s.detail+" • nenhum novo GATT observado.";
        return "";
    }
    void handoffMenu(){
        if(handoffDialogOpen||handoffStarting)return;
        HandoffService.Status s=HandoffService.status();
        if(s.active||!s.candidates.isEmpty()){showHandoffResults();return;}
        offerHandoffStart();
    }
    void offerHandoffStart(){
        if(handoffDialogOpen)return;
        String saved=getPreferences(0).getString("handoff_address","");
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Reconectar após usar o Tuya")
            .setMessage("1. Inicie a observação antes de conectar no Tuya.\n2. Abra o Tuya e conecte somente seu patinete por alguns segundos.\n3. Desconecte no Tuya, volte ao WS.\n4. Na primeira vez confirme o aparelho. Nas próximas, se for o único candidato e o mesmo endereço já conectado com sucesso pelo WS, a reconexão será automática.\n\nO WS observa as conexões BLE GATT do Android por até 4 min, não o histórico privado do Tuya. Não há acesso à conta, senha ou chave de vínculo. O serviço encerra ao confirmar ou cancelar. Uma conexão BLE não equivale a sessão Tuya autenticada. A conexão atual do WS será encerrada.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Iniciar observação",(d,w)->startHandoff());
        if(BluetoothAdapter.checkBluetoothAddress(saved))b.setNeutralButton("Último salvo",(d,w)->h.post(this::confirmSavedHandoff));
        showHandoffDialog(b);
    }
    void showHandoffDialog(AlertDialog.Builder b){
        if(destroyed||!foreground||handoffDialogOpen)return;
        handoffDialogOpen=true;
        AlertDialog d=b.create();d.setOnDismissListener(x->handoffDialogOpen=false);d.show();
    }
    void startHandoff(){
        if(handoffStarting||HandoffService.status().active)return;
        if(!foreground){toast("Volte à tela do WS para iniciar.");return;}
        withBluetooth(false,()->whenHandoffForeground(this::startHandoffAuthorized));
    }
    void whenHandoffForeground(Runnable action){
        if(destroyed)return;
        if(!foreground){handoffResumeAction=action;return;}action.run();
    }
    void chooseActiveGatt(){
        if(handoffStarting||HandoffService.status().active||searching()||pickerActive||linkConnected()||ble.connecting()||usbConnecting||classic.connecting()){toast("Encerre a conexão ou busca do WS primeiro.");return;}
        withBluetooth(false,()->whenHandoffForeground(()->{
            try{
                android.bluetooth.BluetoothManager manager=(android.bluetooth.BluetoothManager)getSystemService(BLUETOOTH_SERVICE);
                if(manager==null){toast("Bluetooth indisponível");return;}
                List<android.bluetooth.BluetoothDevice> active=manager.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT);
                if(active==null||active.isEmpty()){new AlertDialog.Builder(this).setTitle("Nenhum GATT ativo").setMessage("Conecte o patinete no Tuya, volte ao WS sem desconectar e tente novamente. Se o Tuya fechar o link ao sair, use a opção Reconectar após usar o Tuya.").setPositiveButton("OK",null).show();return;}
                ArrayList<String> names=new ArrayList<>(),addresses=new ArrayList<>();
                for(android.bluetooth.BluetoothDevice d:active){String a=d.getAddress();if(a==null||!BluetoothAdapter.checkBluetoothAddress(a))continue;String name=d.getName();names.add((name==null?"Sem nome":name)+" • "+a);addresses.add(a);}
                if(addresses.isEmpty()){toast("Nenhum endereço GATT disponível");return;}
                new AlertDialog.Builder(this).setTitle("Escolha seu equipamento já conectado").setItems(names.toArray(new String[0]),(d,n)->new AlertDialog.Builder(this).setTitle("Observar este endereço?").setMessage(names.get(n)+"\n\nO Android não informa qual app possui a conexão. Confirme seu equipamento, desconecte-o no Tuya e volte ao WS. Não serão enviados comandos de motor.").setNegativeButton("Cancelar",null).setPositiveButton("Observar",(x,y)->startHandoffAuthorized(addresses.get(n))).show()).setNegativeButton("Cancelar",null).show();
            }catch(RuntimeException e){toast("Não foi possível listar GATT: "+e.getMessage());}
        }));
    }
    void startHandoffAuthorized(){startHandoffAuthorized("");}
    void startHandoffAuthorized(String address){
        if(destroyed||!foreground||handoffStarting||HandoffService.status().active)return;
        disconnectAll();show(0);
        handoffAway=false;handoffReturnUntil=0;handoffStarting=true;
        try{
            startForegroundService(new Intent(this,HandoffService.class).setAction(HandoffService.START).putExtra(HandoffService.SELECTED_ADDRESS,address));
            searchMessage=address.isEmpty()?"Aguarde o aviso Observando GATT e então abra o Tuya.":"Aguarde a observação iniciar, desconecte no Tuya e volte ao WS.";
            state(searchMessage);log("Observação assistida iniciada pelo usuário");
        }catch(RuntimeException e){handoffStarting=false;toast("Android recusou observação: "+e.getMessage());}
        h.postDelayed(()->{handoffStarting=false;refresh();},2000);
        refresh();
    }
    void stopHandoff(){
        if(HandoffService.status().active||handoffStarting){
            stopService(new Intent(this,HandoffService.class));
            handoffStarting=false;
        }
        handoffAway=false;handoffReturnUntil=0;handoffResumeAction=null;
    }
    void maybeOfferHandoff(){
        if(!foreground||destroyed||handoffReturnUntil==0)return;
        if(SystemClock.elapsedRealtime()>handoffReturnUntil){handoffReturnUntil=0;return;}
        if(handoffDialogOpen||pendingBluetoothAction!=null||pickerActive||linkConnected()||ble.connecting()||searching())return;
        HandoffService.Status hs=HandoffService.status();
        List<HandoffTracker.Candidate> released=HandoffTracker.released(hs.candidates);
        if(!released.isEmpty()){
            handoffReturnUntil=0;
            String saved=getPreferences(0).getString("handoff_success_address","");
            HandoffTracker.Candidate automatic=HandoffTracker.automaticCandidate(hs.candidates,hs.overflow,saved);
            if(automatic!=null){
                HandoffTracker.Candidate c=automatic;
                log("Reconexão automática do endereço GATT confirmado anteriormente: "+c.address);
                withBluetooth(false,()->whenHandoffForeground(()->connectHandoff(c.address,c.name,true)));return;
            }
            showHandoffResults();
        }
    }
    void showHandoffResults(){
        HandoffService.Status s=HandoffService.status();
        if(s.candidates.isEmpty()){
            if(!s.active){offerHandoffStart();return;}
            showHandoffDialog(new AlertDialog.Builder(this).setTitle("Aguardando conexão no Tuya")
                .setMessage(handoffText()+"\n\nSe o Tuya já estava conectado antes de iniciar, desconecte e conecte novamente. Se ele controlar o aparelho por Wi-Fi ou outra passagem, não haverá um GATT novo para localizar.")
                .setNegativeButton("Continuar observando",null).setPositiveButton("Encerrar",(d,w)->{stopHandoff();refresh();}));
            return;
        }
        // Current snapshot is advisory; re-check active GATT state before attempting.
        List<HandoffTracker.Candidate> cs=new ArrayList<>(s.candidates);
        String[] labels=new String[cs.size()];
        for(int i=0;i<cs.size();i++){HandoffTracker.Candidate c=cs.get(i);labels[i]=c.name+" • "+c.address+"\n"+(c.connected?"Ainda conectado — aguarde desconectar":"Desconectado durante a observação");}
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Possível último dispositivo do Tuya")
            .setItems(labels,(d,i)->{
                HandoffTracker.Candidate c=cs.get(i);
                if(c.connected){toast("Desconecte esse aparelho no Tuya e volte ao WS.");return;}
                // The list row is the user's explicit confirmation of the target address.
                withBluetooth(false,()->whenHandoffForeground(()->connectHandoff(c.address,c.name,true)));
            })
            .setNegativeButton("Voltar",null);
        if(s.active)b.setNeutralButton("Encerrar observação",(d,w)->{stopHandoff();refresh();});
        else b.setNeutralButton("Nova observação",(d,w)->h.post(this::offerHandoffStart));
        showHandoffDialog(b);
    }
    void confirmSavedHandoff(){
        String addr=getPreferences(0).getString("handoff_address",""),nm=getPreferences(0).getString("handoff_name","");
        if(!BluetoothAdapter.checkBluetoothAddress(addr)){toast("Nenhum endereço confirmado anteriormente.");return;}
        showHandoffDialog(new AlertDialog.Builder(this).setTitle("Reconectar endereço salvo")
            .setMessage(nm+"\n"+addr+"\nDesconecte o Tuya antes de continuar. Endereços aleatórios podem mudar; se falhar, inicie nova observação.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Conectar",(d,w)->withBluetooth(false,()->whenHandoffForeground(()->connectHandoff(addr,nm,false)))));
    }
    void connectHandoff(String address,String name,boolean observed){
        if(destroyed||!foreground||!BluetoothAdapter.checkBluetoothAddress(address))return;
        if(observed){
            boolean valid=false;
            for(HandoffTracker.Candidate c:HandoffService.status().candidates)
                if(c.address.equals(address)&&!c.connected&&c.releasedAt>0)valid=true;
            if(!valid){toast("Candidato não está mais liberado. Atualize a observação.");return;}
        }
        try{
            android.bluetooth.BluetoothManager manager=(android.bluetooth.BluetoothManager)getSystemService(BLUETOOTH_SERVICE);
            if(manager==null){toast("Estado GATT do Android indisponível.");return;}
            List<android.bluetooth.BluetoothDevice> active=manager.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT);
            if(active==null){toast("Não foi possível verificar o estado GATT.");return;}
            for(android.bluetooth.BluetoothDevice d:active)if(address.equalsIgnoreCase(d.getAddress())){
                toast("Esse aparelho ainda está conectado no Android. Desconecte o Tuya e tente novamente.");return;
            }
        }catch(RuntimeException e){toast("Não foi possível verificar GATT: "+e.getMessage());return;}
        BleLink.Device dev=ble.handoff(address,name);
        if(dev==null){toast("Endereço não disponível. Faça nova observação.");return;}
        android.content.SharedPreferences prefs=getPreferences(0);
        android.content.SharedPreferences.Editor edit=prefs.edit().putString("handoff_address",address).putString("handoff_name",name);
        if(!address.equals(prefs.getString("handoff_success_address","")))edit.remove("handoff_success_address");
        edit.apply();
        handoffSelectedAddress=address;handoffSelectedName=name;
        stopHandoff();
        log("Alvo confirmado da observação: "+address+" • "+name);
        connectDevice(dev,false,false);handoffAttempt=true;if(foreground)show(10);
    }
    void reconnectLast(){
        String address=getPreferences(0).getString("ultimo_ble","");
        if(!BluetoothAdapter.checkBluetoothAddress(address)){toast("Selecione um equipamento BLE na busca primeiro");return;}
        new AlertDialog.Builder(this).setTitle("Reconectar equipamento selecionado anteriormente")
            .setMessage("Endereço: "+address+". Se o equipamento usa endereço aleatório rotativo, faça nova busca. A tentativa não autentica Tuya nem envia comandos.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Reconectar",(d,w)->withBluetooth(false,()->{
                BleLink.Device dev=ble.direct(address,false);if(dev!=null)connectDevice(dev,false,true);else toast("Endereço indisponível");
            })).show();
    }
    void chooseResult(BleLink.Device dev){
        if(dev==null)return;
        if(ble.sameActiveTarget(dev.address)){show(10);return;}
        if(pendingBluetoothAction!=null||ble.connecting()||localConnecting||usbConnecting||classic.connecting()){toast("Já existe uma tentativa. Aguarde ou desconecte.");return;}
        if(linkConnected()){
            new AlertDialog.Builder(this).setTitle("Trocar o equipamento conectado?").setMessage("A conexão atual será encerrada. Selecione apenas seu equipamento.").setNegativeButton("Cancelar",null).setPositiveButton("Trocar",(d,w)->{disconnectAll();chooseResult(dev);}).show();return;
        }
        if(dev.canBle()){
            boolean saved=false;
            try{saved=v4Vault.load(dev.address)!=null;}catch(Exception ignored){}
            if(saved||(dev.tuyaBits&TuyaFingerprint.FD50_SEEN)!=0){
                new AlertDialog.Builder(this).setTitle(dev.name+" • Tuya FD50")
                    .setMessage("Autentique com o perfil autorizado do equipamento ou descubra os serviços GATT sem autenticação.")
                    .setPositiveButton("Autenticar",(d,w)->offerV4(dev.address))
                    .setNeutralButton("Diagnóstico",(d,w)->withBluetooth(false,()->connectDiagnostic(dev,false)))
                    .setNegativeButton("Cancelar",null).show();return;
            }
        }
        if(dev.tuyaBits!=0&&dev.canBle()){
            if(dev.localIdentity!=null&&dev.localIdentity.version==3){
                new AlertDialog.Builder(this).setTitle(dev.name+" • BLE local v3")
                    .setMessage("Protocolo A201 candidato. Use a conexão local sem conta ou o diagnóstico GATT. Feche outros aplicativos conectados ao equipamento.")
                    .setNegativeButton("Cancelar",null).setNeutralButton("Diagnóstico",(d,w)->withBluetooth(false,()->connectDiagnostic(dev,false)))
                    .setPositiveButton("Conectar localmente",(d,w)->offerLocal(dev)).show();
            }else{
                // Discovery is safe without an application handshake. One tap, no repeated modal.
                withBluetooth(false,()->connectDiagnostic(dev,false));
            }
            return;
        }
        if(dev.canBle()&&dev.canClassic()){
            new AlertDialog.Builder(this).setTitle(dev.name).setMessage("Escolha o transporte documentado do seu equipamento.").setItems(new String[]{"BLE (GATT)","Bluetooth clássico (SPP)"},(d,i)->withBluetooth(false,()->connectDevice(dev,i==1))).show();
        }else if(dev.canBle())withBluetooth(false,()->connectDiagnostic(dev,false));
        else if(dev.canClassic())withBluetooth(false,()->connectDevice(dev,true));
        else toast("O anúncio recebido não é conectável. Aguarde outro anúncio ou use o seletor do Android.");
    }
    void connectDevice(BleLink.Device dev,boolean spp){connectDevice(dev,spp,false);}
    void connectDevice(BleLink.Device dev,boolean spp,boolean waitForDevice){
        disconnectAll();clearSession();mode=0;searchMessage="Conectando a "+dev.name+"…";state(searchMessage);
        if(spp){mode=0;activeTransport="Bluetooth clássico SPP";ble.cancelClassicDiscovery();classic.connect(dev.device);}
        else{activeTransport="BLE";getPreferences(0).edit().putString("ultimo_ble",dev.address).apply();ble.cancelClassicDiscovery();ble.connect(dev,waitForDevice);}
        refresh();
    }
    void systemPicker(){
        if(HandoffService.status().active||handoffStarting){toast("Encerre a observação Tuya antes do seletor Android.");return;}
        if(pickerActive||searching()||localConnecting||ble.connecting()){toast("Pare a busca ou conexão atual antes de abrir o seletor");return;}
        new AlertDialog.Builder(this).setTitle("Encontrar pelo Android").setItems(new String[]{"Bluetooth LE (patinetes e controladoras)","Bluetooth clássico (SPP)","Equipamentos já associados ao WS","Busca avançada Tuya (filtros + Android)"},(d,i)->{
            if(i==3){startFocusedSearch("");return;}
            if(i==2){withBluetooth(false,this::associatedDevices);return;}
            new AlertDialog.Builder(this).setTitle("Selecionar o seu equipamento").setMessage("O Android fará a busca e solicitará autorização para associar o dispositivo ao WS. A associação não é a conexão GATT nem autenticação do dispositivo. Nenhum comando de motor será enviado.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Abrir",(x,w)->withBluetooth(false,()->launchSystemPicker(i==1))).show();
        }).show();
    }
    void launchSystemPicker(boolean classicMode){
        CompanionDeviceManager manager=(CompanionDeviceManager)getSystemService(COMPANION_DEVICE_SERVICE);
        if(manager==null||!getPackageManager().hasSystemFeature("android.software.companion_device_setup")){state("Seletor Bluetooth não disponível neste Android");return;}
        pickerActive=true;pickerAddress="";pickerCandidate=null;
        final int generation=++pickerGeneration;
        final int req=1000+(generation%10000);pickerRequest=req;final long ticket=pickerFlow.start(classicMode);pickerTicket=ticket;
        pickerLastResult="Buscando "+(classicMode?"Bluetooth clássico":"BLE")+" pelo Android";
        searchMessage=pickerLastResult;state(searchMessage);log(pickerLastResult+" • SDK="+Build.VERSION.SDK_INT);
        try{
            AssociationRequest.Builder b=new AssociationRequest.Builder().setSingleDevice(false);
            if(classicMode)b.addDeviceFilter(new BluetoothDeviceFilter.Builder().build());else b.addDeviceFilter(new BluetoothLeDeviceFilter.Builder().build());
            CompanionDeviceManager.Callback callback=new CompanionDeviceManager.Callback(){
                @Override public void onDeviceFound(IntentSender sender){open(sender);}
                @Override public void onAssociationPending(IntentSender sender){open(sender);}
                @Override public void onAssociationCreated(AssociationInfo info){
                    if(Build.VERSION.SDK_INT>=33&&info!=null&&info.getDeviceMacAddress()!=null){
                        pickerSelection(generation,ticket,info.getDeviceMacAddress().toString(),null,"onAssociationCreated");
                    }
                }
                private boolean opened=false;
                private void open(IntentSender sender){
                    if(generation!=pickerGeneration||!pickerActive||opened||destroyed)return;opened=true;
                    log("Android: seletor disponibilizado");
                    try{startIntentSenderForResult(sender,req,null,0,0,0);}catch(Exception e){pickerFailure(ticket,"Falha ao abrir seletor: "+e.getClass().getSimpleName());}
                }
                @Override public void onFailure(CharSequence error){if(generation==pickerGeneration&&pickerActive)pickerFailure(ticket,"Android não concluiu seleção: "+error);}
            };
            if(Build.VERSION.SDK_INT>=33)manager.associate(b.build(),getMainExecutor(),callback);else manager.associate(b.build(),callback,h);
            h.postDelayed(()->{if(generation==pickerGeneration&&pickerActive)pickerFailure(ticket,"Seletor expirou. Tente novamente.");},120000);
        }catch(RuntimeException e){pickerFailure(ticket,"Seletor indisponível: "+e.getClass().getSimpleName());}
    }
    void pickerFailure(long ticket,String message){
        if(!pickerFlow.accepts(ticket))return;pickerFlow.fail(ticket);pickerActive=false;pickerCandidate=null;pickerRequest=0;pickerLastResult=message;
        searchMessage=message;state(message);log(message);
    }
    void pickerSelection(int generation,long ticket,String address,BleLink.Device dev,String origin){
        if(generation!=pickerGeneration||!pickerActive||destroyed||!pickerFlow.accepts(ticket))return;
        PickerFlow.Status result=pickerFlow.selected(ticket,address,origin);
        if(result==PickerFlow.Status.FAILED){pickerActive=false;pickerRequest=0;pickerCandidate=null;pickerLastResult="Identidades divergentes retornadas pelo Android; conexão cancelada";searchMessage=pickerLastResult;state(searchMessage);log(pickerLastResult);return;}
        if(result!=PickerFlow.Status.READY)return;
        if(dev!=null)pickerCandidate=dev;pickerAddress=pickerFlow.address();
        pickerLastResult="Android confirmou seleção "+pickerAddress+" via "+origin;log(pickerLastResult);searchMessage=pickerLastResult;state(searchMessage);
        // A brief grace window lets the secondary callback supply the raw ScanResult, if available.
        h.postDelayed(()->{if(generation!=pickerGeneration||!pickerActive||destroyed)return;
            String chosen=pickerFlow.consume(ticket);if(chosen==null)return;
            boolean classicMode=pickerFlow.classic();BleLink.Device selected=pickerCandidate;pickerCandidate=null;pickerActive=false;pickerRequest=0;
            if(selected==null||!chosen.equalsIgnoreCase(selected.address))selected=ble.associated(chosen,classicMode);
            if(selected==null){pickerLastResult="Seleção confirmada mas Android não criou referência do dispositivo";searchMessage=pickerLastResult;state(searchMessage);log(pickerLastResult);return;}
            selected=ble.rememberSelected(selected);final BleLink.Device chosenDevice=selected;
            getPreferences(0).edit().putString("ultimo_android",chosen).putBoolean("ultimo_android_classic",classicMode).apply();
            if(!classicMode&&!chosenDevice.canBle()){
                new AlertDialog.Builder(this).setTitle("Anúncio ainda não conectável").setMessage("O Android selecionou o dispositivo, mas ele ainda não aceita conexão BLE direta. Podemos aguardar um anúncio conectável do mesmo endereço por até dois minutos, sem enviar comandos.")
                    .setNegativeButton("Cancelar",null).setPositiveButton("Aguardar",(d,w)->withBluetooth(false,()->{
                        BleLink.Device target=ble.associated(chosen,false);if(target!=null)connectDevice(target,false,true);
                    })).show();refresh();return;
            }
            withBluetooth(false,()->connectDevice(chosenDevice,classicMode));
        },500);
    }
    void systemPickerResult(int result,Intent data){
        if(!pickerActive)return;long ticket=pickerTicket;int generation=pickerGeneration;
        log("Android: resultado do seletor="+result+" • extras="+(data!=null));
        if(result!=RESULT_OK){pickerFlow.cancel(ticket);pickerActive=false;pickerRequest=0;pickerCandidate=null;pickerLastResult="Busca pelo Android cancelada.";searchMessage=pickerLastResult;state(searchMessage);return;}
        BleLink.Device dev=null;String address="";
        if(data!=null){
            dev=ble.companion(data.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE));
            if(dev!=null)address=dev.address;
            if(Build.VERSION.SDK_INT>=33){
                AssociationInfo info=data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION);
                if(info!=null&&info.getDeviceMacAddress()!=null){
                    String associated=info.getDeviceMacAddress().toString();
                    if(dev!=null&&!associated.equalsIgnoreCase(address)){pickerFailure(ticket,"Android retornou dois endereços diferentes; nenhuma conexão realizada.");return;}
                    address=associated;
                }
            }
        }
        if(PickerFlow.valid(address)){pickerSelection(generation,ticket,address,dev,"resultado da atividade");return;}
        // Modern Android may deliver the association exclusively via onAssociationCreated.
        if(Build.VERSION.SDK_INT>=33){pickerLastResult="Resultado confirmado; aguardando callback de associação";searchMessage=pickerLastResult;log(pickerLastResult);state(searchMessage);
            h.postDelayed(()->{if(generation==pickerGeneration&&pickerActive&&pickerFlow.status()!=PickerFlow.Status.READY)pickerFailure(ticket,"O Android não devolveu o endereço da associação. Tente o modo alternativo.");},10000);
        }else pickerFailure(ticket,"O seletor não devolveu o endereço do dispositivo.");
    }
    void associatedDevices(){
        CompanionDeviceManager manager=(CompanionDeviceManager)getSystemService(COMPANION_DEVICE_SERVICE);
        if(manager==null){toast("Associação de dispositivos indisponível");return;}
        try{
            LinkedHashMap<String,String> choices=new LinkedHashMap<>();
            if(Build.VERSION.SDK_INT>=33){
                for(AssociationInfo a:manager.getMyAssociations())if(a.getDeviceMacAddress()!=null){
                    String mac=a.getDeviceMacAddress().toString();if(PickerFlow.valid(mac))choices.put(mac,(a.getDisplayName()==null?"Equipamento":a.getDisplayName().toString())+" • "+mac);
                }
            }else for(String mac:manager.getAssociations())if(PickerFlow.valid(mac))choices.put(mac,mac);
            if(choices.isEmpty()){toast("Nenhum equipamento associado a este aplicativo. Use Encontrar pelo Android.");return;}
            String[] addresses=choices.keySet().toArray(new String[0]);String[] labels=choices.values().toArray(new String[0]);
            new AlertDialog.Builder(this).setTitle("Equipamentos autorizados no WS").setItems(labels,(d,i)->{
                String mac=addresses[i];
                new AlertDialog.Builder(this).setTitle(labels[i]).setItems(new String[]{"Conexão BLE direta","Aguardar BLE (2 min)","Bluetooth clássico SPP","Buscar anúncio desse endereço"},(x,j)->{
                    if(j==3){startFocusedSearch(mac);return;}
                    withBluetooth(false,()->{BleLink.Device selected=ble.associated(mac,j==2);if(selected!=null)connectDevice(ble.rememberSelected(selected),j==2,j==1);else toast("Endereço indisponível");});
                }).show();
            }).show();
        }catch(RuntimeException e){toast("Não foi possível listar as associações deste aplicativo");log("Associações: "+e.getClass().getSimpleName());}
    }
    void directDialog(){
        EditText mac=new EditText(this);mac.setSingleLine(true);mac.setHint("AA:BB:CC:DD:EE:FF");
        new AlertDialog.Builder(this).setTitle("Endereço Bluetooth do seu equipamento").setView(mac)
            .setMessage("Use o endereço exibido por outro scanner ou nas configurações. Alguns dispositivos BLE trocam o endereço; não tente adivinhar.")
            .setNegativeButton("Cancelar",null).setPositiveButton("BLE",(d,w)->directConnect(mac.getText().toString(),false))
            .setNeutralButton("SPP clássico",(d,w)->directConnect(mac.getText().toString(),true)).show();
    }
    void directConnect(String mac,boolean spp){
        final String address=mac.trim().toUpperCase(Locale.ROOT);
        if(!BluetoothAdapter.checkBluetoothAddress(address)){toast("Endereço Bluetooth inválido");return;}
        withBluetooth(false,()->{BleLink.Device dev=ble.direct(address,spp);if(dev==null)toast("Endereço indisponível");else connectDevice(dev,spp);});
    }
    void chooseEbike(){
        String[] a={"Bafang BBS UART (BBS01B/BBS02B/BBSHD)", "KT / Kunteng (escuta)", "JN / S866 UART 2 (escuta)", "Grin Cycle Analyst • km/h", "Grin Cycle Analyst • mph", "CAN SLCAN (escuta pré-configurada)", "FarDriver (escuta)", "Modbus RTU (escuta, se confirmado)", "VESC (USB direto)", "Outros • captura UART sem envio"};
        int[] m={7,8,9,10,11,12,13,14,2,0};
        new AlertDialog.Builder(this).setTitle("Equipamento / protocolo").setItems(a,(d,i)->{
            int selected=m[i];
            String msg=selected==7?"Use somente o cabo de programação Bafang UART correto, com o display desconectado. Não use CAN. Consulta somente leitura."
                :selected==12?"Use adaptador USB-CAN com saída serial SLCAN já configurada no bitrate CAN correto e em listen-only. Não conecte CAN a UART TTL."
                :selected==2?"Use a porta USB direta do VESC. A configuração permanece restrita à versão e limites confirmados."
                :selected==10||selected==11?"Use cabo de registro Grin compatível com a porta TRS do CA3. Escolha a unidade conforme o display; aguarde o cabeçalho de início com a bancada imóvel."
                :"Determine pinagem e nível elétrico no manual. Conecte apenas RX do adaptador à saída de dados do equipamento e GND apropriado; não injete tensão, não conecte TX nem V+.";
            new AlertDialog.Builder(this).setTitle("Confirme o cabo e a interface").setMessage(msg).setPositiveButton("Selecionar adaptador",(dd,w)->chooseUsbProfile(selected)).setNegativeButton("Cancelar",null).show();
        }).show();
    }
    void chooseUsb(){if(mode>=EbikeProtocols.BAFANG){chooseEbike();return;}chooseUsbProfile(mode);}
    void chooseUsbProfile(int selectedMode){
        if(usbManager==null){toast("USB host indisponível");return;}List<UsbDevice> ds=new ArrayList<>(usbManager.getDeviceList().values());
        if(ds.isEmpty()){toast("Nenhum dispositivo USB-OTG encontrado");return;}
        String[] names=new String[ds.size()];for(int i=0;i<ds.size();i++){UsbDevice d=ds.get(i);names[i]=String.format(Locale.ROOT,"USB %04X:%04X",d.getVendorId(),d.getProductId());}
        new AlertDialog.Builder(this).setTitle("Selecione adaptador USB serial").setItems(names,(d,i)->{
            int fixed=EbikeProtocols.baud(selectedMode);
            if(fixed>0){selectUsb(ds.get(i),selectedMode,fixed);return;}
            new AlertDialog.Builder(this).setTitle("Serial 8N1 • baudrate do adaptador").setItems(new String[]{"1200","9600","19200","115200","38400","57600"},(di,j)->selectUsb(ds.get(i),selectedMode,new int[]{1200,9600,19200,115200,38400,57600}[j])).show();
        }).show();
    }
    void selectUsb(UsbDevice dev,int selectedMode,int selectedBaud){
        disconnectAll();clearSession();mode=selectedMode;usbProfile=selectedMode;baud=selectedBaud;selectedUsb=dev;show(6);
        usbConnecting=true;try{if(usbManager.hasPermission(dev)){openUsb(dev);}else{Intent it=new Intent(USB_PERMISSION).setPackage(getPackageName()).putExtra("ws_usb_epoch",usbEpoch);usbPermissionIntent=PendingIntent.getBroadcast(this,usbEpoch,it,PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);usbManager.requestPermission(dev,usbPermissionIntent);state("Aguardando permissão USB");}}catch(RuntimeException e){disconnectAll();state("Falha de permissão USB: "+e.getMessage());}
    }
    void clearUsbPermission(){if(usbPermissionIntent!=null){usbPermissionIntent.cancel();usbPermissionIntent=null;}}
    void openUsb(UsbDevice dev){
        usbConnecting=true;final int epoch=++usbEpoch;
        UsbSerialLink c=new UsbSerialLink(new UsbSerialLink.Listener(){public void data(byte[] b){h.post(()->{if(epoch==usbEpoch&&usbProfile==mode){log("UART RX "+Protocols.hex(b));if(mode>=EbikeProtocols.BAFANG){handleEbike(b);}else MainActivity.this.data(b,mode!=0);}});}public void log(String s){h.post(()->{if(epoch==usbEpoch)MainActivity.this.log(s);});}public void closed(){h.post(()->{if(epoch==usbEpoch){disconnectAll();state("USB desconectado");}});}});
        usb=c;activeTransport="USB Serial";
        final int localBaud=baud;worker.execute(()->{if(epoch!=usbEpoch)return;boolean ok=false;try{ok=c.open(usbManager,dev,localBaud);}catch(Exception e){logAsync(e.toString());}final boolean result=ok;h.post(()->{if(epoch!=usbEpoch){return;}usbConnecting=false;if(result){bound=true;state("USB Serial conectado • "+baud+" bps");if(mode>=EbikeProtocols.KT&&ebikeConfig.isEmpty())confirmed="USB aberto • aguardando quadro válido (escuta)";}else{disconnectAll();state("Falha USB Serial");}refresh();});});
    }
    void logAsync(String s){h.post(()->log(s));}
    void disconnectAll(){
        if(!destroyed){stopHandoff();handoffReturnUntil=0;}
        handoffAttempt=false;clearLocal();
        if(searching())searchFlow.stop();sim.running=false;sim.stop();usbEpoch++;clearUsbPermission();usbConnecting=false;usbProfile=-1;UsbSerialLink old=usb;usb=null;if(old!=null)worker.execute(old::close);selectedUsb=null;
        if(classic!=null)classic.close();if(ble!=null){ble.stopScan();ble.disconnect();}activeTransport="Nenhum";resetProtocol();state("Desconectado");
    }
    void clearSession(){samples.clear();latest=null;lastSample=0;lastAlarm="";}
    void resetProtocol(){ebikeDecoder.clear();ebikeConfig.clear();bafangIdentity=false;ebikeLast=0;controlEpoch++;nextBatteryPoll=0;kcqCapture=false;kcqGears="";kcqDecoder=new KcqProtocol.Decoder();batteryDecoder=new BatteryProtocols.Decoder(true);batteryCells="";identityFields.clear();limitsInvalid=false;passiveDisplays.clear();still.clear();originalLimits=currentLimits=pendingLimits=null;vescStage="";parking=parkingTarget=m365Version=fwMajor=fwMinor=-1;adjustment="Nenhum ajuste confirmado nesta conexão";labGeneration++;bound=false;poll=false;waiting=false;expected=-1;expectedAddr=-1;labVerified=false;labMaxDeciA=0;labA=labS=pendingA=pendingS=-1;labPhase="";decoder=new Protocols.Decoder(false);ascii.setLength(0);firmware="—";confirmed="Protocolo não confirmado";latest=null;lastSample=0;lastAlarm="";refresh();}
    void bind(){
        if(mode>=EbikeProtocols.BAFANG){toast("Use o assistente USB para este protocolo");return;}
        if(ble.tuyaSession()){toast("Use a conexão BLE local específica. Não vincule protocolos genéricos.");return;}
        if(mode==0){toast("Selecione um protocolo de leitura ou protótipo");return;}
        if(!ble.hasConnection()){toast("Conecte via BLE primeiro");return;}
        if(mode==1&&service!=0){toast("M365 legado exige Nordic UART");return;}
        if(mode==3&&service!=1){toast("Emulador usa FFE0/FFE1");return;}
        if(mode==4){if(service!=3){toast("Hiboy exige F1F0/F1F1");return;}ble.bindWriteOnly(Protocols.shortUuid("f1f0"),Protocols.shortUuid("f1f1"));return;}
        if(mode==BatteryProtocols.JBD||mode==BatteryProtocols.DALY){batteryDecoder=new BatteryProtocols.Decoder(mode==BatteryProtocols.JBD);ble.bindBattery(mode);return;}
        if(mode==2&&service==3){toast("F1F0 Hiboy não é perfil VESC");return;}
        decoder=new Protocols.Decoder(mode==2);String s,t,r;
        if(service==0){s=Protocols.NUS;t=Protocols.NUS_TX;r=Protocols.NUS_RX;}
        else{String k=service==1?"ffe":service==2?"fff":"f1f";s=Protocols.shortUuid(k+"0");t=r=Protocols.shortUuid(k+"1");}
        ble.bind(s,t,r);
    }
    boolean transportReady(){if(!foreground)return false;if(mode>=EbikeProtocols.BAFANG)return mode==EbikeProtocols.BAFANG&&usbProfile==mode&&usbDirect()&&baud==1200&&!sim.running&&!ble.tuyaSession();return mode!=0&&!sim.running&&!ble.tuyaSession()&&(usb!=null&&usbProfile==mode&&usb.connected()||usb==null&&bound&&ble.protocolReady());}
    boolean transmit(byte[] b){
        if(!transportReady()||(mode==EbikeProtocols.BAFANG&&!EbikeProtocols.allowedBafang(b)))return false;
        if(usb!=null&&usb.connected()){
            UsbSerialLink port=usb;int epoch=usbEpoch;log("UART TX "+Protocols.hex(b));worker.execute(()->{if(epoch!=usbEpoch)return;boolean ok=port.send(b);if(!ok)h.post(()->{if(epoch==usbEpoch){log("Falha TX USB — resultado desconhecido");disconnectAll();}});});return true;
        }
        if(mode==BatteryProtocols.JBD||mode==BatteryProtocols.DALY){
            int r=mode==BatteryProtocols.JBD?Protocols.u(b[2]):0x90;
            return ble.sendBattery(mode,r);
        }
        return ble.send(b);
    }
    void startRequest(boolean identity){
        if(waiting||!transportReady()){toast("Vincule canal e aguarde");return;}
        if(mode==EbikeProtocols.BAFANG){bafangRead(0x51);return;}
        if(mode==4){toast("Identificação Hiboy por etiqueta; sem consulta validada");return;}
        if(mode==3){sendLab("HELLO?\n","hello");return;}
        if(mode==1){request(Protocols.m365Read(0x20,0x1a,2),0x1a,0x23);}
        else if(mode==2)request(Protocols.vescRead(0),0,-1);
        else if(mode==BatteryProtocols.JBD)request(BatteryProtocols.jbdRead(5),5,-1);
        else if(mode==BatteryProtocols.DALY)request(BatteryProtocols.dalyRead(0x90),0x90,-1);
    }
    void bafangRead(int op){
        if(mode!=EbikeProtocols.BAFANG||!transportReady()||waiting){toast("Conecte via assistente Bafang USB e aguarde");return;}
        if(op!=0x51&&!bafangIdentity){toast("Leia a identificação Bafang primeiro");return;}
        ebikeDecoder.clear();poll=false;request(EbikeProtocols.readBafang(op),op,-1);refresh();
    }
    String ebikeText(){
        if(ebikeConfig.isEmpty())return "Sem quadros válidos recebidos deste perfil.";
        StringBuilder b=new StringBuilder("Último quadro válido: "+Math.max(0,(SystemClock.elapsedRealtime()-ebikeLast)/1000)+" s atrás (registro histórico)\n");for(Map.Entry<String,String> e:ebikeConfig.entrySet())b.append(e.getKey()).append(": ").append(e.getValue()).append("\n");return b.toString().trim();
    }
    void handleEbike(byte[] b){
        if(mode<EbikeProtocols.BAFANG||usbProfile!=mode||sim.running)return;
        int required=EbikeProtocols.baud(mode);if(required>0&&baud!=required)return;
        for(EbikeProtocols.Event e:ebikeDecoder.feed(mode,b,waiting?expected:-1)){
            if(mode==EbikeProtocols.BAFANG){if(!waiting||expected!=e.op)continue;waiting=false;if(e.op==0x51){bafangIdentity=true;firmware="Bafang UART • "+e.fields.get("Modelo (51)")+" • FW "+e.fields.get("FW bytes (51)");}}
            ebikeLast=SystemClock.elapsedRealtime();ebikeConfig.putAll(e.fields);confirmed=e.label;if(e.sample!=null)append(e.sample);else if(mode==EbikeProtocols.BAFANG)log(e.label);
        }
        refresh();
    }
    void request(byte[] packet,int command,int addr){
        if(waiting)return;if(!transmit(packet))return;
        expected=command;expectedAddr=addr;waiting=true;requestDeadline=android.os.SystemClock.elapsedRealtime()+3000;
    }
    void queryNext(){
        if(mode==BatteryProtocols.JBD||mode==BatteryProtocols.DALY){
            long now=SystemClock.elapsedRealtime();if(now<nextBatteryPoll)return;
            if(mode==BatteryProtocols.JBD)request(BatteryProtocols.jbdRead(3),3,-1);else request(BatteryProtocols.dalyRead(0x90),0x90,-1);
            if(waiting)nextBatteryPoll=now+2000;
        }
        else if(mode==2)request(Protocols.vescRead(4),4,-1);
        else if(mode==1){
            if(pollStep%2==0)request(Protocols.m365Read(0x20,0xb0,32),0xb0,0x23);
            else request(Protocols.m365Read(0x22,0x31,10),0x31,0x25);
            if(waiting)pollStep++;
        }
    }
    void sendLab(String msg,String phase){if(waiting||mode!=3)return;if(transmit(Protocols.ascii(msg))){labPhase=phase;waiting=true;requestDeadline=android.os.SystemClock.elapsedRealtime()+3000;}else log("Canal ocupado; aguarde e tente novamente.");}
    void scheduleLabRead(String phase){
        final int generation=labGeneration;
        labPhase=phase;waiting=true;requestDeadline=android.os.SystemClock.elapsedRealtime()+3000;
        h.post(new Runnable(){public void run(){if(generation!=labGeneration||!waiting||mode!=3||!labPhase.equals(phase))return;
            if(transmit(Protocols.ascii("CFG?\n"))){requestDeadline=android.os.SystemClock.elapsedRealtime()+3000;return;}
            if(android.os.SystemClock.elapsedRealtime()<requestDeadline)h.postDelayed(this,70);
        }});
    }
    void applyLab(){
        if(mode!=3||!labVerified||waiting||labA<0){toast("Identifique emulador e leia configuração");return;}
        try{double a=number(labCurrent),s=number(labSpeed);int aa=(int)Math.round(a*10),ss=(int)Math.round(s*10);if(a<0||a>labMaxDeciA/10.0||s<0||s>70)throw new Exception();pendingA=aa;pendingS=ss;sendLab("SET "+aa+" "+ss+"\n","set");}catch(Exception e){toast("Faixa deste emulador: 0–"+labMaxDeciA/10+" A e 0–70 km/h");}
    }
    void parseLab(byte[] bytes){
        for(byte b:bytes){int u=b&255;if(u==10){String line=ascii.toString().trim();ascii.setLength(0);if(!waiting)continue;
            if(labPhase.equals("hello")&&(line.equals("VBEMU1")||line.equals("VBEMU2"))){waiting=false;labVerified=true;labMaxDeciA=line.equals("VBEMU2")?1000:300;firmware=line+" (emulador)";confirmed="Emulador VoltBench identificado";scheduleLabRead("read");}
            else if(labPhase.equals("set")&&line.equals("ACK")){waiting=false;scheduleLabRead("verify");}
            else if((labPhase.equals("read")||labPhase.equals("verify"))&&line.matches("CFG [0-9]{1,4} [0-9]{1,3}")){
                String[] vals=line.split(" ");int a=Integer.parseInt(vals[1]),s=Integer.parseInt(vals[2]);if(a>labMaxDeciA||s>700)continue;
                if(labPhase.equals("verify"))log(a==pendingA&&s==pendingS?"Protótipo: gravação confirmada por leitura de retorno":"Protótipo: leitura de retorno divergente");
                labA=a;labS=s;pendingA=pendingS=-1;waiting=false;labPhase="";
            }else if(line.equals("ERR")){waiting=false;pendingA=pendingS=-1;labPhase="";log("Emulador recusou operação");}
        }else if(u>=32&&u<127&&ascii.length()<128)ascii.append((char)u);else if(u!=13)ascii.setLength(0);}
    }
    @Override public void data(byte[] b,boolean protocol){
        if(v4Session!=null&&protocol){v4Session.receive(b);return;}
        if(localSession!=null&&protocol){localSession.receive(b);return;}
        if(sim.running||mode>=EbikeProtocols.BAFANG)return; if(!protocol||mode==0){String hint=Protocols.passiveHint(b);if(!hint.isEmpty())log(hint);for(String candidate:passiveDisplays.feed(b))log(candidate);return;}
        if(mode==BatteryProtocols.JBD||mode==BatteryProtocols.DALY){
            boolean j=mode==BatteryProtocols.JBD;
            if(batteryDecoder.jbd!=j)batteryDecoder=new BatteryProtocols.Decoder(j);
            for(byte[] f:batteryDecoder.feed(b)){
                if(!waiting||BatteryProtocols.reg(f,j)!=expected)continue;
                if(j&&!BatteryProtocols.jbdOk(f)){waiting=false;poll=false;confirmed="BMS recusou consulta";continue;}
                if(j&&expected==5){String v=BatteryProtocols.jbdVersion(f);if(!v.isEmpty()){firmware="JBD identificação: "+v;confirmed="Resposta JBD válida";waiting=false;}}
                else if(j&&expected==4){String v=BatteryProtocols.jbdCells(f);if(!v.isEmpty()){batteryCells=v;log("Células JBD: "+v);waiting=false;confirmed="Resposta JBD válida";}}
                else{Protocols.Sample s=j?BatteryProtocols.jbdSample(f):BatteryProtocols.dalySample(f);if(s!=null){waiting=false;confirmed=j?"Telemetria JBD recebida":"Telemetria Daly A5 recebida";append(s);}}
            }
            refresh();return;
        }
        if(mode==3){parseLab(b);refresh();return;}
        if(mode==4){log("Hiboy RX não interpretado: "+Protocols.hex(b));return;}
        if((mode==2&&!decoder.vesc)||(mode==1&&decoder.vesc))decoder=new Protocols.Decoder(mode==2);
        for(byte[] p:decoder.feed(b)){
            if(!waiting)continue;
            if(mode==2){
                if(p.length==0||Protocols.u(p[0])!=expected)continue;
                if(expected==0&&p.length>=3){fwMajor=Protocols.u(p[1]);fwMinor=Protocols.u(p[2]);firmware="VESC "+fwMajor+"."+fwMinor;log("Identificação: "+firmware);confirmed="Resposta VESC válida";waiting=false;}
                else if(expected==4){Protocols.Sample s=Protocols.vescValues(p,wheel,gear,poles);if(s!=null){
                    if(currentLimits!=null){s.rpm=s.erpm/(currentLimits.poles/2.0);s.speed=s.rpm/currentLimits.gear*Math.PI*currentLimits.wheel*60/1000;}
                    confirmed="Resposta VESC válida";waiting=false;still.sample(android.os.SystemClock.elapsedRealtime(),s.fault==0&&Math.abs(s.erpm)<5&&Math.abs(s.motorA)<.5&&Math.abs(s.batteryA)<.5);append(s);
                }}else if(expected==VescLimits.GET||expected==VescLimits.SET)handleVescConfig(p);
            }else if(mode==1&&p.length>=3&&Protocols.u(p[0])==expectedAddr&&p[1]==1&&Protocols.u(p[2])==expected){
                if(expected==0x1a&&p.length==5){int ver=Protocols.u(p[3])|(Protocols.u(p[4])<<8);m365Version=ver;firmware=String.format(Locale.ROOT,"DRV 0x%04X",ver);log("Identificação: "+firmware);confirmed="Resposta 55 AA válida (perfil legado)";waiting=false;}
                else{Protocols.Sample s=expected==0xb0?Protocols.m365Values(p):Protocols.m365Bms(p);if(s!=null){confirmed="Resposta 55 AA válida (perfil legado)";waiting=false;
                    if(expected==0xb0){parking=Protocols.m365ParkingStatus(p);still.sample(android.os.SystemClock.elapsedRealtime(),s.fault==0&&s.speed==0&&parking>=0);
                        if(parkingTarget>=0){log(parking==parkingTarget?"Estacionamento confirmado por estado lido":"Trava: resultado não confirmado/divergente");parkingTarget=-1;still.clear();poll=true;}
                    }
                    append(s);}}
            }
        }
        refresh();
    }
    void append(Protocols.Sample s){if(samples.size()==20000)samples.remove(0);samples.add(s);latest=s;lastSample=android.os.SystemClock.elapsedRealtime();
        if(!sim.running&&((Double.isFinite(alarmA)&&Double.isFinite(s.batteryA)&&Math.abs(s.batteryA)>=alarmA)||(Double.isFinite(alarmT)&&Double.isFinite(s.temp)&&s.temp>=alarmT)))lastAlarm="ALERTA LOCAL: limite informado atingido. Use proteção física da bancada.";
        if(chart!=null)chart.invalidate();
    }
    @Override public void state(String s){
        connection=s;
        if(!searching()&&!pickerActive){
            if(localOnline())searchMessage="Sessão BLE local autenticada.";
            else if(localConnecting)searchMessage=s;
            else if(linkConnected()&&!sim.running)searchMessage=ble.tuyaSession()?"BLE Tuya conectado • sessão autenticada não confirmada.":"Link estabelecido. Abra Dispositivo para identificar serviços e protocolo.";
            else if(ble.connecting())searchMessage=s;
            else if(s.startsWith("BLE desconectado")||s.startsWith("Tempo esgotado")||s.startsWith("Falha")||s.startsWith("SPP:"))searchMessage=s;
        }
        refresh();
    }
    @Override public void log(String s){if(logs.size()>=1000)logs.removeFirst();logs.addLast(new java.text.SimpleDateFormat("HH:mm:ss.SSS",Locale.ROOT).format(new Date())+"  "+s);if(tab==4)refresh();}
    @Override public void devices(List<BleLink.Device> d){String addr=selectedDevice>=0&&selectedDevice<found.size()?found.get(selectedDevice).address:"";found.clear();found.addAll(d);selectedDevice=-1;for(int i=0;i<found.size();i++)if(found.get(i).address.equals(addr))selectedDevice=i;if(tab==0)renderDevices();}
    void renderDevices(){
        if(resultAdapter==null)return;
        resultAdapter.update();
        if(resultsCount!=null)resultsCount.setText(resultAdapter.getCount()+" / "+found.size());
        if(connectionEmpty!=null){connectionEmpty.setVisibility(resultAdapter.getCount()==0?View.VISIBLE:View.GONE);connectionEmpty.setText(found.isEmpty()?"Nenhum dispositivo encontrado.":"Nenhum dispositivo corresponde ao filtro.");}
    }
    final class ResultAdapter extends BaseAdapter{
        final ArrayList<BleLink.Device> visible=new ArrayList<>();
        void update(){
            visible.clear();String q=deviceFilter.trim().toLowerCase(Locale.ROOT);
            for(BleLink.Device d:found)if(d.toString().toLowerCase(Locale.ROOT).contains(q))visible.add(d);
            notifyDataSetChanged();
        }
        public int getCount(){return visible.size();}public BleLink.Device getItem(int i){return visible.get(i);}public long getItemId(int i){return i;}public boolean hasStableIds(){return false;}
        public View getView(int position,View old,android.view.ViewGroup parent){
            BleLink.Device d=getItem(position);
            LinearLayout row=new LinearLayout(MainActivity.this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),dp(10),dp(10),dp(10));
            row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x2251e0c4),pill(PANEL,LINE,12),null));
            android.widget.AbsListView.LayoutParams lp=new android.widget.AbsListView.LayoutParams(-1,-2);row.setLayoutParams(lp);
            LinearLayout middle=new LinearLayout(MainActivity.this);middle.setOrientation(LinearLayout.VERTICAL);row.addView(middle,new LinearLayout.LayoutParams(0,-2,1));
            TextView name=text(d.name,16,WHITE);name.setTypeface(null,Typeface.BOLD);middle.addView(name);
            TextView details=text(d.address+" • "+d.source,11,MUTED);details.setMaxLines(2);middle.addView(details);
            if(!d.hint().isEmpty())middle.addView(text(d.hint(),11,TEAL));
            LinearLayout right=new LinearLayout(MainActivity.this);right.setOrientation(LinearLayout.VERTICAL);right.setGravity(Gravity.END);row.addView(right,new LinearLayout.LayoutParams(-2,-2));
            right.addView(text(d.rssi==Integer.MIN_VALUE?"—":d.rssi+" dBm",11,MUTED));
            TextView connect=text(ble.sameActiveTarget(d.address)?(ble.connecting()?"Em andamento ›":"Ver GATT ›"):d.canBle()||d.canClassic()?"Conectar ›":"Não conectável",12,d.canBle()||d.canClassic()?TEAL:MUTED);right.addView(connect);
            return row;
        }
    }
    @Override public void services(List<BleLink.Characteristic> c){
        if(handoffAttempt&&ble.hasConnection()&&!c.isEmpty()&&handoffSelectedAddress.equalsIgnoreCase(ble.lastAddress())){
            getPreferences(0).edit().putString("handoff_success_address",handoffSelectedAddress).apply();
            handoffAttempt=false;log("Reconexão assistida: serviços GATT descobertos. Autenticação da aplicação ainda não confirmada.");
        }
        chars.clear();chars.addAll(c);selectedChar=-1;
        LinkedHashSet<String> hints=new LinkedHashSet<>();
        for(BleLink.Characteristic ch:chars){String id=ch.c.getService().getUuid().toString();
            if(TuyaFingerprint.strong(TuyaFingerprint.fromUuid(id)|TuyaFingerprint.fromUuid(ch.c.getUuid().toString())))hints.add("Tuya A201/FD50 • autenticação específica");
            if(id.equals(TuyaFingerprint.GATEWAY))hints.add("1910 • possível provisionamento; não é prova de controle Tuya");
            if(id.equals(Protocols.NUS))hints.add("Nordic UART");
            if(id.equals(Protocols.shortUuid("ffe0")))hints.add("FFE0 (HM-10/JDY ou semelhante)");
            if(id.equals(Protocols.shortUuid("fff0")))hints.add("FFF0: Daly/KCQ/serial — conferir características");
            if(id.equals(BatteryProtocols.JBD_S))hints.add("FF00: candidato JBD BMS, também variantes Daly");
            if(id.equals(TuyaFingerprint.FD50))hints.add("FD50: Tuya v4 candidato; clássico ou Security V2 com perfil autorizado");
            if(id.equals(Protocols.shortUuid("180a")))hints.add("Identificação padrão SIG disponível");
            if(id.equals(Protocols.shortUuid("f1f0")))hints.add("F1F0 (candidato Hiboy)");
            if(id.equals("0000d0ff-3c17-d293-8e48-14fe2e4da212"))hints.add("D0FF (candidato NAVEE ST3 Pro)");
            if(id.equals(Protocols.shortUuid("fe95")))hints.add("FE95 (serviço Xiaomi; pode exigir autenticação)");
        }
        gattHints=chars.isEmpty()?"":hints.isEmpty()?"Nenhuma família de transporte conhecida; explore UUIDs.":"Candidatos: "+String.join(" • ",hints)+" — não são identificação de firmware.";
        if(tab==6)renderChars();refresh();if(!c.isEmpty()&&(localTarget!=null||v4Credentials!=null)){final long e=localEpoch;h.post(()->{if(e==localEpoch&&ble.hasConnection()){if(v4Credentials!=null)startV4Channel();else startLocalChannel();}});}}
    String identityText(){if(identityFields.isEmpty())return "Sem dados de identificação padrão"+(kcqGears.isEmpty()?"":"\n"+kcqGears);StringBuilder b=new StringBuilder();for(Map.Entry<String,String> e:identityFields.entrySet())b.append(e.getKey()).append(": ").append(e.getValue()).append("\n");return b.toString().trim()+(kcqGears.isEmpty()?"":"\n"+kcqGears);}
    void readStandardIdentity(){
        if(!ble.hasConnection()||hasLocalSession()||waiting||poll){toast("Conecte BLE e pare consultas antes de identificar");return;}
        int n=0;for(BleLink.Characteristic ch:chars){
            String key=GattIdentity.key(ch.c.getService().getUuid().toString(),ch.c.getUuid().toString());
            if(ch.read()&&!key.isEmpty()){ble.read(ch);n++;}
        }
        if(n==0)toast("O equipamento não oferece identificação padrão");else log("Solicitada identificação SIG: "+n+" características.");
    }
    @Override public void identityRead(String service,String characteristic, byte[] value){
        String key=GattIdentity.key(service,characteristic),v=GattIdentity.value(key,value);
        if(!v.isEmpty()){identityFields.put(key,v);refresh();}
    }
    void captureKcq(){
        if(!ble.hasConnection()||hasLocalSession()||waiting||poll){toast("Conecte BLE e pare consultas");return;}
        for(BleLink.Characteristic ch:chars)if(ch.c.getService().getUuid().toString().equals(Protocols.shortUuid("fff0"))&&ch.c.getUuid().toString().equals(Protocols.shortUuid("fff7"))&&ch.notifyCap()){
            resetProtocol();mode=0;if(modeView!=null)modeView.setSelection(0);kcqCapture=true;ble.subscribe(ch,false);confirmed="KCQ: aguardando quadros válidos";log("Captura passiva FFF7: leitura sem comandos.");refresh();return;
        }
        toast("Característica FFF7 de captura não encontrada");
    }
    @Override public void passiveCharacteristic(String service,String characteristic,byte[] value){
        if(!kcqCapture||mode!=0||!service.equals(KcqProtocol.SERVICE)||!characteristic.equals(KcqProtocol.RX))return;
        for(byte[] p:kcqDecoder.feed(value)){
            Protocols.Sample s=KcqProtocol.sample(p);
            if(s!=null){confirmed="KCQ: quadros de telemetria válidos";append(s);}
            String gears=KcqProtocol.gear(p);if(!gears.isEmpty()&&!gears.equals(kcqGears)){kcqGears=gears;log(gears);}
        }refresh();
    }
    void renderChars(){if(charList==null)return;charList.removeAllViews();if(chars.isEmpty())note(charList,"Nenhum serviço descoberto");for(int i=0;i<chars.size();i++){int k=i;TextView t=text((i==selectedChar?"✓ ":"")+chars.get(i),11,i==selectedChar?TEAL:MUTED);t.setTextIsSelectable(false);t.setOnClickListener(v->{selectedChar=k;renderChars();refresh();});charList.addView(t);}}
    @Override public void lost(){
        handoffAttempt=false;BleLink.Device retryDev=localTarget;
        boolean verify=localNewPair&&localSession!=null&&localSession.stage==TuyaLocalSession.Stage.PROVISION_BIND&&localSession.credentials.attempted;
        clearLocal();resetProtocol();
        if(verify&&retryDev!=null&&foreground&&!destroyed){
            final long e=localEpoch;
            h.postDelayed(()->{if(e!=localEpoch||destroyed||!foreground||searching()||linkConnected()||ble.connecting())return;
                try{TuyaLocalProtocol.Credentials saved=localVault.load(retryDev.localIdentity);if(saved!=null&&saved.attempted)beginLocal(retryDev,saved,false);}
                catch(Exception ex){toast("Chave local não recuperada; reconexão cancelada.");}
            },1500);
        }
    }
    @Override public void ready(boolean r){if(v4Session!=null){bound=false;if(r){
        final long e=localEpoch;final TuyaV4Session current=v4Session;
        v4Status="Notificações FD50 habilitadas; preparando consulta.";
        h.postDelayed(()->{if(e==localEpoch&&v4Session==current&&ble.hasConnection())current.open();},120);
        refresh();
    }return;}if(localSession!=null){bound=false;if(r){if(localNewPair&&(!foreground||SystemClock.elapsedRealtime()-localTarget.identitySeen>30000)){localFail("Modo de pareamento expirado.");return;}localSession.open(localNewPair);}return;}bound=r;if(r)log("Canal BLE vinculado. Consulte o firmware; protocolo ainda não confirmado.");refresh();}
    String num(double d){return String.format(Locale.US,"%.1f",d);}
    String val(double d,String unit){return Double.isFinite(d)?num(d)+" "+unit:"—";}
    double number(EditText e){double n=Double.parseDouble(e.getText().toString().trim().replace(',','.'));if(!Double.isFinite(n))throw new IllegalArgumentException();return n;}
    double optional(EditText e){return e.getText().toString().trim().isEmpty()?Double.NaN:number(e);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void refresh(){
        if(status!=null)status.setText(connectionShown());
        refreshDp();if(dpAdjustState!=null)refreshAdjustValues();if(dpAdjustState!=null)dpAdjustState.setText(localOnline()?(v4Session!=null?v4Session.lastAdjustment+"\n"+v4Status:v4Status):"Sessão encerrada. Reconecte.");
        if(handoffStatusView!=null){String hs=handoffText();handoffStatusView.setText(hs);handoffStatusView.setVisibility(hs.isEmpty()?View.GONE:View.VISIBLE);}
        if(handoffButton!=null){HandoffService.Status hs=HandoffService.status();handoffButton.setText(hs.active?"Ver dispositivo observado (Tuya)":"Reconectar após usar o Tuya");handoffButton.setEnabled(!handoffStarting&&pendingBluetoothAction==null&&!pickerActive);}
        boolean scanning=searching()||ble!=null&&ble.isScanning();
        if(scanning)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean actual=linkConnected();
        if(linkBadge!=null){linkBadge.setText(actual?(localOnline()?"BLE AUTENTICADO":ble.hasConnection()?"GATT OK":"CONECTADO"):scanning?"BUSCANDO":ble.connecting()||localConnecting||usbConnecting||classic.connecting()?"CONECTANDO":"OFFLINE");linkBadge.setTextColor(actual||scanning?TEAL:MUTED);}
        if(mainSearch!=null){
            mainSearch.setText(scanning?"Parar busca":pendingBluetoothAction!=null?"Aguardando autorização":"Buscar equipamentos");
            mainSearch.setEnabled(pendingBluetoothAction==null&&!pickerActive);
            mainSearch.setAlpha(mainSearch.isEnabled()?1f:.65f);
        }
        if(searchProgress!=null)searchProgress.setVisibility(scanning||pendingBluetoothAction!=null||pickerActive||ble.connecting()?View.VISIBLE:View.INVISIBLE);
        if(searchState!=null)searchState.setText(searchMessage+(scanning?" "+found.size()+" encontrados.":""));
        if(radioState!=null)radioState.setText("Bluetooth "+(ble.bluetoothOn()?"ligado":"desligado/sem permissão")+" • "+(missingBluetoothPermissions(true).length==0?"Permissões OK":"Permissões necessárias"));
        if(disconnectButton!=null)disconnectButton.setVisibility(actual||localConnecting||ble.connecting()||usbConnecting||classic.connecting()||activeTransport.equals("BLE")?View.VISIBLE:View.GONE);
        if(openDeviceButton!=null){openDeviceButton.setVisibility(actual?View.VISIBLE:View.GONE);openDeviceButton.setText(localOnline()?"Abrir monitor Tuya • "+localDps.length()+" parâmetros":"Abrir dispositivo conectado");}
        if(diagnosticResult!=null){
            String step=localOnline()?"Sessão autenticada":ble.hasConnection()?"GATT conectado • autenticação não confirmada":ble.connecting()?"Tentativa BLE em andamento":ble.observedServices()?"Link e serviços foram descobertos, mas agora está desconectado":ble.observedLink()?"Link estabelecido anteriormente; agora desconectado":"Sem link BLE confirmado";
            diagnosticResult.setText(ble.lastTargetName()+"\n"+step+"\n"+(!v4Address.isEmpty()&&v4Address.equalsIgnoreCase(ble.lastAddress())?v4Status+"\n":"")+(ble.familyEvidence().isEmpty()?"":ble.familyEvidence()));
        }
        if(diagnosticReport!=null){String report=bluetoothReport();if(!report.contentEquals(diagnosticReport.getText()))diagnosticReport.setText(report);}
        if(diagnosticDisconnect!=null)diagnosticDisconnect.setEnabled(ble.connecting()||ble.hasConnection()||localConnecting);
        if(diagnosticRetry!=null)diagnosticRetry.setEnabled(!ble.connecting()&&!linkConnected()&&!localConnecting&&pendingBluetoothAction==null&&!pickerActive&&!usbConnecting&&!classic.connecting()&&BluetoothAdapter.checkBluetoothAddress(ble.lastAddress()));
        if(diagnosticIdentity!=null)diagnosticIdentity.setEnabled(ble.hasConnection()&&!hasLocalSession());
        if(diagnosticAdvanced!=null)diagnosticAdvanced.setEnabled(ble.hasConnection());
        if(gattHintView!=null)gattHintView.setText(gattHints);if(identityView!=null)identityView.setText(identityText());if(ebikeView!=null)ebikeView.setText(ebikeText());if(batteryCellsView!=null)batteryCellsView.setText(batteryCells);
        if(protocolState!=null)protocolState.setText(confirmed+(waiting?" • aguardando resposta":""));
        if(fw!=null)fw.setText("Firmware: "+firmware);
        if(summary!=null){long age=lastSample==0?0:android.os.SystemClock.elapsedRealtime()-lastSample;summary.setText(latest==null?"Sem telemetria":latest.source+"  •  "+(age>2500?"DADOS ANTIGOS — "+(age/1000)+" s":age+" ms atrás"));}
        if(kpi!=null){Protocols.Sample s=latest;kpi.setText(s==null?"Tensão —\nCorrente bateria —\nCorrente motor —\nTemperatura —\nVelocidade —": "Tensão    "+val(s.voltage,"V")+"\nCorrente bateria    "+val(s.batteryA,"A")+"\nCorrente motor    "+val(s.motorA,"A")+"\nTemperatura    "+val(s.temp,"°C")+"\nVelocidade    "+val(s.speed,"km/h")+"\nRPM mecânico    "+val(s.rpm,"rpm")+"\nERPM    "+val(s.erpm,"erpm")+"\nBateria    "+val(s.battery,"%")+"\nFalha    "+(s.fault<0?"—":s.fault));}
        if(alarmText!=null)alarmText.setText(lastAlarm);
        if(queryButton!=null)queryButton.setEnabled(transportReady()&&!waiting&&mode!=4);
        if(pollButton!=null){pollButton.setEnabled(poll||transportReady()&&mode!=3&&mode!=4&&mode<EbikeProtocols.BAFANG&&!waiting);pollButton.setText(poll?"Parar leitura":"Iniciar leitura de telemetria");}
        if(bindButton!=null)bindButton.setEnabled(ble!=null&&ble.hasConnection()&&!ble.tuyaSession()&&mode!=0&&mode<EbikeProtocols.BAFANG&&!waiting);
        if(readButton!=null)readButton.setEnabled(!hasLocalSession()&&selectedChar>=0&&selectedChar<chars.size()&&chars.get(selectedChar).read());
        if(subButton!=null)subButton.setEnabled(!hasLocalSession()&&selectedChar>=0&&selectedChar<chars.size()&&chars.get(selectedChar).notifyCap());
        if(labStatus!=null)labStatus.setText(labVerified?"Emulador confirmado • faixa 0–"+labMaxDeciA/10+" A • "+(labA<0?"sem leitura":num(labA/10.0)+" A / "+num(labS/10.0)+" km/h"):"Identificação necessária");
        if(labRead!=null)labRead.setEnabled(labVerified&&!waiting&&transportReady());
        if(labApply!=null)labApply.setEnabled(labVerified&&labA>=0&&!waiting&&transportReady());
        if(adjustStatus!=null)adjustStatus.setText(adjustment+(originalLimits==null?"":"\nOriginal: "+num(originalLimits.maxKmh())+" km/h | "+num(originalLimits.values[9])+" A bateria | "+num(originalLimits.values[1]*100)+"% motor")+(currentLimits==null?"":"\nAtual: "+num(currentLimits.maxKmh())+" km/h | "+num(currentLimits.values[9])+" A | "+num(currentLimits.values[1]*100)+"%")+(stationary()?"\nImobilidade confirmada":"\nAguardando imobilidade"));
        if(limitsRead!=null)limitsRead.setEnabled(vescSupported()&&!waiting);
        if(limitsApply!=null)limitsApply.setEnabled(vescSupported()&&originalLimits!=null&&currentLimits!=null&&!waiting&&stationary());
        if(limitsRestore!=null)limitsRestore.setEnabled(vescSupported()&&originalLimits!=null&&currentLimits!=null&&!waiting&&stationary());
        if(m365Status!=null)m365Status.setText(parkingSupported()?(parkingTarget>=0?"Aguardando releitura da trava":parking==0?"Estado lido: liberado":parking==1?"Estado lido: bloqueado":"Estado desconhecido")+(stationary()?" • parado":" • aguarde telemetria"):"M365 DRV 1.3.4 não identificado");
        if(parkingOn!=null)parkingOn.setEnabled(parkingSupported()&&!waiting&&parking==0&&stationary());
        if(parkingOff!=null)parkingOff.setEnabled(parkingSupported()&&!waiting&&parking==1&&stationary());
        if(hiboyStatus!=null)hiboyStatus.setText(mode==4?adjustment:"Selecione perfil Hiboy e vincule F1F0");
        if(hiboyApply!=null)hiboyApply.setEnabled(mode==4&&service==3&&!usbDirect()&&transportReady()&&!waiting);
        if(simStatus!=null)simStatus.setText(!sim.running?"Simulação desligada":String.format(Locale.US,"SIM • %.1f km/h | %.1f A | %.1f °C\n%s • %s",sim.speed,sim.i,sim.t,sim.fault?"FALHA TRAVADA":sim.locked?"BLOQUEIO VIRTUAL":sim.ramp?"RAMPA":"LIVRE",sim.still>=1.5?"Imóvel confirmado":"Aguardando imobilidade"));
        if(calcText!=null&&tab==2)try{double s=number(simSpeed);double rpm=Protocols.rpm(s,wheel,gear);calcText.setText(String.format(Locale.US,"%.0f RPM mecânico / %.0f ERPM (cálculo)",rpm,rpm*poles));}catch(Exception e){calcText.setText("Informe velocidade válida");}
        if(logView!=null){StringBuilder b=new StringBuilder();int skip=Math.max(0,logs.size()-180),i=0;for(String line:logs){if(i++>=skip)b.append(line).append('\n');}logView.setText(b);}
    }
    void exportCsv(){StringBuilder b=new StringBuilder("timestamp_ms,source,voltage_v,battery_current_a,motor_current_a,temperature_c,motor_temperature_c,rpm,erpm,speed_kmh,battery_pct,fault\n");for(Protocols.Sample s:samples)b.append(s.at).append(',').append(s.source).append(',').append(csv(s.voltage)).append(',').append(csv(s.batteryA)).append(',').append(csv(s.motorA)).append(',').append(csv(s.temp)).append(',').append(csv(s.tempMotor)).append(',').append(csv(s.rpm)).append(',').append(csv(s.erpm)).append(',').append(csv(s.speed)).append(',').append(csv(s.battery)).append(',').append(s.fault<0?"":s.fault).append('\n');export("voltbench-ensaio.csv","text/csv",b.toString());}
    String csv(double a){return Double.isFinite(a)?String.format(Locale.US,"%.3f",a):"";}
    void exportJson(){try{JSONObject j=new JSONObject();j.put("app","WS Patinete 4.7.1");j.put("relatorio_ble_ultimo_alvo",bluetoothReport());j.put("handoff_alvo_confirmado",handoffSelectedAddress);j.put("handoff_nome_confirmado",handoffSelectedName);j.put("identidade_sig",new JSONObject(identityFields));j.put("celulas_jbd",batteryCells);j.put("marchas_kcq",kcqGears);j.put("ebike_config_observada",new JSONObject(ebikeConfig));j.put("endereco_busca_focada",focusedAddress);j.put("seletor_android",pickerLastResult);j.put("seletor_endereco",pickerAddress);j.put("local_autenticado",localOnline());j.put("local_dp_lidos",localDps);j.put("etapa_conexao_ble",ble.connectionStage());j.put("detalhe_conexao_ble",ble.connectionDetail());j.put("ultimo_endereco_ble",ble.lastAddress());j.put("ultimo_status_gatt",ble.lastGattStatus());j.put("perfis_parametros",new JSONArray(parameterProfiles));j.put("toques_busca",buttonPresses);j.put("busca_mensagem",searchMessage);j.put("android_sdk",Build.VERSION.SDK_INT);j.put("celular",Build.MANUFACTURER+" "+Build.MODEL);
        j.put("bluetooth_ligado",ble.bluetoothOn());j.put("busca_permissoes_faltantes",new JSONArray(Arrays.asList(missingBluetoothPermissions(true))));j.put("localizacao_servico_ligado",locationOn());j.put("busca_estado",ble.scanDetail());j.put("busca_etapas",lastSearchEvidence);j.put("anuncios_eventos",ble.scanEvents());j.put("busca_contagem",found.size());
        JSONArray discovered=new JSONArray();for(BleLink.Device d:found){JSONObject item=new JSONObject();item.put("nome",d.name);item.put("endereco",d.address);item.put("origem",d.source);item.put("tipo",d.type);item.put("rssi",d.rssi==Integer.MIN_VALUE?JSONObject.NULL:d.rssi);item.put("ad",d.adv);item.put("metadados_scan",d.scanMeta);item.put("uuids_anuncio",d.advertised);item.put("anuncio_ble_conectavel",d.bleSeen&&d.connectable);item.put("pareado",d.bonded);item.put("tuya_indicios",TuyaFingerprint.label(d.tuyaBits));discovered.put(item);}j.put("descobertos",discovered);j.put("tipo","Diagnóstico local; NÃO é backup integral da ECU");j.put("firmware",firmware);j.put("estado",confirmed);j.put("transporte",activeTransport);j.put("modo",MODES[mode]);j.put("roda_pol",wheel);j.put("relacao",gear);j.put("pares_polos",poles);j.put("log",new JSONArray(logs));JSONArray ps=new JSONArray();for(String p:profiles)ps.put(new JSONObject(p));j.put("fichas",ps);JSONArray uu=new JSONArray();for(BleLink.Characteristic ch:chars)uu.put(ch.toString());j.put("gatt",uu);j.put("ajuste",adjustment);j.put("trava_m365_lida",parking);if(originalLimits!=null)j.put("vesc_limites_originais_hex",Protocols.hex(originalLimits.readback()));if(currentLimits!=null)j.put("vesc_limites_atuais_hex",Protocols.hex(currentLimits.readback()));if(labA>=0){j.put("emulador_corrente_deciA",labA);j.put("emulador_velocidade_decikmh",labS);}export("voltbench-diagnostico.json","application/json",j.toString(2));}catch(Exception e){toast("Falha ao exportar");}}
    void export(String name,String mime,String content){if(exportData!=null){toast("Conclua exportação anterior");return;}exportData=content.getBytes(StandardCharsets.UTF_8);exportMime=mime;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType(mime);i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,name);try{startActivityForResult(i,18);}catch(Exception e){exportData=null;toast("Seletor de arquivos indisponível");}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);
        if(req==REQ_ENABLE_BT){
            if(result==RESULT_OK){h.postDelayed(new Runnable(){int attempts=0;public void run(){if(pendingBluetoothAction==null||destroyed)return;if(ble.bluetoothOn())continueBluetooth();else if(++attempts<8)h.postDelayed(this,300);else{pendingBluetoothAction=null;searchMessage="Bluetooth não ativado";state(searchMessage);}}},300);}
            else{pendingBluetoothAction=null;searchMessage="Bluetooth não ativado";state(searchMessage);}return;
        }
        if(req==REQ_LOCATION){if(locationOn())continueBluetooth();else{pendingBluetoothAction=null;searchMessage="Localização permanece desligada";state(searchMessage);}return;}
        if(req==pickerRequest&&pickerRequest!=0){systemPickerResult(result,data);return;}
        if(req==REQ_IMPORT_V4){String address=importV4Address;importV4Address=null;if(address!=null&&result==RESULT_OK&&data!=null&&data.getData()!=null)readV4Import(data.getData(),address);return;}
        if(req==REQ_DP_MAP){long epoch=dpMapImportEpoch;dpMapImportEpoch=-1;if(result==RESULT_OK&&data!=null&&data.getData()!=null)readDpMap(data.getData(),epoch);return;}
        if(req==REQ_IMPORT_PROFILE){if(result==RESULT_OK&&data!=null&&data.getData()!=null)readProfileImport(data.getData());return;}
        if(req==18){byte[] bytes=exportData;exportData=null;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&bytes!=null){Uri uri=data.getData();fileWorker.execute(()->{try(OutputStream o=getContentResolver().openOutputStream(uri)){if(o==null)throw new IOException("Arquivo indisponível");o.write(bytes);h.post(()->{if(!destroyed)toast("Arquivo exportado");});}catch(Exception e){h.post(()->{if(!destroyed)toast("Falha de exportação: "+e.getMessage());});}});}}}
    @Override protected void onStop(){super.onStop();
        if(localConnecting&&v4Credentials!=null){
            final long ticket=++v4BackgroundToken;final long epoch=localEpoch;
            h.postDelayed(()->{if(!foreground&&ticket==v4BackgroundToken&&epoch==localEpoch&&localConnecting&&v4Credentials!=null){
                if(v4Session!=null)v4Session.fail("FD50: tentativa encerrada porque o aplicativo ficou em segundo plano.");
                else {v4Status="Tentativa cancelada em segundo plano antes do link.";localFail(v4Status);}
            }},25000);
        }
        h.removeCallbacks(saveDraftTask);saveDraft();poll=false;dpAuto=false;still.clear();if(waiting)disconnectAll();if(HandoffService.status().active||handoffStarting)handoffAway=true;if(searching()){searchFlow.stop();searchMessage="Busca pausada ao sair do app; volte e busque novamente.";state(searchMessage);}}
    @Override protected void onResume(){super.onResume();foreground=true;v4BackgroundToken++;if(handoffAway){handoffAway=false;handoffReturnUntil=SystemClock.elapsedRealtime()+10000;}if(ble!=null)refresh();Runnable action=handoffResumeAction;handoffResumeAction=null;if(action!=null)h.post(()->whenHandoffForeground(action));}
    @Override protected void onPause(){
        foreground=false;if(v4Session!=null)v4Session.cancelPendingSetting();
        // An authenticated FD50 existing binding may be interrupted by an Android system dialog.
        // No new binding or actuator write is permitted during this grace period.
        if(localConnecting&&localNewPair)disconnectAll();
        super.onPause();
    }
    @Override protected void onDestroy(){destroyed=true;h.removeCallbacks(tick);disconnectAll();unregisterReceiver(usbReceiver);worker.shutdown();fileWorker.shutdown();super.onDestroy();}
    final class ChartView extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);ChartView(){super(MainActivity.this);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),hh=getHeight(),top=dp(48),bottom=hh-dp(12);c.drawColor(BG);p.setColor(0xff314353);p.setStrokeWidth(dp(1));for(int k=0;k<5;k++){float y=top+(bottom-top)*k/4;c.drawLine(dp(8),y,w-dp(8),y,p);}
            int n=Math.min(samples.size(),180);if(n<2){p.setColor(MUTED);p.setTextSize(dp(13));c.drawText("Aguardando amostras",dp(12),top+dp(24),p);return;}
            int[] colors={0xff6aa9ff,RED,AMBER};String[] labels={"V","A bateria","°C"};for(int series=0;series<3;series++){double max=1;for(int j=0;j<n;j++){double v=metric(samples.get(samples.size()-n+j),series);if(Double.isFinite(v))max=Math.max(max,Math.abs(v));}p.setColor(colors[series]);p.setTextSize(dp(11));c.drawText(labels[series]+" ±"+num(max),dp(8),dp(13+series*12),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));Path path=new Path();boolean begun=false;for(int j=0;j<n;j++){double v=metric(samples.get(samples.size()-n+j),series);if(!Double.isFinite(v)){begun=false;continue;}float x=dp(8)+(w-dp(16))*j/(n-1),y=(top+bottom)/2-(float)(v/max)*(bottom-top)/2;if(!begun){path.moveTo(x,y);begun=true;}else path.lineTo(x,y);}c.drawPath(path,p);p.setStyle(Paint.Style.FILL);}
        }
        double metric(Protocols.Sample s,int i){return i==0?s.voltage:i==1?s.batteryA:s.temp;}
    }
}
