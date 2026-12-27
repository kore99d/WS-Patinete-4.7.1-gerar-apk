# Relatório de validação — WS Patinete 3.6.0
- 241 verificações automatizadas: 198 preservadas + 43 da suite EbikeTests.
- Novos testes cobrem fragmentação, CRC/XOR, tamanho, opcode, rejeição de escrita Bafang, identificação, parâmetros, dados inválidos, unidades do CA3, ID/DLC do SLCAN e quadros FarDriver/Modbus.
- Incluem vetores sintéticos e um vetor de CRC FarDriver publicado; não são registros de uma bancada física.
- Compilação de todos os Java, D8, AAPT2, zipalign, apksigner e inspeção de manifesto concluídas. Consulte build-validation.txt. Android min 26, target 34, versionCode 15, versionName 3.6.0. Chave debug privada não acompanha o pacote.
- 109 entradas no catálogo (64 anteriores + 45 novos registros); 34 referências de firmware/protocolo (25 + 9).
- Nenhum telefone, adaptador USB ou veículo físico conectado ao ambiente. Não houve teste de instalação/runtime Android, rádio BLE, CAN ou conexão de hardware. Não se afirma funcionamento de todos os modelos.
- Bafang: somente consultas UART de configuração. KT/JN/FarDriver/Modbus e CAN: escuta. CA3: telemetria de stream. As versões incompatíveis devem permanecer no explorador diagnóstico. A autenticação Tuya FD50/v4 continua não integrada.
