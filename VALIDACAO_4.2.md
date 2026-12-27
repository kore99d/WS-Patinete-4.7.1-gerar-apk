# Validação 4.2.0
- 459 verificações Java somadas: 287 nos módulos existentes e 172 em FD50 clássico/Security V2. Vetores de MD5/AES e CRC gerados independentemente com Python/OpenSSL sobre dados fictícios.
- Cobertura de seleção de modo, anúncios truncados, ausência da SecKey, chaves erradas, vínculo/ID divergentes, recusa de certificado adicional, autenticação simulada, leitura, replays, ACK, timestamp, respostas de hora e ausência de comando de motor.
- APK compilado com SDK Android 34 + D8, verificado com apksigner (v2/v3), alinhamento verificado. Mesmo certificado da versão 4.1.0. Versão de aplicação 4.2.0, versionCode 21.
- Arquivo de autenticação real fornecido pelo usuário não integra a distribuição. Exemplo contém valores fictícios. Não foi feita tentativa de login ou consulta à nuvem.
- Não há teste de rádio, dispositivo físico ou comandos de ajuste Tuya. Resultado de autenticação no patinete é pendente; a variante V2 corrige uma incompatibilidade documentada do anúncio e não constitui comprovação de que a sessão se estabelece.
