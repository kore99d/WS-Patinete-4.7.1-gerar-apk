# WS Patinete / Oficina — 3.6.0
Projeto Android nativo para uma oficina de veículos elétricos. Código-fonte, APK debug e documentos técnicos no mesmo ZIP.
## Instalar
1. Descompacte o ZIP. Abra `APK/WS-VoltBench-3.6.0-debug.apk` no Android (8.0 ou superior), autorize a instalação se necessário.
2. Bluetooth: **Conectar > Buscar equipamentos**. Utilize o seletor Android ou os meios alternativos se necessário. A presença no scanner não certifica GATT nem autenticação.
3. Cabo: **Conectar > Conectar por cabo • e-bike / controladora**. Selecione protocolo, confirme o cabo/nível elétrico conforme o manual, conecte o adaptador USB-OTG e autorize o acesso.
4. Bafang UART: cabo de programação correto, display desconectado, identificação 51 primeiro, depois os botões 52/53/54 (somente leitura). Não utilizar em versão CAN.
5. KT, JN/S866, FarDriver, Modbus RTU: escuta de fluxo já existente, sem transmitir. RX do adaptador somente, compatibilidade elétrica confirmada. Verifique a atividade de comunicação e o baud da variante; nenhum quadro válido não equivale a defeito da placa.
6. Grin CA3.1: cabo de registro de dados TRS correto, velocidade em km/h ou mph conforme o CA3. Aguarde o cabeçalho emitido na inicialização; prepare o cabo antes de energizar a bancada, com motor imobilizado e sem aceleração. O gráfico usa corrente da bateria e temperatura da sonda.
7. CAN: adaptador USB-CAN compatível com SLCAN ASCII e já configurado em modo escuta, no bitrate correto. Se o adaptador não emite quadros automaticamente, este perfil não o inicializa. Não conecte linhas CAN diretamente a UART.
8. **Monitor** e **Dispositivo e protocolo** exibem dados interpretados; **Oficina > Perfis salvos** guarda campos locais, parâmetros observados e evidência histórica. Carregar perfil não reprograma a placa. **Exportar diagnóstico** gera JSON com registros de sessão; exporte antes de desconectar.
9. **Oficina > Cadastro e catálogo** pesquisa 109 entradas por nome (inclui variantes e agrupamentos; os 45 novos registros cobrem a lista de modelos do PDF). **Biblioteca** tem referências a firmware e protocolos, não contém firmware comercial.
## Cobertura
- Bafang BBS UART: leitura de configuração básica, PAS e acelerador; não grava nem programa display.
- KT e JN/S866: inspeção de quadros específicos; só configurações anunciadas. Nem todas as revisões compartilham checksum.
- Cycle Analyst 3.1: telemetria serial em unidades escolhidas. Phaserunner/Baserunner são monitorados indiretamente pelo CA3, não configurados.
- FarDriver e Modbus: quadros com checksum válido e dados brutos (sem mapeamento de registradores).
- Votol, Bafang CAN, ASI, outros: diagnóstico bruto por barramento compatível, sem driver de ajuste específico.
- VESC, Xiaomi legado, Hiboy, BMS, KCQ, Tuya e demais recursos da 3.5 preservados; consulte README-3.5-HISTORICO.md.
## Compilar
Android Studio com JDK 17, SDK platform 34 e build-tools 34.0.0: abra este diretório e execute assembleDebug. Alternativamente Linux: `./build-apk-linux.sh`. O ZIP inclui fonte, dependência USB local e script; não inclui Android SDK/JDK/Gradle nem chave de assinatura privada. O APK fornecido já foi compilado e assinado em modo debug.
## Limites
Não houve telefone ou controladora física no ambiente de testes. Não é possível declarar todos os modelos compatíveis; os drivers novos são implementações experimentais documentadas. Não há flash aleatório, aumento de limite ou bloqueio universal de roda. Ajustes existentes são restritos a protocolos e versões específicos. As fichas do catálogo não definem limites elétricos seguros. Os avisos no app não substituem proteção física de corrente/temperatura, parada de emergência e contenção mecânica.
