# WS Patinete 4.3.0 — FD50 Security V2 (compatibilidade de padding AES)

## Instalação e primeiro teste

1. Instale o APK 4.3.0 sobre a versão anterior (mesma assinatura, quando instalada a versão distribuída pelo projeto). Não é necessário remover o vínculo no Tuya.
2. Copie seu próprio arquivo `ws-tuya-perfil.json` para a pasta Downloads do telefone por um meio privado. O APK não contém credenciais de nenhum equipamento.
3. Ligue o patinete e encerre o Tuya no celular para liberar o link Bluetooth; não remova o equipamento da conta. Busque no WS, selecione o seu dispositivo, toque **Autenticar** e **Importar JSON**. Se houver um perfil clássico salvo, substitua-o pelo JSON novo. Confirme **Salvar e conectar**.
4. Aguarde **BLE AUTENTICADO**. GATT OK sozinho não significa sessão autenticada. A consulta dos Data Points começa automaticamente. Em **Dados BLE locais**, leia e salve o perfil de parâmetros observados.
5. Se a autenticação falhar, use **Copiar relatório completo (sem chaves)**. Não envie o JSON de autenticação, senha ou capturas que contenham chaves.

## Correção 4.3.0
O relatório físico da 4.2.0 mostrou que o dispositivo respondeu ao modo 0x0E: sete fragmentos, envelope de 129 bytes, sem rejeição de fragmentos. A etapa de validação do envelope falhou sem indicar o motivo específico. A rotina de criptografia oficial TuyaOpen usa preenchimento de bloco do tipo PKCS quando o comprimento não é múltiplo de 16: os bytes faltantes contêm a quantidade faltante; em comprimento alinhado, nenhum bloco adicional é inserido. O WS 4.2.0 aceitava exclusivamente zeros. Esta é uma causa possível e específica para o erro observado, mas não comprovada sem a resposta real.

A versão 4.3.0 aceita, no FD50, os dois formatos documentados de preenchimento: zeros ou o valor repetido da quantidade de bytes faltantes. Continua exigindo AES-CBC, comprimento, CRC, sequência, correlação de solicitação, vínculo e identidade. Não aceita CRC inválido ou blocos excedentes. TX V2 usa o preenchimento de bloco parcial do TuyaOpen; o restante do protocolo de leitura permanece igual. A201 clássico mantém seu comportamento de padding com zeros. A nova evidência de diagnóstico distingue ENVELOPE, BLOCK, LENGTH, CRC, SEQ, PADDING, AES, correlação e versão, sem mostrar o conteúdo recebido nem chaves. Rejeições não mudam as credenciais e não tentam outra chave ou modo.

Foram reproduzidos em teste 129 bytes/7 fragmentos com vetores OpenSSL independentes e credenciais fictícias, incluindo avanço INFO -> PAIR -> ONLINE em simulador. Isso não constitui validação física do equipamento do usuário.

**Não refaça o procedimento de obtenção de chaves.** A atualização preserva o cofre de perfis da versão anterior; selecione o perfil salvo ou importe novamente o mesmo JSON autorizado, apenas se necessário.

## Alterações anteriores

- Detecção FD50 Security V2 pela ativação no segundo byte do anúncio (bit 3). Um anúncio com apenas suporte V2 não autoriza reprovisionamento.
- Preservação dos dados reais da busca ao selecionar autenticação pelo endereço BLE.
- Importa `uuid`, `device_id`, `local_key` e `sec_key` ou `secKey`; valida campos e salva as chaves no mesmo cofre protegido pelo Android Keystore. Perfis clássicos antigos continuam legíveis.
- O canal V2 usa flags 14/15 e o material completo das duas chaves; clássico usa 4/5. Valida CRC, comprimento, correspondência de ID virtual, versão e vínculo existente antes de abrir sessão. Somente resposta PAIR 2 é considerada vínculo existente confirmado. Sem downgrade automático.
- Identifica respostas FD50 4.7/4.8 V2. Outros protocolos permanecem como na versão anterior. Não implementa provisionamento 11/12, unbind, firmware nem autenticação por certificado.
- Corrige o ACK de relatórios v4 (sete bytes de cabeçalho mais status), respeita relatório sem ACK e trata os dois formatos de timestamp. Responde apenas a solicitações autenticadas de hora.
- Código real, testes de protocolo e simulação; **nenhuma sessão física com o patinete foi executada neste ambiente**. IDs, tipos e escalas dos Data Points ainda precisam ser mapeados no equipamento real. Não aplica velocidade, corrente ou trava Tuya por tentativa/erro.

## Compilar

Android SDK platform 34, build-tools 34.0.0, JDK 17 ou superior e zip. Abra o projeto no Android Studio ou execute `./build-apk-linux.sh` conforme as dependências descritas no script. Execute `./tests/run.sh` para testes Java locais. O arquivo de assinatura de desenvolvimento não acompanha o pacote.

## Referências

- TuyaOpen, código oficial de criptografia (funções de alinhamento/parcial PKCS e AES-CBC): https://github.com/tuya/TuyaOpen/blob/2022c929f4df95452960757e884621eb3cf147f4/src/tuya_cloud_service/ble/ble_cryption.c
- Pesquisa de segurança V2 e compatibilidade comunitária: https://githubhelp.com/timlaing/ha_tuya_ble/issues/181
- Detecção de ativação em anúncio e DEVICE_INFO: https://githubhelp.com/timlaing/ha_tuya_ble/issues/183
- Implementação comunitária de derivação e interpretação: https://github.com/timlaing/ha_tuya_ble/tree/main/custom_components/tuya_ble/tuya_ble
- Código-fonte público do firmware TuyaOS (espelho): https://github.com/electron-01/TLSR8250/blob/8af57b976243995ae1bbdf58f77c8766e9c659a4/software/TuyaOS/components/tal_ble_protocol/src/tuya_ble_data_handler.c (checagem dos modos, INFO, PAIR, ACK)
- Protocolo FD50 clássico: https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md

Implementação Java própria, não uma cópia de firmware. As referências descrevem convenções de protocolo; não comprovam compatibilidade física específica com o patinete.
