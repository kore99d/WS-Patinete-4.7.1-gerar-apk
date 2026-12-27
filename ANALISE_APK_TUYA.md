# Análise estática dos arquivos fornecidos — Tuya 7.14.6
## Escopo e evidência
- APK base: package com.tuya.smart, versionName 7.14.6, versionCode 886, Android mínimo 24, target 37 (aapt2 dump badging). Contém 12 arquivos DEX.
- Split arm64-v8a: bibliotecas nativas, inclusive libBleLib.so. Seus nomes de símbolos exportados indicam construção de mensagens, processamento de respostas/KLV e derivação de chave de sessão. Isso confirma uma camada de aplicação além de GATT, não revela uma chave autorizada do equipamento.
- Dois splits xxhdpi fornecidos são idênticos byte a byte. Contêm recursos gráficos, não código DEX.
- Em classes9.dex, referências efetivas de chamada a BluetoothDevice.connectGatt (incluindo overload com transporte LE), BluetoothGatt.requestMtu, requestConnectionPriority, BluetoothLeScanner.startScan via callback e via PendingIntent, ScanFilter.Builder.setManufacturerData e setDeviceAddress. As chamadas não demonstram que uma determinada variante é usada para o patinete do usuário.
- O recurso de interface de plugins TUNIBluetoothManager lista métodos de scan, scan de beacon, conexão direta, status online e leitura RSSI. A conexão direta recebe identificador de dispositivo, o que é consistente com reconexão orientada por registro do equipamento. Não é prova de que a chave ou o mapa de DPs do patinete esteja no APK.
- Há componentes de proximidade/beacon e CDM. O filtro de fabricante observado em uma rotina de beacon tem ID 0x004C; isso não é identificador Tuya e não deve ser confundido com 07D0. Não foi implementada transmissão, imitação de beacon ou desbloqueio por aproximação. Não se sabe se essa rotina é usada pelo patinete.
- A análise foi estática; não executou APK comercial, não se conectou a contas e não extraiu credenciais. Nenhuma biblioteca, código, recurso visual ou mecanismo proprietário foi copiado para o WS.

## Implementação original do WS 3.4
O aplicativo usa APIs públicas Android e identificadores publicamente documentados, sem SDK da Tuya:
- Busca dirigida por alternativas OR de fabricante 07D0, UUID de serviço e dados dos serviços FD50, A201 e 1910. São pistas, não prova de compatibilidade ou propriedade.
- Callback BLE padrão e estendido, além de entrega de anúncios por PendingIntent em receptor explícito não exportado. A busca é iniciada pelo usuário, interrompida ao sair do aplicativo ou pelo prazo; o receptor de limpeza é contingência para uma interrupção abrupta do processo Android, não serviço permanente. A entrega real depende da implementação Android.
- Busca pelo endereço autorizado/indicado, com listagem de anúncios, sem conexão automática. Endereços rotativos podem mudar.
- O diagnóstico inclui método da busca, anúncio, estado conectável, PHY, SID, IDs de fabricante e UUIDs de dados de serviço. Não inclui chaves.
- Sem possibilidade de identificar a variante de aplicação, o WS não transmite comandos Tuya desconhecidos. O pareamento A201 v3 previamente implementado não foi expandido para FD50 ou protocolos de beacon.
- Perfis de parâmetros preservados.

## Referências públicas
- https://developer.android.com/reference/android/bluetooth/le/BluetoothLeScanner — caminhos callback e PendingIntent; varredura filtrada.
- https://developer.tuya.com/en/docs/iot-device-dev/Porting-Guide-BLE?id=Kam0xjtz4n6e0 — anúncio 07D0, FD50 e características GATT.
- https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en — separação entre link BLE e sessão de aplicação.
- Referências anteriores de pareamento local v3 e respectivas licenças continuam em third-party/local-tuya-ble.

## Limite
Não foi fornecido log de um dispositivo específico e não há hardware BLE físico acessível neste ambiente. A análise dos APKs isoladamente não demonstra um método universal de ativação, senha, protocolo efetivamente usado pela scooter ou definição dos DPs de velocidade, corrente e trava. A compilação e testes JVM são distintos da validação em telefone e patinete.
