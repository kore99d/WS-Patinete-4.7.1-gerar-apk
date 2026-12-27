# Validação 4.3.0
510 verificações Java somadas (287 de outros módulos, 223 de FD50). Compilação Android SDK 34 / D8 concluída. APK assinado com o mesmo certificado da 4.2.0, verificado com apksigner v2/v3 e zipalign. versionCode 22.
- Vetores independentes de 129 bytes, sete fragmentos, 97 bytes de payload sintético: um byte de padding zero ou PKCS. INFO e resposta PAIR simulados avançam para ONLINE; quadro de leitura enviado após autenticação.
- Testes de todos os 16 tamanhos de padding parcial, rejeição de CRC incorreto, comprimento impossível, padding inválido, bloco adicional e chaves erradas. Validação de sequência, identidade e estado de vínculo permanece. A201 manteve verificação de padding zero.
- A nova evidência indica a categoria exata de falha sem bytes de credencial. Não há contorno, chaves de fallback, reset, escrita de ajustes Tuya nem flash.
- A resposta física de 129 bytes do usuário não foi fornecida como bytes brutos, somente como metadados. O motivo do erro anterior não é comprovado: padding PKCS é causa plausível confirmada como variante do protocolo na fonte oficial TuyaOpen. A autenticação física da 4.3.0 continua por validar.
- Nenhuma credencial do equipamento do usuário foi incorporada no APK ou fonte.
