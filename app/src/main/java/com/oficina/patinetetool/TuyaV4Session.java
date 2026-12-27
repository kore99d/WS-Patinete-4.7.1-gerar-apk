package com.oficina.patinetetool;

import java.util.*;

/** Restore an existing authorized FD50 v4 binding. Never provision. Restricted, schema-confirmed settings only; motion-sensitive settings require fresh zero speed plus operator confirmation. */
final class TuyaV4Session {
    interface Port {
        boolean send(List<byte[]> chunks);
        void later(Runnable r,long ms);
        void state(String message);
        void points(List<TuyaLocalProtocol.Point> points);
        void authenticated(String firmware);
        void failed(String message);
        default boolean allowSetting(){return true;}
    }
    enum Stage { IDLE, INFO, PAIR, ONLINE, FAILED, CLOSED }
    final Port port;
    final TuyaV4Protocol.Credentials creds;
    final boolean v2;final int loginFlag,sessionFlag;
    final TuyaV4Protocol.Receiver receiver=new TuyaV4Protocol.Receiver();
    Stage stage=Stage.IDLE;
    int next=1,pending,generation,queryTicket,lastRx;
    boolean queryPending;
    int writeSeq,writeSn,dpSn,writeTicket;
    String lastAdjustment="Nenhum ajuste solicitado nesta sessão.";
    TuyaDpDefinition writeDef;
    String writeRaw;
    boolean writeAck,writeObserved;
    final Map<Integer,TuyaLocalProtocol.Point> observed=new HashMap<>();
    final Map<Integer,Long> observedMs=new HashMap<>();
    TuyaDpDefinition queuedDef,queuedSpeed;
    String queuedRaw,queuedBefore;
    long queuedAt;
    int prepareTicket;
    static final long FRESH_SPEED_MS=5000;
    long nowMs(){return System.nanoTime()/1000000;}
    boolean recent(int id,long maxAge){Long at=observedMs.get(id);return at!=null&&nowMs()>=at&&nowMs()-at<=maxAge;}
    boolean stationaryNow(TuyaDpDefinition speed){
        if(speed==null||!speed.code.equals("speed")||speed.type!=2||speed.writable||!speed.defaultConversion||!speed.unit.equalsIgnoreCase("km/h"))return false;
        TuyaLocalProtocol.Point p=observed.get(speed.id);
        return p!=null&&p.type==2&&p.value.equals("0")&&recent(speed.id,FRESH_SPEED_MS);
    }
    boolean preparing(){return queuedDef!=null;}
    void cancelPrepare(){prepareTicket++;queuedDef=queuedSpeed=null;queuedRaw=queuedBefore=null;queuedAt=0;}
    void cancelPendingSetting(){if(preparing()){cancelPrepare();adjustmentState("Preparação cancelada. Nenhum ajuste enviado.");}}
    boolean prepareSetting(TuyaDpDefinition def,String raw,TuyaDpDefinition speed,boolean confirmedStopped){
        if(!online()||writing()||preparing()||!port.allowSetting()||def==null||!def.permits(raw))return false;
        if(def.needsStationary()&&(!confirmedStopped||speed==null))return false;
        if(def.needsStationary()&&recent(speed.id,FRESH_SPEED_MS)&&!stationaryNow(speed)){adjustmentState("Veículo em movimento ou velocidade inválida. Nenhum ajuste enviado.");return false;}
        TuyaLocalProtocol.Point before=observed.get(def.id);
        if(before==null||before.type!=def.type||!def.displayValueValid(before.value))return false;
        // When data are fresh, apply immediately. Otherwise request a single preflight
        // and wait for a fresh, authenticated speed and unchanged setting report.
        if(!queryPending&&(def.safeDisplayWrite()||recent(def.id,30000))&&(!def.needsStationary()||stationaryNow(speed)))
            return writeMapped(def,raw,speed,confirmedStopped);
        queuedDef=def;queuedRaw=raw;queuedBefore=before.value;queuedSpeed=speed;queuedAt=nowMs();
        int ticket=++prepareTicket;adjustmentState("Aguardando leituras recentes para aplicar. Mantenha o veículo parado.");
        if(!queryPending)query();
        port.later(()->{if(online()&&preparing()&&prepareTicket==ticket){cancelPrepare();adjustmentState("Sem confirmação de precondições. Nenhum ajuste enviado.");}},12000);
        return true;
    }
    void checkPrepared(){
        if(!preparing())return;
        if(!online()||!port.allowSetting()){cancelPrepare();return;}
        TuyaLocalProtocol.Point current=observed.get(queuedDef.id);
        if(current==null||current.type!=queuedDef.type||!current.value.equals(queuedBefore)){cancelPrepare();adjustmentState("Parâmetro mudou durante a preparação. Nenhum ajuste enviado.");return;}
        if(queuedDef.needsStationary()&&!stationaryNow(queuedSpeed)){
            if(queuedSpeed!=null&&recent(queuedSpeed.id,FRESH_SPEED_MS)){cancelPrepare();adjustmentState("Movimento ou velocidade inválida detectados. Nenhum ajuste enviado.");}
            return;
        }
        if(!recent(queuedDef.id,30000)||queryPending)return;
        TuyaDpDefinition def=queuedDef,speed=queuedSpeed;String raw=queuedRaw;
        cancelPrepare();
        if(!writeMapped(def,raw,speed,true))adjustmentState("Precondições mudaram; nenhum ajuste enviado.");
    }
    boolean writing(){return writeDef!=null;}
    void adjustmentState(String message){lastAdjustment=message;event(message);port.state(message);}
    void finishWrite(String message){
        writeTicket++;writeDef=null;writeRaw=null;writeAck=false;writeObserved=false;writeSeq=writeSn=0;
        adjustmentState(message);
    }
    boolean writeDisplay(TuyaDpDefinition def,String raw){
        return def!=null&&def.safeDisplayWrite()&&writeMapped(def,raw,null,false);
    }
    boolean writeMapped(TuyaDpDefinition def,String raw,TuyaDpDefinition speed,boolean confirmedStopped){
        if(!online()||queryPending||writing()||preparing()||!port.allowSetting()||def==null||!def.permits(raw)||!def.safeDisplayWrite()&&!recent(def.id,30000))return false;
        if(def.needsStationary()&&(!confirmedStopped||!stationaryNow(speed)))return false;
        TuyaLocalProtocol.Point before=observed.get(def.id);
        if(before==null||before.type!=def.type||!def.displayValueValid(before.value))return false;
        writeSeq=next;writeSn=++dpSn;if(writeSn==0)writeSn=++dpSn;writeDef=def;writeRaw=raw;writeAck=false;writeObserved=false;
        event("Escrita DP "+def.id+" tipo "+def.type+": "+before.value+" -> "+raw+" | SN de dados "+writeSn+" | sequência BLE "+writeSeq);
        if(!send(sessionFlag,TuyaV4Protocol.DP_WRITE,0,TuyaV4Protocol.mappedWrite(writeSn,def,raw),sessionKey))return false;
        int ticket=++writeTicket;
        adjustmentState("Ajuste DP "+def.id+" enviado à fila; aguardando ACK SN "+writeSn+" e releitura.");
        port.later(()->{if(online()&&writing()&&ticket==writeTicket)finishWrite("Ajuste sem confirmação completa: "+(writeAck?"ACK recebido":"sem ACK")+"; "+(writeObserved?"valor alvo observado":"valor alvo não observado")+". Nenhuma repetição automática.");},6000);
        return true;
    }
    void noteWriteReport(List<TuyaLocalProtocol.Point> points){
        for(TuyaLocalProtocol.Point p:points){
            observed.put(p.id,p);observedMs.put(p.id,nowMs());
            if(writing()&&p.id==writeDef.id&&p.type==writeDef.type){writeObserved=p.value.equals(writeRaw);event("Releitura DP "+p.id+": "+p.value+(writeObserved?" (alvo observado)":" (divergente do alvo)"));}
        }
        if(writing()&&writeAck&&writeObserved)finishWrite("Ajuste confirmado por resposta e relatório do equipamento.");
        checkPrepared();
    }
    int invalidFrames, fragmentsReceived, framesReceived, framesSent, lastFlag=-1, lastCommand=-1;
    int validFrames,pkcsFrames;String lastPadding="—";
    String peerInfo="não recebida", lastIssue="", failure="";
    final long started=System.nanoTime();
    final ArrayDeque<String> events=new ArrayDeque<>();
    void event(String s){
        if(events.size()>=32)events.removeFirst();
        events.addLast(((System.nanoTime()-started)/1000000L)+" ms: "+s);
    }
    String evidence(){
        return "Etapa de aplicação: "+stage+"\nCanal de autenticação: "+(v2?"Security V2 (0E/0F)":"clássico (04/05)")+"\nFragmentos RX: "+fragmentsReceived+" • envelopes RX: "+framesReceived+" • enviados à fila: "+framesSent+
            "\nFragmentos rejeitados: "+receiver.rejected+" • envelopes inválidos: "+invalidFrames+
            "\nQuadros com AES/CRC válidos: "+validFrames+" • preenchimento PKCS aceito: "+pkcsFrames+" • último preenchimento: "+lastPadding+
            "\nVersão de quadro RX: "+(receiver.observedVersion<0?"—":receiver.observedVersion)+
            " • flag de segurança RX: "+(lastFlag<0?"—":String.format(Locale.ROOT,"0x%02X",lastFlag))+
            " • último comando RX validado: "+(lastCommand<0?"—":String.format(Locale.ROOT,"0x%04X",lastCommand))+
            "\nÚltimo ajuste: "+lastAdjustment+"\nAjuste: "+(preparing()?"preparando":writing()?"aguardando confirmação":"sem ajuste pendente")+
            "\nDEVICE_INFO: "+peerInfo+
            "\nÚltimo erro de quadro: "+(lastIssue.isEmpty()?(receiver.lastIssue.isEmpty()?"—":receiver.lastIssue):lastIssue)+
            (failure.isEmpty()?"":"\nFalha da sessão: "+failure)+
            "\nCronologia FD50 (sem conteúdo de autenticação):\n"+String.join("\n",events);
    }
    byte[] sessionKey;
    String firmware="";
    TuyaV4Session(Port port,TuyaV4Protocol.Credentials creds){this(port,creds,false);}
    TuyaV4Session(Port port,TuyaV4Protocol.Credentials creds,boolean v2){
        if(v2&&!creds.hasSecKey())throw new IllegalArgumentException("Security V2 exige sec_key.");
        this.port=port;this.creds=creds;this.v2=v2;loginFlag=v2?14:4;sessionFlag=v2?15:5;
    }
    boolean online(){return stage==Stage.ONLINE;}
    void clear(){generation++;queryTicket++;queryPending=false;writeTicket++;writeDef=null;writeRaw=null;writeAck=writeObserved=false;writeSeq=writeSn=0;dpSn=0;observed.clear();observedMs.clear();cancelPrepare();receiver.clear();if(sessionKey!=null)Arrays.fill(sessionKey,(byte)0);sessionKey=null;}
    void close(){clear();stage=Stage.CLOSED;}
    void fail(String why){if(stage==Stage.CLOSED||stage==Stage.FAILED)return;failure=why;event("Falha em "+stage+": "+why);clear();stage=Stage.FAILED;port.failed(why);}
    void timeout(Stage expected){
        int g=++generation;port.later(()->{if(g==generation&&stage==expected)fail("FD50: prazo esgotado em "+expected+(!lastIssue.isEmpty()?". "+lastIssue+".":". Sem resposta autenticada."));},20000);
    }
    boolean send(int flag,int command,int reply,byte[] data,byte[] key){
        try{
            int seq=next++;if(reply==0)pending=seq;
            byte[] env=TuyaLocalProtocol.envelope(flag,seq,reply,command,data,key,TuyaLocalProtocol.random(16));
            List<byte[]> chunks=TuyaV4Protocol.chunks(env,seq);
            event(String.format(Locale.ROOT,"TX cmd 0x%04X, flag 0x%02X, %d fragmentos",command,flag,chunks.size()));
            if(!port.send(chunks)){fail("FD50: fila BLE não aceitou mensagem.");return false;}
            if(stage==Stage.CLOSED||stage==Stage.FAILED)return false;
            framesSent++;
            return true;
        }catch(Exception e){fail("FD50: falha ao preparar mensagem.");return false;}
    }
    void open(){
        if(stage!=Stage.IDLE)return;stage=Stage.INFO;event("Notificações habilitadas; iniciando DEVICE_INFO.");
        port.state("FD50 "+(v2?"Security V2":"clássico")+": verificando vínculo existente (DEVICE_INFO).");
        if(send(loginFlag,0,0,new byte[]{0,20},creds.login(v2)))timeout(Stage.INFO);
    }
    void query(){
        if(!online()||queryPending||(writing()&&!writeAck))return;queryPending=true;
        if(send(sessionFlag,3,0,new byte[0],sessionKey)){
            int t=++queryTicket;port.later(()->{if(online()&&queryPending&&queryTicket==t){queryPending=false;port.state("FD50 autenticado; consulta sem relatório de dados.");}},4000);
        }
    }
    void receive(byte[] chunk){
        if(stage!=Stage.INFO&&stage!=Stage.PAIR&&!online())return;
        fragmentsReceived++;
        int rejectedBefore=receiver.rejected;
        byte[] env=receiver.feed(chunk);
        if(receiver.rejected>rejectedBefore){event("Fragmento rejeitado: "+receiver.lastIssue);lastIssue=receiver.lastIssue;}
        if(env==null)return;
        framesReceived++;
        int flag=env[0]&255,expected=stage==Stage.INFO?loginFlag:sessionFlag;
        lastFlag=flag;event(String.format(Locale.ROOT,"RX envelope, flag 0x%02X, %d bytes",flag,env.length));
        if(flag!=expected){
            lastIssue="Flag de segurança não esperada: "+flag;
            if(stage!=Stage.ONLINE&&(flag==4||flag==5||flag==14||flag==15||flag==6)){fail("FD50: resposta em canal diferente ("+flag+"); não será feita troca automática de chaves.");}
            return;
        }
        TuyaLocalProtocol.Frame frame;
        try{frame=TuyaLocalProtocol.decodeFd50(env,expected,stage==Stage.INFO?creds.login(v2):sessionKey);}
        catch(TuyaLocalProtocol.DecodeException e){invalidFrames++;lastIssue=e.code+": "+e.getMessage();event(lastIssue);return;}
        catch(java.security.GeneralSecurityException e){invalidFrames++;lastIssue="AES: operação criptográfica recusada";event(lastIssue);return;}
        catch(RuntimeException e){invalidFrames++;lastIssue="Quadro: erro de processamento interno";event(lastIssue);return;}
        validFrames++;if(frame.padding==TuyaLocalProtocol.Padding.PKCS)pkcsFrames++;
        lastPadding=frame.padding+" ("+frame.paddingBytes+" bytes)";lastIssue="";
        lastCommand=frame.command;event(String.format(Locale.ROOT,"RX validado: cmd 0x%04X, payload %d bytes, padding %s",frame.command,frame.data.length,lastPadding));
        if(lastRx!=0&&Integer.compareUnsigned(frame.sequence,lastRx)<=0){lastIssue="Sequência repetida/desordenada";event(lastIssue);return;}
        byte[] d=frame.data;
        if(stage==Stage.INFO){
            if(frame.command!=0||frame.reply!=pending){lastIssue="INFO: quadro válido, mas comando/ACK não corresponde à solicitação";event(lastIssue);return;}
            peerInfo="payload "+d.length+" bytes"+(d.length>=6?", versão "+(d[2]&255)+"."+(d[3]&255)+", flags "+String.format(Locale.ROOT,"0x%02X",d[4]&255)+", vínculo "+(d[5]&255):"");
            int minor=d.length>=4?d[3]&255:-1;
            if(d.length<77||d[2]!=4||(v2?(minor<7||minor>8):minor!=2)){fail("FD50: formato/versão de DEVICE_INFO não validado.");return;}
            boolean enabled=(d[54]&4)!=0;
            if(v2?!enabled:enabled){fail("FD50: DEVICE_INFO não confirma o canal de segurança selecionado.");return;}
            if((d[4]&8)!=0){fail("FD50: firmware exige etapa adicional de autenticação por certificado; nenhuma tentativa de contorno.");return;}
            if(d.length>=88&&(d[87]&128)!=0&&(d[54]&1)==0){fail("FD50: firmware exige criptografia de enlace Android; vínculo de enlace não confirmado.");return;}
            peerInfo+=", Security V2 "+(enabled?"ativo":"inativo");
            if(d[5]!=1){fail("FD50: equipamento não está vinculado; nenhum pareamento novo autorizado.");return;}
            if(!Arrays.equals(Arrays.copyOfRange(d,55,77),creds.virtualId())){fail("FD50: ID virtual do equipamento não corresponde ao perfil importado.");return;}
            lastRx=frame.sequence;
            firmware=(d[0]&255)+"."+(d[1]&255)+" • Tuya BLE 4."+minor+(v2?" Security V2":"");
            sessionKey=creds.session(Arrays.copyOfRange(d,6,12),v2);stage=Stage.PAIR;
            port.state("FD50: vínculo e ID confirmados; verificando sessão (PAIR).");
            if(send(sessionFlag,1,0,creds.pair(),sessionKey))timeout(Stage.PAIR);
        }else if(stage==Stage.PAIR){
            if(frame.command!=1||frame.reply!=pending){lastIssue="PAIR: quadro válido, mas comando/ACK não corresponde à solicitação";event(lastIssue);return;}
            if(d.length!=1||d[0]!=2){fail("FD50: sessão recusada ou vínculo anterior não confirmado; tamanho da resposta "+d.length+(d.length==1?", código "+(d[0]&255):"")+".");return;}
            lastRx=frame.sequence;generation++;dpSn=0;stage=Stage.ONLINE;event("Vínculo existente autenticado.");port.authenticated(firmware);query();
        }else if(online()){
            lastRx=frame.sequence;
            if(frame.command==TuyaV4Protocol.DP_WRITE&&writing()&&frame.reply==writeSeq){
                if(!TuyaV4Protocol.writeAckMatches(d,writeSn)){event("Resposta de escrita não correlacionada: esperava SN "+writeSn+", comprimento "+d.length);return;}
                if(d[5]!=0){finishWrite("Equipamento recusou o ajuste: status "+(d[5]&255)+".");return;}
                writeAck=true;event("ACK de escrita válido: SN "+writeSn+", status 0");
                if(writeObserved)finishWrite("Ajuste confirmado por resposta e relatório do equipamento.");
                else {adjustmentState("Ajuste: ACK aceito; aguardando valor efetivamente lido.");query();}
                return;
            }
            if(frame.command==3&&frame.reply==pending){if(d.length>0&&d[0]!=0){queryPending=false;port.state("FD50 autenticado; consulta recusada.");}return;}
            if(frame.reply!=0)return;
            try{
                // Only answer authenticated, correlated protocol maintenance requests.
                if((frame.command==0x8011||frame.command==0x8012)&&d.length==0){
                    send(sessionFlag,frame.command,frame.sequence,TuyaV4Protocol.timeResponse(frame.command,System.currentTimeMillis(),TimeZone.getDefault()),sessionKey);
                    return;
                }
                List<TuyaLocalProtocol.Point> points;byte[] ack;
                if(frame.command==0x8006||frame.command==0x8007){
                    ack=TuyaV4Protocol.reportAck(d);
                    points=TuyaV4Protocol.points(d,frame.command==0x8006?7:TuyaV4Protocol.datedReportOffset(d));
                }else if(frame.command==0x8001){points=TuyaLocalProtocol.points(d,0);ack=new byte[0];}
                else return;
                if(points.isEmpty())return;
                if(ack==null||send(sessionFlag,frame.command,frame.sequence,ack,sessionKey)){queryPending=false;queryTicket++;port.points(points);noteWriteReport(points);}
            }catch(IllegalArgumentException e){port.state("FD50 autenticado; relatório não interpretado. Nenhum ajuste enviado.");}
        }
    }
}
