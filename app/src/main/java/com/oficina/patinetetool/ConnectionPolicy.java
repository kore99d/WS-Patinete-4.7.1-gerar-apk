package com.oficina.patinetetool;
/** Bounded reconnect; never replays writes or tries to defeat authentication. */
final class ConnectionPolicy {
    static final long FIRST_MS=30000, RETRY_DELAY_MS=1500, WAIT_MS=120000;
    static boolean retry(int status, boolean hadLink, boolean attemptedRetry){
        // Android stacks may report generic GATT error or transport establishment timeout.
        return !hadLink&&!attemptedRetry&&(status==133||status==8||status==62||status==-1);
    }
    static String issue(int status, boolean hadLink){
        if(status==5||status==8&&hadLink||status==15)return "Segurança/permissão GATT ou sessão não autorizada; use o método do fabricante";
        if(status==133)return "Falha genérica GATT (133); não identifica a causa";
        if(status==62||status==8||status==-1)return "Não foi possível estabelecer o link no prazo";
        if(status==19||status==22)return "Conexão encerrada; pode haver outro aplicativo ou sessão";
        if(status==0)return "Conexão encerrada antes de confirmar o protocolo";
        return "Falha GATT: código "+status;
    }
}
