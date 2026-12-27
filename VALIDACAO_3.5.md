# Validação WS Patinete 3.5.0
- 198 checks automatizados aprovados (99 + 43 + 14 + 21 + 15 + 6).
- Compilação Java, D8, empacotamento AAPT2, zipalign e apksigner concluídos.
- APK debug Android 8+, target 34, versionCode 14. Assinaturas v2/v3 verificadas.
- Testes são unitários e de protocolo com dados virtuais e exemplos públicos. Não executado em telefone/emulador Android; sem rádio nem veículo físico conectado neste ambiente. Não comprova conexão de nenhum modelo.
- Avisos Java de opções source/target 8 e APIs obsoletas são registrados no build-validation.txt, sem falha de compilação.
- Novos protocolos: JBD, Daly A5, KCQ passivo e padrão SIG. Experimentos em bancada, sem flash ou novos atuadores. Tuya FD50/v4 não autenticado.
