# Auditoria 3.8.0 — 26/12/2026
## Evidências de código e testes
- Busca: DiscoveryPolicy cooldown após falha 6; SearchFlow mantém ticket, espera e cancelamento; BleLink.Device dá prioridade a anúncio BLE real mais recente. Testes adicionais da janela de quota e erro 6.
- Conexão: BleLink.onServiceChanged encerra conexão obsoleta. Características antigas não são reutilizadas nem escritas repetidas. Operação protocolar negativa termina link e invalida fila; pacing protegido contra entradas concorrentes.
- Handoff: seleção explícita de GATT já ativo na linha de base. Se endereço não estiver ativo quando serviço começar, falha informativa. Novo candidato acompanha duas ausências consecutivas; múltiplos candidatos e endereço nunca confirmado não geram conexão automática. Testes com snapshots sintéticos.
- USB: correlação do pedido por geração + dispositivo; perfil fixo enquanto porta estiver selecionada/conectando/aberta; callback obsoleto ignorado. SPP/USB mostram opção de desconexão durante abertura.
- UI: cabeçalho rolável de ListView, item associado ao adapter da lista com header; estado vazio específico. Diagnóstico copiável.
- Perfis: rascunho local validado e restauração sem transmissão. Importação revalida campos antes da gravação; I/O de arquivos fora da thread da interface.
- Telemetria: dados anteriores não atravessam nova conexão nem lacunas de gráfico. Sem consulta periódica quando app não está em primeiro plano.

## Fontes consultadas nesta revisão
1. Android BluetoothGattCallback — onServiceChanged: https://developer.android.com/reference/android/bluetooth/BluetoothGattCallback
   A base GATT está fora de sincronia; nova descoberta é necessária. O WS escolhe interromper e requerer reconexão, para não reutilizar o canal nem repetir operações.
2. Android BluetoothManager — getConnectedDevices: https://developer.android.com/reference/android/bluetooth/BluetoothManager
   O estado representa a pilha do Android, sem atribuição a aplicativo. Não é histórico de outro aplicativo e a lista pode estar vazia em caso de erro.
3. Android ScanCallback — códigos de falha: https://developer.android.com/reference/android/bluetooth/le/ScanCallback
   Erro de busca por frequência excessiva; a espera de 30 s é uma política conservadora do WS, não garantia universal.
4. Android permissões Bluetooth: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
   SCAN/CONNECT em Android 12+, e cuidado com filtragem de anúncios ao declarar neverForLocation. Busca ampla permanece com autorização de localização, sem leitura de coordenadas.
5. Android USB host: https://developer.android.com/develop/connectivity/usb/host
   Permissão específica do dispositivo, ciclo de anexação e retirada, PendingIntent.
6. Xiaomi M365 legado: https://github.com/CamiAlfa/M365-BLE-PROTOCOL
   A documentação declara firmware 1.3.4. Não aplicar a modelos modernos indiscriminadamente.
7. Xiaomi Electric Scooter 4 Pro 2nd Gen: https://github.com/mehesbalazs/xiaomi-scooter-4-pro-2/blob/main/docs/protocol.md
   Referência comunitária descreve MIoT sobre sessão autenticada, distinta do protocolo legado; adicionada à pesquisa, não a driver de escrita.

## Testes
Ver build-validation.txt. 279 verificações automatizadas passaram (103 + 43 + 14 + 21 + 15 + 6 + 43 + 34). Verificação v2/v3 da assinatura APK e alinhamento. Não há execução em Android físico/emulador, teste de rádio, periféricos USB, autenticação com Tuya ou testes de potência reais. O código novo de Activity/GATT foi compilado, mas sua interação Android não está coberta integralmente por testes unitários.

## Checklist físico
- Instalar atualização: testar navegação e pesquisa em tela pequena, fonte grande, Bluetooth desligado, permissão negada, reinícios rápidos.
- Em dispositivo próprio, repetir scan BLE padrão/estendido, GATT já ativo, passagem Tuya e diagnóstico. Conferir nome/endereço/família; nunca escolher aparelho alheio.
- Conferir cada perfil somente com equipamento imobilizado, sem carga e com corte físico independente. Validar telemetria contra multímetro/medidor e documentação específica. Verificar desconexão USB/SPP durante abertura.
- Se o controle depender de autenticação Tuya v4 ou Wi-Fi/gateway, manter sem comandos até validar sessão legítima.
