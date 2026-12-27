# WS Patinete 4.5.0 — Smart Mobility
Atualização do aplicativo Android já autenticado pelo BLE FD50 v4.7 (Security V2). Mantém a identidade, os perfis e o projeto anteriores.

## Instalação e uso
1. Instale o APK de depuração por cima da versão 4.4/4.3 (mesmo identificador e certificado); não desinstale nem limpe os dados se deseja manter o perfil autenticado.
2. Feche o Tuya, abra WS Patinete e conecte ao equipamento autorizado com seu perfil já salvo. Não remova o vínculo do Tuya.
3. Após a autenticação local e leitura de DPs, abra Monitor e toque **Ativar os 7 ajustes Smart Mobility**. Confirme que o perfil corresponde ao equipamento. O vínculo não transmite comandos. Todos os 14 DPs documentados devem ter sido recebidos com tipos compatíveis.
4. Abra Ajustes. Com veículo parado e sem ocupante, comece pelo farol. Selecione o estado desejado, confirme e aguarde resposta e releitura. Não confunda envio, ACK e valor reportado.
5. Salve a configuração lida em perfil; exporte CSV para analisar monitoramentos. Perfis de parâmetros não são flash do firmware e não são aplicados automaticamente. Não ocorrem retransmissões automáticas de ajustes.

## Esquema efetivo do produto 7k4r1iry
A base embutida foi derivada apenas das definições de funções, status_range e local_strategy do export autorizado. Não contém credenciais, identificadores individuais ou valores atuais.
- Ajustes: DP 1 antifurto booleano (a polaridade e o efeito mecânico devem ser verificados fisicamente; não é freio de emergência), 8 farol, 11 unidade km/milha, 13 cruzeiro, 14 três modos de fábrica, 16 tipo de partida, 26 solicitação de diagnóstico (somente true).
- Leituras: DP 2 velocidade, 3 bateria %, 5 distância parcial, 6 tempo da viagem, 12 distância total, 19 estado da bateria, 25 estado de falha. Escalas conforme o mapa.
- DP 27, 38, 101, 102, 103 permanecem leituras brutas sem significado comprovado.
- Não há comando documentado para aumentar os limites de corrente ou velocidade, nem telemetria documentada de corrente, tensão ou temperatura nesse produto. O campo máximo do DP de velocidade é uma faixa de representação, não uma capacidade aprovada.
- Ajustes relacionados a condução e diagnóstico exigem confirmação de imobilidade e leitura de velocidade zero recente. Qualquer dispositivo real exige validação física. O software não é intertravamento elétrico de segurança.

## Compilar
Use Android Studio + JDK 17, SDK 34, AGP conforme build.gradle, ou execute build-apk-linux.sh com SDK 34, build-tools 34.0.0, R8 8.5.35 e JDK. Consulte DIRETRIZES_DESENVOLVIMENTO.md e arquivos de validação. Para atualizar a instalação, é necessário assinar com o mesmo certificado. A chave privada de assinatura não é distribuída. O APK incluído já está assinado.

## Validação
Testes de protocolo e estado são sintéticos; não há acesso a patinete físico deste ambiente. A sessão 4.3 foi comprovada pelo relatório do usuário. A nova escrita de ajustes ainda requer confirmação física. Nenhum firmware comercial é modificado.
