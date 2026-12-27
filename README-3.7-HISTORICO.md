# WS Patinete 3.7.0 — reconexão assistida após Tuya
APK debug pronto para instalar no Android 8 ou superior. Todas as funções e catálogo 3.6 preservados (ver README-3.6-HISTORICO.md).
## Como testar a nova função
1. Ligue o patinete. Se estiver conectado ao Tuya, desconecte primeiro.
2. No WS, entre em **Conectar > Reconectar após usar o Tuya > Iniciar observação**.
3. Espere aparecer **Observando GATT**. Abra o Tuya sem fechar o WS na lista de apps.
4. Conecte no Tuya e deixe conectado durante pelo menos alguns segundos. Em seguida, desconecte pelo Tuya e volte ao WS.
5. Na primeira tentativa, confirme o nome/endereço do candidato liberado que apareceu. O WS tentará conexão direta GATT e descoberta de serviços. O resultado aparece no estado da conexão.
6. Se o mesmo endereço tiver obtido sucesso na descoberta GATT e for o único novo candidato desconectado numa observação posterior, o WS tenta reconectar automaticamente ao retornar. Em caso de múltiplos candidatos, sempre selecione manualmente.
7. O menu também permite utilizar o último endereço selecionado (quando a nova observação ainda não está ativa). Se o endereço mudou, repita a observação.
## O que realmente é observado
O serviço em primeiro plano é iniciado somente por ação do usuário e tem duração máxima de quatro minutos. Consulta BluetoothManager.getConnectedDevices(BluetoothProfile.GATT) a cada 500 ms. A primeira consulta é referência: ignora dispositivos já conectados. Duas amostras consecutivas sem um candidato confirmam a transição observada. O WS usa o endereço retornado pelo Android para tentar se conectar. O serviço não lê o histórico do Tuya, não registra tráfego BLE, não acessa conta, não extrai chaves, não usa localização nem consulta a internet. O Android não atribui a conexão GATT a um aplicativo. Pode haver outros candidatos; uma conexão curta, endereço rotativo, dispositivo atrás de gateway ou Android que não devolva a conexão ao WS pode impedir a identificação.
## Segurança e limites
- Não remove vínculo, não grava firmware, não envia comandos de motor ao reconectar.
- Confere a lista de GATT ativos imediatamente antes de conectar; se o endereço continua conectado, pede a desconexão.
- Descobrir serviços GATT não autentica protocolo Tuya; FD50/v4 continua sem sessão autenticada integrada.
- Guarda localmente o último endereço selecionado e o endereço que obteve descoberta de serviços confirmada; os candidatos temporários só ficam na memória por até 10 min depois de terminar a observação. Não há garantia de identidade por endereço BLE.
- Se o Android interromper o serviço, ou o usuário encerrar o app pela lista de recentes, a captura pode não terminar.
- Os testes não têm um telefone físico conectado. Instalação, segundo plano, rádio e autenticação precisam ser validados no seu telefone/patinete.
## Compilar
Android Studio: JDK 17, SDK platform 34, Build Tools 34.0.0, assembleDebug. Linux: ./build-apk-linux.sh. APK e SHA256 no diretório APK/. Não inclui SDK/JDK ou chave privada.
