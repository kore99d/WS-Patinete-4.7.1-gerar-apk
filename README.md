# WS Patinete 4.7.0 — correção de escrita Tuya FD50 P4
Atualização da versão 4.6, com o mesmo identificador de pacote, certificado e perfis. Instale por cima para manter a autenticação.

## Problema relatado
O equipamento real autentica e reporta DPs, mas nenhum ajuste do WS tem efeito físico; no Tuya os limites de velocidade funcionam.

## Alteração de protocolo
A inspeção de interoperabilidade do APK fornecido pelo usuário confirmou que o delegado P4 Security usa escrita 0x0027, KLV com comprimentos de 2 bytes e um contador de dados independente reiniciado após pareamento. O código anterior usava a sequência de transporte também no cabeçalho de dados. Agora os dois contadores são independentes; o primeiro SN de escrita é 1, o cabeçalho de resposta é conferido pelo SN de dados e o ACK do envelope pela sequência de transporte. A documentação pública TuyaOS descreve o SN de eventos consecutivos: https://developer.tuya.com/en/docs/iot-device-dev/Callback-BLE?id=Karulz5ody97z . O formato 0x0027 está documentado em https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md .
Não se afirma que o contador era a única causa da falha física.

## Teste objetivo
1. Feche o Tuya e conecte com o perfil autorizado salvo no WS.
2. Abra Ajustes. Caso necessário ative o perfil Smart Mobility como na 4.5.
3. Com o veículo estacionado, selecione Farol e altere o estado. Aguarde a resposta e verifique o farol fisicamente.
4. Se falhar, toque **Copiar diagnóstico do ajuste** e envie o texto de cronologia. Ele não contém chaves, mas mostra DP, estado anterior/solicitado, SN, ACK, releitura e resultado. Não é necessário reinstalar antes de reportar.

## Descoberta dos limites
A informação do usuário confirma que o Tuya oferece ajuste de velocidade, mas não fornece os IDs, escalas e faixa de escrita. Não deduzir da presença de DPs 101–103.
Em Monitor: consulte os dados e use **Salvar referência para comparar limites no Tuya**. Feche a conexão WS, ajuste somente um limite para menor valor no Tuya com o veículo parado, desconecte o Tuya, reconecte o mesmo equipamento no WS, consulte os dados e selecione **Comparar com referência salva**. A referência de inteiros brutos permanece no Android e é associada à identidade autenticada, sem armazenar chaves nela. Envie o resultado da comparação. Não há escrita por tentativa, nem aumento de corrente sem comando comprovado.

## Estado
Mantém 7 ajustes declarados, autenticação, perfis e ferramentas da 4.6. A compilação e verificação de protocolo são sintéticas. O comportamento físico da escrita ainda precisa ser confirmado na controladora. Não incorpora o APK Tuya, credenciais do usuário nem código proprietário do fornecedor. Consulte os históricos e diretrizes.
