# WS Patinete 4.4.0 — monitor Tuya local e mapa de funções

## Resultado físico confirmado na 4.3.0

O relatório real recebido confirma BLE FD50, Tuya BLE 4.7 Security V2, autenticação de vínculo existente, consulta e 19 DPs. Cinco envelopes passaram AES/CRC com preenchimento PKCS. Esta versão preserva a implementação de autenticação; NÃO foi testada no patinete físico antes da distribuição.

## Instalação

Instale o APK por cima da 4.3.0 (mesmo applicationId e assinatura de debug). Não desinstale a versão anterior para preservar o perfil protegido pelo Android Keystore. Conecte pelo perfil salvo e, após o primeiro relatório, o monitor é aberto automaticamente. A aba Monitor mostra cada DP, tipo, valor e idade. A consulta de 10 s é opcional e depende de o firmware emitir relatórios; dados antigos não viram amostras inventadas. O registro recebe no máximo 20.000 linhas por sessão, preservadas até início de uma nova tentativa Tuya. Exporte antes de iniciar nova sessão.

- Gráfico selecionável por DP numérico, com mínimo e máximo da série. Marcar referência: compare com o estado atual e veja quais DPs mudaram.
- Salvar parâmetros como perfil: captura a leitura e os campos locais, nunca escreve automaticamente.
- Exportar CSV dos DPs; copiar somente parâmetros recebidos.
- Ajustes Tuya: importa mapa JSON com `function`, `status_range` e `local_strategy` exportados da conta do proprietário. O mapa é normalizado, exige pelo menos três IDs/tipos observados correspondentes e confirmação explícita de que pertence ao equipamento, e é associado à identidade autenticada. O mapa não contém chaves nem altera o vínculo.
- Escalas, unidades, códigos e faixas só aparecem a partir da definição correspondente. Sem mapa, as funções de mobilidade são referências provisórias e a lista conserva os valores brutos.
- Escrita de acessórios: somente iluminação e unidade de medida, quando o mapa indica permissão e tipo compatíveis, conversão direta e valor atual recente. Usa FD50 v4 0x0027; precisa de resposta correlacionada e relatório de valor efetivo. Sem resposta, sem confirmação e sem repetição automática. Não validada fisicamente.
- Corrente, velocidade, modos de condução, trava de roda, cruzeiro, partida e outros controles de movimento não são habilitados automaticamente: exigem mapeamento exato e validação física das faixas, segurança e efeitos. Não há upload de firmware nem bypass de autenticação; nenhuma garantia de compatibilidade universal.

## Compilar

Android Studio: JDK 17+, SDK 34, Gradle Android Plugin conforme build.gradle. Abra a raiz do projeto, sincronize e compile assembleDebug.

Linux CLI: instale JDK, Android SDK platform 34 e build-tools 34.0.0. Execute `./build-apk-linux.sh`. Requer D8 da versão fixada no script; se necessário baixa do Google com checksum verificado. Uma chave de debug nova gera assinatura diferente e não atualiza o APK distribuído. A chave privada usada no APK distribuído não é incluída.

Testes: `./tests/run.sh`. Para testar importação JSON no JVM, use `JSON_JAR=/caminho/json-20240303.jar ./tests/run-dp-map.sh` (dependência apenas de teste). Validação detalhada em build-validation.txt e VALIDACAO_4.4.md.

## Referências técnicas

- Tuya Ride Development Guide: https://developer.tuya.com/en/docs/iot/mobility_development_guidelines?id=Kfme01kf7zw31 — DPs variam por produto.
- Tuya e-bike standard DP examples (chinês): https://developer.tuya.com/cn/docs/iot/smart-ebike?id=Kfmu14xaa38le — referências, não comprovação do patinete.
- Receita de painel de mobilidade: https://developer.tuya.com/cn/miniapp-codelabs/codelabs/panel-outdoor-guide/index.html
- Documentação comunitária FD50 v4: https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md — 0x0027, cabeçalho 5 bytes, KLV v4. ACK não prova mudança na MCU.
- Tuya SDK data_handler.c usado na pesquisa da 4.3: função tuya_ble_handle_dp_data_write_req, valida versão 0, devolve cabeçalho e status.
- Origem do formato de mapa: https://github.com/vineetchoudhary/tuya-local-key/blob/main/tuya_devices.py — exports function/status_range/local_strategy.

Nenhuma chave real, identificação individual do usuário, relatório de diagnóstico pessoal ou cópia de APK de terceiros foi incluída.
