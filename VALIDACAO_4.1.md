# Validação do WS Patinete 4.1.0

- 361 verificações automatizadas aprovadas (287 existentes antes da 4.0; 74 FD50, incluindo 8 novas).
- Novas: contagem de fragmentos e envios, cabeçalho de versão incompatível, metadados autenticados de DEVICE_INFO, evidência do código de recusa PAIR, ausência dos campos de credenciais no relatório, ID curto com preenchimento, fragmentos malformados, recusa de fila.
- Java/D8/AAPT2: compilado. APK versão 4.1.0, versionCode 20, Android mínimo 8 (API 26) e target API 34. Assinatura v2/v3 e zipalign verificadas. Mesmo certificado de teste da versão 4.0. Não inclui chave privada.
- Avisos Java 8/uso de APIs descontinuadas: não são erros de compilação.
- Nem os testes unitários, nem a assinatura ou compilação confirmam conexão física. Não há rádio BLE ou patinete de bancada acessível neste ambiente. A interface Android e o efeito real de janelas do sistema sobre o fluxo exigem teste no dispositivo. Criptografia adicional FD50 e comandos de motor não implementados.
- Teste recomendado: instalar sobre 4.0, forçar parada do Tuya, manter patinete parado, conectar perfil autorizado, observar diagnóstico até confirmação ou erro, copiar relatório. Se houver falha, isolar leitura GATT e resposta da característica opcional FD50 00000003. Não reiniciar vínculo nem transmitir comandos desconhecidos.
