package com.oficina.patinetetool;

import java.util.*;

/** Local classic v3 state machine. Report success only after authenticated PAIR reply.
 * Provisioning is explicit, on the advertised unbound identity; verify on a new GATT link.
 * No DP write command is exposed. */
final class TuyaLocalSession {
    interface Port {
        boolean send(List<byte[]> chunks);
        void later(Runnable action,long ms);
        boolean save(TuyaLocalProtocol.Credentials c);
        void reconnect();
        void state(String message);
        void points(List<TuyaLocalProtocol.Point> points);
        void authenticated(String firmware);
        void failed(String message);
    }
    enum Stage { IDLE, PROVISION_INFO, PROVISION_BIND, VERIFY_INFO, VERIFY_PAIR, ONLINE, FAILED, CLOSED }
    final Port port;
    TuyaLocalProtocol.Credentials credentials;
    final TuyaLocalProtocol.Receiver receiver=new TuyaLocalProtocol.Receiver();
    Stage stage=Stage.IDLE;
    int next=1, pending, generation;
    byte[] sessionKey;
    boolean queryPending;
    String firmware="";
    TuyaLocalSession(Port port,TuyaLocalProtocol.Credentials credentials){this.port=port;this.credentials=credentials;}
    boolean online(){return stage==Stage.ONLINE;}
    void close(){generation++;stage=Stage.CLOSED;receiver.clear();sessionKey=null;}
    void fail(String e){if(stage==Stage.CLOSED||stage==Stage.FAILED)return;generation++;stage=Stage.FAILED;sessionKey=null;receiver.clear();port.failed(e);}
    void timeout(Stage expected,long ms){final int g=++generation;port.later(()->{if(g==generation&&stage==expected)fail("Tempo esgotado • "+expected+"; não houve confirmação.");},ms);}
    boolean send(int flag,int command,int reply,byte[] data,byte[] key){
        try{int s=next++;byte[] env=TuyaLocalProtocol.envelope(flag,s,reply,command,data,key,TuyaLocalProtocol.random(16));if(reply==0)pending=s;
            if(!port.send(TuyaLocalProtocol.chunks(env))){fail("Fila BLE não aceitou mensagem local.");return false;}return true;
        }catch(Exception e){fail("Falha na construção da mensagem local.");return false;}
    }
    void open(boolean newPair){
        if(stage!=Stage.IDLE)return;
        if(newPair){
            if(credentials.attempted){fail("Pareamento anterior incerto: somente verificar a chave já salva.");return;}
            stage=Stage.PROVISION_INFO;port.state("Pareamento local: iniciando protocolo 3.");
            if(!send(0,0,0,new byte[0],null))return;
            final int g=++generation;
            port.later(()->{if(g!=generation||stage!=Stage.PROVISION_INFO)return;
                TuyaLocalProtocol.Credentials attempted=credentials.mark(false);
                if(!port.save(attempted)){fail("Não foi possível proteger a chave. Nenhum vínculo enviado.");return;}
                credentials=attempted;stage=Stage.PROVISION_BIND;port.state("Vínculo solicitado; confirmação exige nova conexão.");
                if(!send(0,1,0,credentials.pair(),null))return;
                final int ticket=++generation;port.later(()->{if(ticket==generation&&stage==Stage.PROVISION_BIND){close();port.reconnect();}},3000);
            },1000);
        }else{
            stage=Stage.VERIFY_INFO;port.state("Verificando chave local previamente salva.");
            if(send(4,0,0,new byte[0],credentials.login()))timeout(stage,12000);
        }
    }
    void query(){
        if(!online()||queryPending)return;
        queryPending=true;
        if(send(5,3,0,new byte[0],sessionKey)){final int s=pending;port.later(()->{if(online()&&queryPending&&pending==s){queryPending=false;port.state("Sessão confirmada, consulta sem resposta.");}},12000);}
    }
    void receive(byte[] chunk){
        if(stage==Stage.IDLE||stage==Stage.CLOSED||stage==Stage.FAILED||stage==Stage.PROVISION_BIND)return;
        byte[] env=receiver.feed(chunk);if(env==null)return;
        if(stage==Stage.PROVISION_INFO){
            // Some legacy devices respond in plaintext to the initial info request.
            // If that reply explicitly says bound, do not send any provisioning command.
            try{TuyaLocalProtocol.Frame info=TuyaLocalProtocol.decode(env,0,null);if(info.reply==pending&&info.command==0&&info.data.length>=6&&(info.data[2]!=3||info.data[5]!=0))fail("Identidade não está em modo elegível para o pareamento local.");}
            catch(Exception ignored){}
            return;
        }
        TuyaLocalProtocol.Frame f;
        try{f=TuyaLocalProtocol.decode(env,stage==Stage.VERIFY_INFO?4:5,stage==Stage.VERIFY_INFO?credentials.login():sessionKey);}
        catch(Exception e){return;} // corrupt or unrelated packets never authenticate; timeout
        byte[] d=f.data;
        if(stage==Stage.VERIFY_INFO){
            if(f.command!=0||f.reply!=pending)return;
            if(d.length<46||d[2]!=3||d[5]!=1){fail("Resposta de identidade incompatível ou dispositivo ainda sem vínculo.");return;}
            firmware=(d[0]&255)+"."+(d[1]&255)+" • protocolo "+(d[2]&255)+"."+(d[3]&255);
            sessionKey=credentials.session(Arrays.copyOfRange(d,6,12));stage=Stage.VERIFY_PAIR;
            if(send(5,1,0,credentials.pair(),sessionKey))timeout(stage,12000);
        }else if(stage==Stage.VERIFY_PAIR){
            if(f.command!=1||f.reply!=pending)return;
            if(d.length!=1||(d[0]!=0&&d[0]!=2)){fail("Dispositivo recusou a autenticação local.");return;}
            if(!port.save(credentials.mark(true))){fail("Falha ao salvar a confirmação no telefone.");return;}
            credentials=credentials.mark(true);generation++;stage=Stage.ONLINE;port.authenticated(firmware);query();
        }else if(online()){
            if(f.command==3&&f.reply==pending){queryPending=false;port.state(d.length==1&&d[0]==0?"Consulta respondida; aguardando dados do equipamento.":"Consulta não aceita pelo equipamento.");return;}
            if(f.reply!=0)return;
            try{
                if(f.command==0x8001){List<TuyaLocalProtocol.Point> pts=TuyaLocalProtocol.points(d,0);port.points(pts);send(5,f.command,f.sequence,new byte[0],sessionKey);}
                else if(f.command==0x8003&&d.length>=1){
                    int n=d[0]==0?14:d[0]==1?5:-1;if(n<0||n>d.length)return;
                    port.points(TuyaLocalProtocol.points(d,n));send(5,f.command,f.sequence,new byte[0],sessionKey);
                }
            }catch(IllegalArgumentException e){port.state("Pacote de dados não interpretado; sem alteração no equipamento.");}
        }
    }
}
