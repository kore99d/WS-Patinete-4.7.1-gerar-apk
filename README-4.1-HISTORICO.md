# WS Patinete 4.1.0 — conexão FD50 e diagnóstico de desconexão

## Instalação
1. Instale o arquivo APK da pasta APK **por cima** da versão 4.0, mantendo o mesmo aplicativo e perfil protegido no aparelho. O APK desta distribuição usa a mesma chave de teste da versão anterior. Não desinstale o Tuya e não remova o vínculo do equipamento.
2. Force a parada do Tuya sem limpar dados. Ligue somente seu equipamento, mantenha-o parado e próximo do celular.
3. No WS, toque **Conectar Tuya com perfil salvo**; confirme o endereço. Se necessário, faça uma nova busca, selecione o patinete e autentique com o perfil autorizado. Não há chaves específicas embutidas no APK.
4. Aguarde o resultado FD50. Se falhar, permaneça no Diagnóstico BLE e toque **Copiar relatório completo (sem chaves)**. O relatório inclui as etapas de aplicação, contadores de quadros, códigos de GATT, flags de segurança, versão observada e cronologia. Não inclui o material criptográfico.
5. Para ensaio isolado do rádio, use **Reconectar sem autenticar (diagnóstico)**; quando GATT estiver aberto, use **Consultar recurso FD50 de leitura**. A leitura 00000003 é opcional e não envia comandos de motor. O conteúdo não é registrado, somente sucesso/código/comprimento. A presença do recurso é uma indicação de possível criptografia de camada de link (não comprova que ela seja obrigatória).
6. Se autenticar, toque **Consultar dados Tuya autenticados**. Os dados são brutos e ainda não têm mapa de comandos certificado.

## Correções
- O WS não derruba automaticamente uma autenticação FD50 já vinculada por um simples onPause; uma janela do sistema pode causar a pausa. Cancelamento finito de tentativa em segundo plano; ao destruir a atividade, fecha o link.
- Espera de 120 ms após habilitar notificações; fila GATT sequencial; comparação de identidade de atributo por serviço, UUID e instância, além do escopo do GATT atual.
- Diagnóstico preserva etapa, motivo, status e tamanho/flag dos envelopes, sem imprimir chaves e IVs. Diferencia fila local, CCCD, escrita, resposta criptográfica e recusa de vínculo. Rejeição de uma tentativa de autenticação encerra a sessão; não força repetição de comandos.
- Atalho explícito para o perfil salvo (inclui último endereço gravado pelo WS); nunca adivinha qual equipamento outro app usou.
- Mantém perfis de ajustes, demais protocolos, simulação e modos de bancada da 4.0.

## Limitações
Implementação de autenticação local clássica Tuya FD50 4.2, com credencial de vínculo legítima; compatibilidade física com o patinete Smart Mobility All-in-One Bluetooth ainda não comprovada. Variantes com criptografia adicional não são implementadas. A leitura opcional identifica disponibilidade e resposta do recurso, não contorna a proteção.
Não há alteração de velocidade, corrente ou trava em Tuya FD50, firmware/OTA, reset, remoção de vínculo ou tentativa de obter chaves. Não confundir link GATT com autenticação de aplicação.
Simulação e testes unitários não são certificação de proteção elétrica, controle ativo ou compatibilidade física.

## Construção
Abra a pasta no Android Studio (JDK 17, SDK 34, AGP conforme build.gradle). Para compilar por terminal Linux: ./build-apk-linux.sh (ver pré-requisitos no script). O script usa SDK local, R8 verificado por SHA256, JDK e ferramenta zip. Uma chave debug própria é criada se DEBUG_KEYSTORE não for indicado; com outra assinatura, não será possível atualizar diretamente o APK instalado. A chave privada de assinatura anterior não é distribuída.

## Referências técnicas
- Documentação Tuya Port SDK: https://developer.tuya.com/en/docs/iot-device-dev/Porting-Guide-BLE?id=Kam0xjtz4n6e0
- Porta BLE Tuya: https://developer.tuya.com/en/docs/iot-device-dev/Port-BLE?id=Karulvcxm2bf5
- Referência comunitária de FD50 clássico (outro hardware): https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md
- Leia os documentos históricos README-4.0-HISTORICO.md e DIRETRIZES_DESENVOLVIMENTO.md para continuidade.
