# Pesquisa internacional — ampliação 3.5
26/12/2026. O catálogo consultável em app/src/main/assets/firmwares.tsv tem referências de projetos e ferramentas, e compatibilidade.tsv distingue as famílias investigadas dos drivers realmente codificados. Não são binários nem homologação. O arquivo PESQUISA_YOUFS_Z1.md preserva a investigação anterior de 31 fontes; o teste subsequente do proprietário informou que YouFs-A não conecta na sua unidade.

## Novas implementações
- Bluetooth SIG Device Information e Battery Service: leitura por serviço/característica exata, sem ler serial/pin por padrão. Referência https://www.bluetooth.com/wp-content/uploads/Files/Specification/HTML/Assigned_Numbers/out/en/index-en.html
- JBD clássico (Xiaoxiang): codec read-only com reagrupamento de notificações, comprimento e verificação de checksum. Registros 03 (resumo), 04 (células), 05 (identificação). Módulo FF00, TX FF02, RX FF01. Corrente com sinal e NTC da bateria; variante sinalizada de escala alta tratada. Referências https://github.com/FurTrader/OverkillSolarBMS ; https://github.com/lvacek2026/conexpro-bms-bridge/blob/main/docs/PROTOCOL.md ; https://github.com/neilsheps/overkill-xiaoxiang-jbd-bms-ble-reader
- Daly A5 legado: somente consulta 90, quadro de 13 bytes, checksum e endereço de resposta conferidos. BLE FFF0/FFF2/FFF1, também UART selecionado explicitamente. Novas variantes FF00 e D2 não integradas: não inferir compatibilidade. Referências https://github.com/MottaGit/daly-bms-uart-smt32 ; https://github.com/justinschoeman/dalybms ; https://github.com/fl4p/batmon-ha/releases
- KCQ: documentação comunitária (espelho https://githubhelp.com/vindeckyy/kcq-scooter-ble?type=intro) descreve exemplar KCQScooter03, FFF7, quadros AA 55/56/57 de 16 bytes, XOR dos campos 2..13. Testes incluem os quadros publicados de uma unidade. Campos de velocidade LE, SOC e falha e limites por marcha. Não há tentativa de alterar bloqueio/velocidade, ler senha ou usar sequência de comandos destrutiva; firmware e modelo variam.
- Busca direcionada: conjunto OR de serviços de famílias documentadas. O scanner abrangente anterior continua padrão. Alguns aparelhos não anunciam UUID, e filtros podem não ajudá-los.
- Catálogo aberto: VESC, Xiaomi/Ninebot, SHFW, OSEC/KT, Lishui/EBiCS, Tongsheng, Bafang, hoverboard, JK BMS, além de apps OEM. Referências contidas no TSV; hardware precisa ser identificado antes de qualquer atualização.

## Próximos alvos
- Tuya FD50 v4: GATT reconhecido; exige sessão autenticada distinta de A201 v3 e associação legítima conforme revisão. Não enviar handshake v3 para v4. https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md
- XBOT/LebiTEC, LENZOD, MiniRobot e 365GO: identificação candidata e catálogo; sem driver de escrita ou telemetria integrado. Consultar projetos e termos de licenciamento.
- JK BMS: variantes FFE1 com duas características de mesmo UUID exigem seleção por propriedades e instância; sem envio até validar hardware. https://github.com/syssi/esphome-jk-bms/blob/main/docs/protocol-design-ble.md
- KT, Lishui, Bafang, hoverboard, monociclo e ciclomotor: identificar MCU, revisão, transporte e tensão de sinais. Nenhum firmware universal. A biblioteca serve para pesquisa/futura integração, não para gravar imagens de alvos incompatíveis.

## Testes físicos futuros
Conectar e identificar; conferir leituras com ferramenta oficial/medidor externo; verificar reconexão e exportação; somente depois ampliar comandos específicos dentro de limites técnicos. Não declarar capacidade de uma ECU com base apenas no UUID de transporte, marca ou potência.
