# Validação 3.4.0
## Executada neste ambiente
- Testes JVM para protocolos e simulação anteriores (99 verificações).
- Novo teste Tuya local, vetor AES produzido independentemente com OpenSSL, CRC, autenticação em dispositivo virtual, correlação de resposta, fragmentação, corrupção, parsing DP, recusa de vínculo existente e timeout. Resultado e contagem em build-validation.txt.
- Compilação Java/dex e recursos, APK de depuração, manifesto e assinatura Android, zipalign. Sem SDK Tuya ou INTERNET.
- Não havia Android/rádio/patinete físico acessível. Nenhum ensaio real de conexão ou de motor foi realizado, nem teste instrumentado de UI. A validação JVM não comprova interoperabilidade física.

## Teste em bancada pendente — comunicação com motor sem alimentação/saída inibida por proteção independente
1. Instalar e abrir o APK em Android 8+; tocar Buscar equipamentos; conceder permissões; confirmar lista e botão Parar.
2. Encontrar um periférico BLE de referência, uma controladora e um display; registrar modelo, firmware, anúncio e UUIDs; confirmar separadamente GATT e sessão de aplicação.
3. Em equipamento próprio A201 v3 sem vínculo e no modo de pareamento indicado pelo fabricante, selecionar Conectar localmente e confirmar explícita e conscientemente. Deve guardar chave, vincular, reconectar, autenticar e mostrar os DPs quando reportados. Se falhar, exportar log de diagnóstico, sem tentar substituir chaves ou reenviar vínculo.
4. Confirmar que dispositivo vinculado por outra aplicação sem chave própria não recebe provisionamento.
5. Desconectar/reconectar a unidade recém-vinculada via nova busca. Reiniciar Android e confirmar chave local retida. Testar interrupção durante vínculo sem gerar nova chave.
6. Salvar/atualizar perfil, exportar e importar JSON, carregar e verificar que não transmite ao motor. Verificar DPs históricos e ausência de chaves nos arquivos.
7. Testar FD50, v4, clássico, USB e famílias já documentadas; não contar simples descoberta como controle.
8. Para teste auxiliar da interface com ADB, executar tests/phone-smoke.sh com dispositivo conectado e APK já instalado. Não envia comandos de motor.


## Adições na 3.3
- 14 verificações JVM da lógica do seletor: callback moderno, resultado legado, ordem diferente, endereço inválido ou divergente, eventos duplicados, atrasados, cancelamento e falha. Total: 156 verificações (99 + 43 + 14).
- Compilação/assinatura do APK e permissões conferidas. Não houve teste instrumentado no Android.
- Bancada pendente: escolher o dispositivo via seletor BLE no Android 13+, confirmar associação, tentar conexão direta; se falhar, testar lista de associações com espera de 2 min. Testar alternativa clássica se o fabricante usar SPP. Exportar diagnóstico JSON após a falha. O funcionamento do seletor nativo e da conexão real depende do Android e do equipamento.


## Adições na 3.4
- 18 verificações da lógica de filtros e plano de busca; total: 174 (99 + 43 + 14 + 18).
- APK compilado, dex gerado, assinatura e alinhamento verificados. Nenhum SDK Tuya ou permissão INTERNET.
- Validação em Android físico pendente: executar busca Tuya avançada (callback padrão/estendido + PendingIntent), interromper durante cada etapa e conferir que os callbacks não retomam busca; sair da aplicação durante a entrega alternativa; validar limpeza na expiração, selecionar dispositivo, testar GATT, exportar JSON. Testar a busca por endereço conhecido após associação. Não tratar testes JVM como testes de rádio.
