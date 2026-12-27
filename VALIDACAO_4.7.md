# Validação 4.7.0
- Corrigido SN de escrita DP independente da sequência do envelope, de acordo com o comportamento observado no APK autorizado. Reinicia após autenticação.
- Testes separados para o comando P4 em Security V2 com primeiro SN 1, segundo SN 2, ACK com identificação correta e releitura necessária. Resposta de transporte isolada não confirma o farol.
- Resultado de último ajuste persistente durante a sessão e cópia do diagnóstico sem credenciais. Comparação de referência por identidade autenticada, sem comandar a controladora.
- 579 verificações automatizadas (incluindo 16 de mapa). APK compilado e assinado; sem teste físico dos ajustes neste ambiente.
- Limites de velocidade do Tuya confirmados pelo usuário, sem mapeamento validado; não se envia escrita nos DPs desconhecidos.
