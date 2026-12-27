# Validação — 4.0.0 (26/12/2026)

353 verificações automatizadas passaram: 287 preexistentes e 66 do FD50 v4.2. Os testes novos cobrem:
- Vetor AES/CRC calculado independentemente por OpenSSL, preferência MTU, fragmentação, cabeçalho versão, montagem, fragmento órfão.
- Info e PAIR correlacionados; sessão só após resposta 2.
- ID virtual errado, não vinculado, versão diferente, resposta de novo vínculo, chave errada, timeout, variante de segurança adicional e callbacks antigos.
- Consulta e relatórios 8006/8007/8001, rejeição de dados malformados e replay.
- Verificação dos únicos comandos emitidos pelo percurso sintético (nenhuma escrita de DP, OTA ou comando de motor).

Build Java/D8/AAPT2 do APK: OK. Assinaturas APK v2 e v3: verificadas. Zipalign: OK.
Há avisos do compilador relativos ao uso de API Java 8/deprecações já presentes. Não são erros de compilação.
A validação é de lógica e build, NÃO teste de rádio, de interface em telefone, de importação via seletor Android, do cofre Android em hardware físico, nem de compatibilidade do scooter. Não há Android ou adaptador físico local para ensaiar.

## Próxima etapa concreta

Usar credenciais de vínculo autorizadas da controladora própria; estabelecer GATT, verificar UUIDs e observar se é FD50 4.2 clássico. Capturar relatório sem segredos. Se não autenticar, diferenciar a etapa antes de expandir o protocolo. Se autenticar, coletar DPs brutos em repouso, comparar com documentação do fabricante e homologar o mapa de cada modelo antes de permitir qualquer escrita.
