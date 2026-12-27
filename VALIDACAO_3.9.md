# Revisão a partir dos prints de 26/12/2026

## Observação
O dispositivo Test foi localizado e teve descoberta de serviços GATT status 0. A UI indicava offline em seguida. Isso é evidência de um link que existiu, não de autenticação de aplicação. O código 0 mostrado no diálogo pode ser anterior à desconexão por se tratar de uma fotografia textual ao abrir o diálogo. Código de desconexão específico e UUIDs reais não estavam no print. Não é possível concluir se FD50, A201, sinal, outro app, encerramento local ou requisito de sessão causou a queda.

## Correção
BleLink preserva o último inventário GATT (inclusive pares serviço/característica), flags de link/descoberta e histórico da tentativa por até 24 eventos na memória. Nova tela atualiza o relatório enquanto aberta, copia o estado atual, diferencia anúncio de GATT observado e permite retry explícito. GattEvidence valida presença de serviço e par de UUIDs/propriedades no serviço correto; não autoriza comandos. A seleção repetida do mesmo alvo ativo abre a tela de diagnóstico, não reinicia o GATT. O relatório exportado mantém a evidência após desconexão. A nova tentativa limpa a evidência anterior.

## Referências
- Android: https://developer.android.com/develop/connectivity/bluetooth/ble/connect-gatt-server?hl=pt-br
- Android: https://developer.android.com/develop/connectivity/bluetooth/ble/transfer-ble-data?hl=pt-br
- Tuya: https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en
  O pareamento Tuya é protocolo de aplicação sobre BLE com troca criptografada; FD50 é serviço específico, não comprovação da versão nem de autorização.
- Testes de lógica GattEvidence e TuyaFingerprint no ProtocolTests.java; 111 + 43 + 14 + 21 + 15 + 6 + 43 + 34 = 287 verificações. Compilação e assinatura no build-validation.txt.

## Pendente
Teste da nova interface em Android API 35 com o dispositivo do usuário. Identificação do serviço real e status/callback de encerramento. Autenticação legítima FD50/v4 se comprovada, mapeamento de parâmetros e validação de segurança elétrica em placa específica. Não há teste físico desta versão nesta sessão.
