# WS Patinete — Pesquisa de compatibilidade YouFs-Z1 e famílias OEM
Atualização: 26/12/2026. Base auditada: WS Patinete 3.4.0.

**Esta entrega é pesquisa técnica para continuar o APK, não um novo APK testado.** Não houve acesso à placa física. Conservar o projeto 3.4 original e não substituir o aplicativo funcional do fabricante até concluir testes.

## 1. Equipamento de referência
O anúncio informado pelo proprietário, MLBU3865088313, discrimina marca YouFs - Z1, conjunto controladora/chicote/display/acelerador/iluminação, 36 V e 350 W para Foston S09 Pro e similares [1]. Não se trata de identificação do firmware, e 350 W não determina corrente de fase, corrente de bateria, rotação ou limite seguro. Outros vendedores associam a Z1 a Foston S08/S09, M365 compatível, Aovo Pro Tuya e variantes HH20 [2–5]. Essas são pistas de peças e não prova de que todos os patinetes citados usam o mesmo protocolo.
O manual espelhado do kit YFS-Z1 orienta usar aplicativo YouFS [6]. O proprietário relata que o seu conjunto funciona por Tuya, e que o indicador Bluetooth aparece quando o aplicativo se comunica. Não se conclui se o rádio fica desligado, se a ligação é ocupada por outro app, se a publicidade usa endereço privado, ou se o ícone simplesmente indica a sessão.

## 2. Aplicativos de referência
- **YouFs-A** (Android com.yongfengshun): o desenvolvedor declara monitoramento, diagnóstico de falhas, gerenciamento de marcha, iluminação, trava e velocidade por marcha [7]. iOS: YouFs-A e Youfs Smart [8–9]. Não há declaração pública de mudança da corrente máxima da Z1 ou de 70 km/h.
- **Glidr** (iOS): independente de YouFs e Tuya. Sua loja informa conexão Bluetooth local com scooters YouFs-A de protocolo Tuya BLE v4, pareamento assistido e guarda local da associação; telemetria e controle dos recursos expostos pelo equipamento [10]. É uma referência de viabilidade em alguns modelos, não um teste da placa do proprietário nem prova de que todo firmware v4 permite inclusão sem credenciais. Não foi obtido código-fonte do Glidr.
- **Tuya/Smart Life**: a documentação do TuyaOS associa o serviço FD50 a uma sessão BLE com criptografia e modelo de pontos de dados (DP) [11]. O comportamento relatado pelo proprietário torna esta a família prioritária.
- **ScooterHacking Utility**, **DownG**, **NineDash**, **Scootbatt**: referências para Xiaomi/Ninebot específicos, não um driver genérico para clones [15–17].
- **VESC Tool**: referência aberta para corrente de bateria e de motor separadas e telemetria. VESC também documenta um pacote para usar certos displays Xiaomi/Ninebot em hardware VESC [18–19]. Não enviar comandos de controle VESC para uma placa YouFs.
- **KCQ Scooter** (com.kcq.kcqscooter): fabricante declara marcha, luzes, início, cruzeiro, diagnóstico e controle de senha. A Two Dogs documenta seu uso nos Droid e Mini Droid. Projeto comunitário vindeckyy/kcq-scooter-ble registra um exemplar KCQScooter03 e afirma não haver parâmetro de corrente no firmware analisado [20–22]. Implementar apenas após confirmar o mapa daquele exemplar.
- **Lenzod Pro** (com.lenzod.scooter): monitoramento e parâmetros básicos. Buryyy/SpeedPro (MIT segundo README) declara compatibilidade com Speed Pro e funções LENZOD [23–24]. Separar versões LENZOD antigas e Pro.
- **MiniRobot**: iScooter indica o aplicativo para parte do catálogo [25]; não implica compatibilidade com KCQ ou qualquer M365 visualmente parecido.
- **XBOT** (com.mini.xbot) / LebiTEC: o projeto esphome-xbot descreve leituras, parâmetros e variantes OEM; um vínculo mantido aberto pode impedir outro aplicativo de conectar [26–27]. Candidato para verificação separada, não atribuir automaticamente ao display YouFs.
- **365GO** (com.zydtech.pro365): descrição declara parâmetros, firmware e telemetria [28]. Driver ainda não confirmado.
- **Hiboy**: engenharia reversa publicada para um modelo demonstra GATT F1F0/F1F1 e CRC16/MODBUS [29]. Não extrapolar a todas as revisões.
- **nRF Connect** (no.nordicsemi.android.mcp): ferramenta para observar anúncios BLE e serviços GATT sem depender do app de scooter [30]. Usar apenas leitura e descoberta no teste.

## 3. O que falta no código existente
Auditoria de OficinaPatineteTool-3.4:
- TuyaFingerprint.java já reconhece FD50, A201, 1910 e fabricante 07D0. São indícios, não autenticação.
- TargetScanPlan.java inclui filtros alternativos para esses identificadores.
- TuyaLocalProtocol.java implementa apenas A201/v3 (TX 2B11, RX 2B10). O fragmentador gera cabeçalho v3; o receptor aceita exclusivamente versão 3.
- BleLink.bindLocalTuya() busca apenas A201 com as duas características do v3. A conexão de transporte não estabelece a sessão do v4.
- Logo, mesmo que um equipamento FD50 seja encontrado pelo scanner, o aplicativo não sabe completar a sessão v4. Esse é um defeito de cobertura comprovado no código. Não demonstra que o motivo da lista vazia seja exclusivamente autenticação: isso ocorre antes da sessão.
- O manifesto já pede BLUETOOTH_SCAN/CONNECT e não usa neverForLocation. O Android documenta que esse sinalizador pode filtrar alguns beacons [31]; não repetir a mesma mudança como suposta solução inédita.

## 4. Referência técnica FD50/v4
A pesquisa comunitária svnmsc/tuya-ble-v4 tem como alvo TH05F e referencia SDK Tuya BLE 4.2; não é uma implementação validada para a Z1 [12–13]. A firma GATT publicada:
- Serviço: 0000fd50-0000-1000-8000-00805f9b34fb.
- Característica de escrita: 00000001-0000-1001-8001-00805f9b07d0.
- Característica de notificação: 00000002-0000-1001-8001-00805f9b07d0.
- A sessão usa enquadramento segmentado com versão 4, campos de sequência, validação de integridade e criptografia; a solicitação de informações do v4 difere da v3. Não basta alterar a constante de versão.
- O documento descreve requisitos de autenticação e identificação de fábrica para alguns firmwares 4.2. O sistema deve aceitar somente informações de associação legitimamente disponíveis ao proprietário ou a um fluxo oficial/local autorizado. Uma associação existente não é removida ou contornada. Glidr demonstra existência de uma alternativa local em sua cobertura anunciada; o relatório de 4.2, em outro hardware, mostra que ainda pode haver dependência de dados legítimos de associação. Essas fontes não são contraditórias por si.
- Projetos de Tuya local v3 são úteis para arquitetura, mas seu provisionamento não pode ser aplicado indiscriminadamente em v4 [14].
- Nenhum mapa de DP específico, revisão de firmware ou publicidade real da YouFs-Z1 do usuário foi obtido nesta pesquisa. Não rotular ID desconhecido como tensão/velocidade/corrente/trava, nem usar write de tentativa.

## 5. Fluxo de implementação proposto
1. Discovery: busca BLE padrão e estendida e clássica separadas; preservação de todos resultados por sessão. Estado de conexão em outro app deve ser testado. Usar nome, dados de anúncio, serviços e características — não marca no quadro. Guardar somente logs úteis, nunca chaves ou senhas.
2. Transporte: conectar ao aparelho selecionado, confirmar link, descobrir serviços e propriedades GATT; usar par exato de características, notificações confirmadas, fila sequencial e timeout que distingue falha de scan, GATT e sessão.
3. Sessão: driver FD50/v4 independente de A201/v3. Usar fluxo de associação autorizado para a versão identificada; reconexão com dados guardados em Android Keystore. Validar mensagens recebidas e status, não marcar autenticado só porque houve GATT.
4. Dados: consultar capacidades reais e documentar DP por firmware. Primeiro telemetria; confirmar unidade, escala, sinal e sentido com referência externa. Potência não é amperagem. Corrente de fase e bateria não equivalem.
5. Parâmetros: leitura de retorno e confirmação de persistência, sem alterar firmware. Somente recursos realmente expostos, limites certificados, motor imobilizado para estacionamento; não usar o celular como parada de emergência nem ensaiar fora de bancada protegida.
6. Perfis: manter escolha do driver, hardware, revisão, firmware, versão, parâmetros lidos/solicitados/confirmados, unidade e data; armazenar os perfis em arquivo/DB local. Não armazenar chave BLE em JSON exportado. Carregar perfil não deve comandar o motor automaticamente.
7. Regressão: simulador identificado como tal; testes de fragmentos divididos/fora de ordem, verificação de integridade, timeout, reconexão e interpretação de DP; teste de aparelho real para cada combinação hardware/firmware; deixar escrita desabilitada antes de validação.
8. Critério para publicar: scan repetido, GATT e sessão identificados, leitura de telemetria comparada com app OEM, reconexão e gravação de perfil verificadas; para edição, leitura antes/depois e conferência após desligar/religar. Informar somente modelos fisicamente testados.

## 6. Teste mínimo para o proprietário
O objetivo é acabar com suposições, sem reset, sem reflash e sem modificar a vinculação atual.

A. Google Play YouFs-A [7]. Com o patinete parado e ligado, finalize a comunicação do Tuya (sem excluir dispositivo da conta). Abra YouFs-A e veja se encontra o aparelho e se o ícone do display reage. Se solicitar desvincular, redefinir ou trocar propriedade, não confirme. Anote nome do aparelho e o que acontece. Se conectar normalmente, compare se os dados de velocidade/bateria aparecem.
B. Se não aparecer no WS, use o Google Play nRF Connect [30] com o Tuya fechado. Toque Scan, selecione o dispositivo que corresponde ao patinete, abra o anúncio e, caso permitido, Connect para listar serviços. Não toque em Write. Envie print dos serviços e informações de anúncio ou um log sem informações de conta/chaves. Se nenhum anúncio aparece, informe isso. Um teste com outro Android pode ajudar a observar a diferença entre anúncio e conexão ativa; não é necessário comprar novo celular.
C. Se houver somente dados via Tuya, a alternativa é solicitar ao fabricante o esquema de integração BLE e mapa DP específicos para a revisão, ou coletar logs BLE autorizados e limitados ao próprio equipamento.
D. Fotografias legíveis das etiquetas do display e controladora são úteis para diferenciar revisões HH20/YouFs-Z1. Não exponha QR de associação, PIN, chaves, identificadores privados ou serial completo ao divulgar os logs.
A inclusão de 70 km/h e alteração de amperagem depende de capacidades, especificações e proteção física independente de cada controlador; não há evidência de que a Z1 deste usuário permita essas alterações.

## 7. Referências consultadas
[1] https://www.mercadolivre.com.br/kit-controladora-para-patinete-eletrico-fostonsimilare-350w/up/MLBU3865088313
[2] https://www.mercadolivre.com.br/modulocontroladora-patinete-eletrico-youfs-z1foston-350w/up/MLBU5418236122
[3] https://shopee.com.br/Controladora-Patinete-Foston-S08-Pro-E-S09-Youfs-z1-350w-36v-Prateado-Youfs-i.403331736.23199529502
[4] https://www.aovofix.co.uk/collections/e-scooter-controllers/products/aovo-pro-tuya-smart-electric-scooter-controller-v1
[5] https://www.aovofix.co.uk/collections/newest-products/products/aovo-pro-tuya-smart-electric-scooter-controller-v2
[6] https://manuals.plus/ae/1005009323949452
[7] https://play.google.com/store/apps/details?id=com.yongfengshun
[8] https://apps.apple.com/us/app/youfs-a/id1615712353
[9] https://apps.apple.com/br/app/youfs-smart/id6752327594
[10] https://apps.apple.com/br/app/glidr/id6804245209
[11] https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_software_map_bt_bonding?id=Kcmeabmo402en
[12] https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md
[13] https://github.com/hjytry/tuya-ble-sdk (referenciado em [12]; revisar licença e versão antes de integração)
[14] https://github.com/Wheemer/local-tuya-ble/blob/main/README.md
[15] https://wiki.scooterhacking.org/doku.php?id=software
[16] https://github.com/CamiAlfa/M365-BLE-PROTOCOL
[17] https://github.com/ub4raf/Ninebot-PROTOCOL
[18] https://vesc-project.com/
[19] https://github.com/vedderb/vesc_pkg/blob/main/vesc_scooter_support/README.md
[20] https://play.google.com/store/apps/details?id=com.kcq.kcqscooter
[21] https://twodogs.com/docs/como-utilizar-o-app/
[22] https://githubhelp.com/vindeckyy/kcq-scooter-ble?type=intro (espelho; conferir repositório original)
[23] https://play.google.com/store/apps/details?id=com.lenzod.scooter
[24] https://github.com/Buryyy/SpeedPro
[25] https://www.iscooterglobal.co.uk/blogs/help-center/about-the-iscooter-app
[26] https://play.google.com/store/apps/details?id=com.mini.xbot
[27] https://github.com/dzikus/esphome-xbot
[28] https://play.google.com/store/apps/details?id=com.zydtech.pro365
[29] https://www.leeholmes.com/reverse-engineering-hiboy-btle-protocol/
[30] https://play.google.com/store/apps/details?id=no.nordicsemi.android.mcp
[31] https://developer.android.com/develop/connectivity/bluetooth/bt-permissions?hl=pt-br

As fontes são anúncios, documentação técnica, lojas oficiais e projetos de comunidade. Não houve acesso universal a todos os aplicativos, firmwares ou fóruns fechados. As declarações de terceiros não foram reproduzidas em placas da oficina.
