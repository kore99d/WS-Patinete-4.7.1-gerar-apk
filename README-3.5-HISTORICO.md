# WS Patinete 3.5.0 — Multi veículos / diagnóstico de oficina

APK nativo Android 8+ (API 26), em português, sem servidor ou conta WS. Instale o APK dentro de APK/. Atualiza a instalação anterior se a assinatura corresponder. Não é uma versão homologada em veículos físicos.

## Começar
1. Ligue o equipamento e encerre a comunicação de outros apps sem excluir o vínculo existente. Abra **Conectar > Buscar equipamentos** e autorize as permissões Android. Essa busca não exclui aparelhos desconhecidos.
2. Selecione seu próprio equipamento; tente **Diagnóstico BLE** ou a opção de conexão oferecida. O seletor Android e USB OTG continuam disponíveis. Em Outros meios existe uma nova busca por serviços conhecidos (14 filtros OR, incluindo Tuya, NUS, FF00, FFE0, FFF0, F1F0, FE95, NAVEE D0FF). Ela é alternativa à busca abrangente, não garantia de cobertura.
3. Abra **Dispositivo e protocolo**. A opção **Identificar fabricante / firmware BLE** consulta apenas Device Information e Battery Service padrão, quando expostos. A versão retornada pode pertencer somente ao módulo rádio, não à placa do motor.
4. Selecione um perfil de protocolo compatível. Nunca envie consultas de BMS, display ou VESC por tentativa em placas desconhecidas. Use o explorador passivo quando não identificar o modelo.
5. Para JBD/Xiaoxiang (FF00/FF02/FF01) ou Daly A5 clássico (FFF0/FFF2/FFF1), escolha o novo perfil e vincule. Leia telemetria; JBD também permite identificação do modelo e leitura das células. Dados de bateria não representam corrente de fase, temperatura da controladora ou rotação. Valores ausentes ficam em branco. Em JBD, descarga é corrente negativa; a temperatura é o maior valor NTC reportado.
6. Para KCQ com FFF7 no serviço FFF0, toque em **Monitor KCQ — leitura FFF7**. Só são recebidas notificações; quadros válidos permitem visualizar velocidade, nível de bateria, código de falha e marchas informadas. Sem comandos de desbloqueio ou alteração de configuração.
7. Em **Oficina > Biblioteca de firmware e protocolos**, procure 25 referências por família, modelo ou placa. O catálogo geral tem 64 entradas (inclui agrupamentos e candidatos). Fontes e notas complementares estão no projeto. O app não baixa nem grava firmware binário.
8. **Perfis**: preserve e exporte parâmetros e evidências de identificação BLE, células JBD e marchas KCQ. Carregar perfil não transmite comandos. Exportação de diagnóstico inclui lista de anúncios/UUIDs, falhas de link, logs, identificação e valores lidos. Use **Oficina > Exportar diagnóstico** se nenhum aparelho conectar.

## Recursos preservados
- M365 legado 1.3.4: leitura e estacionamento apenas em hardware/revisão compatíveis.
- VESC: telemetria; limites temporários via USB apenas em versões suportadas e dentro dos limites lidos, com confirmação de imobilidade e retorno.
- Hiboy S2 Pro: ajuste experimental limitado, sem confirmação de retorno.
- Tuya A201 v3: sessão local experimental somente quando o fluxo autorizado corresponde ao aparelho. FD50/v4 é detectado, mas NÃO tem sessão autenticada integrada nesta edição. YouFs-A não conectou no veículo de referência do proprietário; Tuya funciona segundo o usuário. Não presumir que a revisão da unidade seja a de outro aplicativo.
- BLE e Bluetooth clássico, USB serial, registro passivo de displays, simulador e exemplo de firmware ESP32 de memória (sem saída de potência).

## Compilação
Abra o diretório no Android Studio com JDK 17, SDK Platform 34 e build tools 34.0.0; execute assembleDebug. Alternativamente, Linux: ./build-apk-linux.sh, com as dependências indicadas no script. O código e biblioteca USB local estão no ZIP. As ferramentas Android/JDK e Gradle não estão incluídas. A chave de assinatura privada usada para a distribuição não é incluída.

## Validação
198 verificações automatizadas passaram: 99 protocolo/simulador, 43 sessão Tuya v3 virtual, 14 seletor, 21 busca, 15 BMS/identidade, 6 KCQ. APK compilado, alinhado e assinatura Android v2/v3 verificada. Não houve dispositivo Android físico nem controlador físico disponível. Leituras novas são implementações experimentais baseadas em documentação; é necessário verificar revisão por revisão. Esta versão não certifica velocidade 70 km/h, amperagem superior à nominal ou segurança de nenhuma placa. Não há firmware comercial incorporado, tentativa aleatória de flash nem contorno de vínculo. Em ensaios, proteções independentes e limites certificados são indispensáveis.
