# Pesquisa e auditoria técnica — 26/12/2026

## O material enviado ajudou
- Projeto Android 1.4.0: manteve-se o applicationId e a ideia de explorador GATT. Foi reescrito em Java nativo para facilitar compilação independente de Compose e WebView. A fila antiga tinha operações concorrentes e possibilidade de callback tardio concluir a operação errada.
- ev-benchlab.html / ev_benchlab_controladora.html / Texto colado.txt: serviram para organizar telemetria, cálculo RPM, rampa, gráficos, perfis, logs/CSV e separação por barramento.
- voltbench-lab.zip: projeto React/TypeScript. Aproveitaram-se conceitos de interfaces, famílias BLE, exportação, campos separados de telemetria e modelos de perfil, não a implementação completa. Web Bluetooth/Web Serial não são uma base confiável para WebView Android; o dist fornecido não contém uma aplicação web empacotável completa.
- ai_studio_code.txt: apenas comando PowerShell para executar gerar_zip.ps1, não contém projeto/biblioteca.
- Correções do código recebido: comandos VESC de acionamento (SET_CURRENT e SET_RPM) não são gravadores de limites; encadear esses comandos pode energizar o motor. Zero torque não confirma trava. Atribuição de valores de telemetria/firmware antes de resposta não é validação. O parser VESC deve distinguir corrente de motor vs bateria e campos assinados; parser M365 B0 anterior usava offsets aproximados para tensão e corrente que não pertencem ao bloco documentado. Os valores agora são lidos em BMS separado. A configuração de UUID não prova semântica nem autenticação. A detecção de imobilidade não deve depender da ausência de amostras ou suposição de zero.

## Referências abertas consultadas e decisões
1. Android BLE GATT: https://developer.android.com/reference/android/bluetooth/BluetoothGatt — operações assíncronas, propriedades, callbacks, permissões e overloads API 33. Implementação nativa, uma operação por vez, timeout, correspondência do callback, descarte de sessão GATT anterior. Nenhum envio automático para primeiro UUID de escrita.
2. CamiAlfa: https://github.com/CamiAlfa/M365-BLE-PROTOCOL/blob/master/protocolo e https://github.com/CamiAlfa/M365-BLE-PROTOCOL/blob/master/README.md — escopo documentado firmware 1.3.4, cabeçalho 55 AA, comprimento, checksum, vetores de leitura. Código próprio de enquadramento e decodificação de B0 e BMS 31; não reproduz biblioteca de terceiros. A temperatura de B0 é a temperatura reportada, não presumidamente MOSFET; todos os campos sem fonte ficam ausentes. Identificação DRV em hexadecimal.
3. Firmware VESC: https://github.com/vedderb/bldc/blob/master/comm/commands.c — GET_VALUES: temperatura FET/motor, corrente motor/entrada, Id/Iq, duty, ERPM, tensão. Leitura de firmware e dados; parser CRC16 XMODEM, quadros curtos e longos, sinais/escala auditados. Não faz acionamento ativo nem modifica configuração MCCONF.
4. VESC protocolo histórico: https://github.com/vedderb/bldc-tool/blob/master/packetinterface.cpp — confirma distinção entre obter valores, set corrente e set RPM. O código fornecido os confundia com ajuste de limites.
5. Lee Holmes: https://www.leeholmes.com/reverse-engineering-hiboy-btle-protocol/ — CRC16 MODBUS e tentativa de ajuste de velocidade por BLE. O artigo relata que a alteração experimental do limite BLE não elevou a velocidade física como esperado. O VoltBench reconhece candidato F1F0/F1F1 e valida CRC em captura candidata iniciada por AB; não assume configuração de velocidade ou telemetria de toda a família.
6. ScooterHacking: https://utility.cfw.sh/ , https://wiki.scooterhacking.org/ e https://github.com/scooterhacking/NinebotCrypto — referências de ecossistema para revisão de hardware/firmware. Não há suporte instalado de autenticação proprietária, CFW ou flash nesta versão. Cabeçalho 5A A5 é indicação passiva, sem decodificação de variantes criptografadas.
7. USB serial: https://github.com/mik3y/usb-serial-for-android — versão 3.8.1, MIT. JAR extraído do AAR upstream, não modificado. Fonte original e licença incluídas. Suporte depende do prober VID/PID do driver e do equipamento Android host.

## Matriz histórica 2.0 (substituída pela matriz 2.1 abaixo)
| Família | Ação implementada | Limitação / status físico |
|---|---|---|
| BLE com GATT acessível | Scan, link real, UUIDs/propriedades, leitura/notificações por seleção | Nenhuma unidade testada fisicamente nesta sessão |
| HM-10/AT-09/JDY FFE0; FFF0 | Reconhecimento de transporte; GATT exploração | Não implica protocolo de controladora |
| Xiaomi M365 legado 1.3.4 | NUS, consulta Firmware, B0, BMS; parser de referência testado | Não testado em patinete; não assume outros firmwares |
| Xiaomi Pro/1S, Ninebot ES/Max/E/F com BLE autenticado | Explorador, cabeçalho candidato | Autenticação e comandos não implementados |
| VESC | BLE UART identificado manualmente ou USB serial; FW + GET_VALUES | Protocolo testado isoladamente; hardware não testado |
| Hiboy | F1F0/F1F1 candidato e inspeção CRC16 MODBUS em captura | Sem ajuste real ou parser completo |
| Foston S12 GTR, Kaabo, Kugoo, Dualtron, KT, DT, QS-S4, Eye3 | Exploração BLE quando existe; captura USB serial por adaptador e baud documentado | Sem protocolo específico comprovado; ausência de BLE não pode ser resolvida por software |
| ESP32 emulador lab | FFE0/FFE1, identificação, configuração RAM com ACK + readback | Sketch não compilado/testado; sem motor |
| Simulação | Alvos 0–70 km/h; corrente, geometria, rampa e falhas virtuais | Teste de lógica executado, não é hardware |

## Por que não oferecer ajuste arbitrário em controladoras comerciais (histórico 2.0)
Limites são propriedade de uma revisão/firmware e do conjunto elétrico/mecânico; não são dedutíveis apenas de BLE. Xiaomi/Ninebot podem exigir flash; controladoras UART não têm rádio necessariamente; ajuste genérico pode energizar motor, alterar frenagem ou corromper firmware. É necessária identificação e validação em bancada específica. Um callback de transporte não confirma parâmetro aplicado. A aplicação permite ensaio virtual e ajuste de parâmetros na memória do periférico de teste próprio; não implementa bypass, desbloqueio genérico, flash ou trava mecânica/eletrônica em hardware de terceiros.

## Atualização 2.1.0 — pesquisa complementar e implementação
- VESC fontes primárias exatas: https://github.com/vedderb/bldc/blob/5.03/commands.c e https://github.com/vedderb/bldc/blob/6.00/comm/commands.c ; enum https://github.com/vedderb/bldc/blob/master/datatypes.h ; serialização float https://github.com/vedderb/bldc/blob/master/util/buffer.c . Conferidos layouts COMM_GET_MCCONF_TEMP e COMM_SET_MCCONF_TEMP nos dois tags. O segundo não é SET_CURRENT/SET_RPM. A escrita respeita baseline e flags RAM, ACK e sem CAN. Não assume que clones com rótulo idêntico sejam compatíveis.
- VESC hardware: https://vesc-project.com/ ; https://www.vesclabs.com/ ; https://trampa.co.uk/vesc-tool/ ; https://spintend.com/products/single-ubox-100v-100a-motor-controller-based-on-vesc . A família VESC abrange fornecedores vários; depende do firmware e canal físico.
- Xiaomi trava: https://github.com/camcamfresh/Xiaomi-M365-BLE-Controller-Replacement e https://github.com/camcamfresh/Xiaomi-M365-BLE-Controller-Replacement/blob/master/procedural_firmware_v9e.ino . Comandos de estacionamento e flags B0; DRV 0x0134 conferido no protocolo CamiAlfa. Referência UART também; a integração BLE exige teste físico. O mapa https://wiki.scooterhacking.org/lib/exe/fetch.php?media=ninebot_es_scooter_protocol_918.pdf é específico Ninebot ES, não autoriza repetir escrita em outros modelos.
- Hiboy S2 Pro: https://www.leeholmes.com/reverse-engineering-hiboy-btle-protocol/ . Capturas métricas e checksum verificado; 5–25 km/h, sem extrapolar firmware ou alegar readback.
- Eye3: https://github.com/bretth7377/Eye3 . Quadros TX 15 bytes em 1200 8N1 com XOR e P8/PA. Referência incompleta; nenhuma escrita.
- Focan GZ3: https://github.com/jostsalathe/focan-uart/blob/main/protocolAnalysis/README.md ; https://www.sciwil.com/product/lcd-display-gz3/ . Quadro TX 20 bytes, P08/P14 e checksum; variantes UART/CAN, sem rádio declarado. Nenhum TX do aplicativo.
- NAVEE ST3 Pro: https://github.com/pepperonas/navee-st3-pro/blob/main/docs/PROTOCOL.md . Serviço D0FF e características específicas; há autenticação e mensagens próprias. Só descoberta/captura nesta versão.
- Ninebot F-series: https://github.com/ownbee/ninebot-ble . Cliente comunitário usa autenticação (não integrado). https://utility.cfw.sh/ ; https://wiki.scooterhacking.org/doku.php?id=utility ; https://wiki.bastelpichi.de/compatibility.html diferenciam suporte a aplicativo, firmware e ajustes.
- Kaabo/QS-S4/Eye3: https://www.kaabousa.com/blogs/blog/how-to-adjust-your-e-scooters-p-settings-easily ; https://riderguide.com/guides/electric-scooter-p-settings-database/ ; https://www.youtube.com/watch?v=gUaUMV8OB2Q . Identificam displays de várias marcas, não protocolo BLE universal.
- Foston S12 GTR: https://www.gabrielpatinetes.com.br/product-page/patinete-foston-s12-gtr-sport-com-molas-800w-21-000-mah ; https://www.youtube.com/watch?v=iYM9pXbRmbk ; https://www.comprasparaguai.com.br/patinete-eletrico-foston-s12-gtr-sport-800w-com-rodas-de-10-vermelho__4684254/ . Listagens/vídeos mostram painel e especificações, mas não comprovam rádio BLE, mapa de registros ou revisão desta unidade. Não utilizar números de lojas para definir limites elétricos.
- Outras famílias como candidatas: catálogo de software de terceiros https://play.google.com/store/apps/details?id=worthless.control . Não usamos código, credenciais ou APK de terceiros.

### Matriz atual 2.1
| Família | Implementação | Validação |
|---|---|---|
| VESC 5.03/6.00 | USB leitura e configuração temporária limitada + ACK/releitura; BLE leitura | Vetores e build; físico pendente |
| M365 original DRV 0x0134 | BLE leitura, estacionamento com estado lido e guarda de imobilidade | Vetores e build; físico pendente |
| Hiboy S2 Pro | BLE velocidade 5–25, sem readback | CRC e capturas; físico pendente |
| Eye3/GZ3 | Passivo, interpretação TX display | Vetores e checksums; físico pendente |
| Xiaomi/Ninebot modernos/NAVEE/outros | Inventário, logs, catálogo, captura; nenhuma escrita | Autenticação/driver pendentes |
| Foston S12 GTR | Exploração BLE/USB quando disponíveis | Sem identificação real da placa |
| ESP32 VBEMU1 | Configuração de memória sem motor | Sketch não compilado |
| Simulação | Corrente, velocidade até 70, falhas, trava virtual | Testes Java |
Pesquisa ampla, não exaustiva. Longas listas de modelos são pistas, não compatibilidade comprovada. Catálogo offline em app/src/main/assets/compatibilidade.tsv.

## Revisão da experiência de conexão — 3.0.0
- A interface foi refeita após o relato de botão de busca inoperante. Não há diagnóstico do telefone anterior; não se atribui a falha ao telefone. A revisão encontrou caminhos de permissão e retomada que podiam impedir uma busca intuitiva.
- O pacote passa a ser com.ws.eletronica.voltbench, independente das versões antigas, e não depende de nenhum modelo inicial.
- A busca padrão sem filtro preserva anúncios sem nome e acumula resultados por endereço ao passar de BLE padrão para BLE estendido (se suportado) e clássico. O painel mostra o estágio e as falhas; o toque e cada etapa são registrados.
- Referências oficiais de compatibilidade: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions ; https://developer.android.com/reference/android/bluetooth/le/BluetoothLeScanner ; https://developer.android.com/develop/connectivity/bluetooth/find-bluetooth-devices ; https://developer.android.com/develop/connectivity/bluetooth/companion-device-pairing .
- Caminho alternativo via CompanionDeviceManager é uma associação por escolha explícita, não uma garantia de conexão. Não assume que pareamento prova conexão nem que todo Bluetooth clássico é SPP.
- Catálogo e parsers existentes foram preservados, sem promover famílias não verificadas a compatíveis. O S12 GTR não é requisito nem alvo obrigatório. A validação física permanece pendente.

## 3.1 — investigação Tuya/SmartLife
- O usuário informou que o WS Patinete encontra o equipamento, mas não conecta; Tuya funciona tanto em nova busca quanto no equipamento cadastrado e o símbolo BLE no display acende ao abrir o Tuya. Não houve captura de tela/log porque o aplicativo foi desinstalado.
- O suporte oficial confirma uma reconexão de até dois minutos para dispositivos previamente associados quando o app abre: https://support.tuya.com/en/help/_detail/Kc6lyoqp9glxv. Isso explica plausivelmente o comportamento observado, não prova a causa exata da falha no WS.
- https://developer.tuya.com/en/docs/iot-device-dev/Porting-Guide-BLE?id=Kam0xjtz4n6e0 documenta FD50, dados de serviço, fabricante 07D0 e características de escrita/notificação/leitura. O parser 3.1 usa as estruturas AD corretas, não busca bytes em payload arbitrário. UUID 1910 (https://developer.tuya.com/en/docs/iot-device-dev/tuyaos-gateway-pairing-ble?id=Kc29rxpu0qqfx) é pista de provisionamento de gateway, não basta para identificar controle de patinete.
- https://developer.tuya.com/en/docs/app-development/android-bluetooth-ble?id=Karv7r2ju4c21 documenta connectBleDevice, BleConnectBuilder, isBleLocalOnline e operações do SDK sobre equipamento autorizado. SDK oficial depende de projeto, AppKey/AppSecret, assinatura e AAR de segurança específicos; SDK não distribuído neste pacote. A versão offline implementa apenas GATT nativo e reconhecimento; o adaptador opcional implementa APIs públicas para análise em build licenciado, testado apenas com contrato sintético.
- Correções portável Android: https://developer.android.com/reference/android/bluetooth/BluetoothDevice (autoConnect). Espera por conectabilidade com prazo de 120s, somente para o mesmo dispositivo explicitamente selecionado, sem repetir escritas. GATT não confirma autenticação. Em caso de endereço aleatório, faça nova busca.
- Perfis: rascunhos validados separadamente de leitura de retorno; salvar, carregar, atualizar, excluir, exportar/importar, histórico sem reaplicar bytes ao carregar.

## 3.2 — caminho BLE local independente (substitui o SDK opcional de 3.1)
- https://github.com/Wheemer/local-tuya-ble — MIT; referência de pareamento local clássico, sem conta, para dispositivos A201 de protocolo 3 sem vínculo. A referência documenta teste em SGS01 (sensor; não patinete). Implementação Java própria e testes em TuyaLocalProtocol, TuyaLocalSession, TuyaLocalVault, TuyaLocalTests. Sem nuvem, sem biblioteca Tuya.
- https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en — documenta a distinção entre serviço GATT e protocolo de aplicação Tuya com criptografia. FD50 é pista, não compatibilidade universal. Variantes FD50 e v4 não provisionadas nesta edição.
- As descrições de SDK oficial em seções anteriores são histórico de pesquisa e **não** um requisito ou recurso atual. O adaptador SDK, flavor e dependências foram removidos da 3.2.


## 3.3 — manifesto XAPK fornecido e seletor Android
O índice do XAPK identifica Tuya 7.14.6, com.tuya.smart; lista as permissões declaradas e os nomes dos APKs (base + arm64-v8a + xxhdpi). Não contém bytecode, UUIDs de patinete, modelo, endereço, anúncios, credencial ou DPs. Permissões de publicidade e presença complementar não provam um procedimento de ativação do patinete.
- https://developer.android.com/develop/connectivity/bluetooth/companion-device-pairing?hl=pt-br — Android 13+ disponibiliza associação pelo callback onAssociationCreated; associação não estabelece comunicação BLE.
- https://developer.android.com/develop/connectivity/bluetooth/bt-permissions?hl=pt-br — ADVERTISE é necessária para tornar o próprio telefone detectável, não para ativar remotamente outro periférico; SCAN/CONNECT são as permissões centrais da busca/conexão.
- Novidade: fluxo API 33+, seletor alternativo clássico, lista de associações e diagnósticos. Sem código Tuya comercial, sem exigir conta, sem assumir função dos DPs.

## 3.4 — APK fornecido
Análise estática e origem das melhorias em ANALISE_APK_TUYA.md. Adição de filtros por identificadores públicos, entrega alternativa Android e busca pelo endereço. Não há extração de chaves, imitação de beacon, cópia de código comercial ou universalidade validada.
