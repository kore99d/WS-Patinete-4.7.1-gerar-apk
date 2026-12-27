# WS Patinete 3.9.0 — diagnóstico de conexão Test/Tuya
Atualização Android 8+ (API 26–34 como alvo, compatível com execução Android 15 sujeita a teste físico). APK debug assinado em APK/. Preserva código e funções da 3.8, veja README-3.8-HISTORICO.md.

## Caso relatado
Dois prints da versão 3.8 mostraram o nome de anúncio "Test", sinal -82 dBm, endereço [redigido], Android API 35, permissões concedidas, 43 eventos de busca, descoberta GATT concluída com status 0 e ausência de sessão autenticada. Na segunda imagem o cabeçalho estava OFFLINE e indicava desconexão; o diálogo ainda mostrava o snapshot anterior. Isso confirma que houve uma descoberta GATT, mas não comprova a causa da queda, protocolo exato nem sessão autenticada.

## Como testar
1. Atualize o APK sem remover a versão anterior se a assinatura for compatível. Se for necessário remover, exporte os perfis primeiro.
2. Mantenha o seu equipamento próprio imobilizado, telefone próximo, desligue outros aplicativos que possam usar a conexão BLE. Não remova vínculo nem apague dados do Tuya.
3. Use Buscar equipamentos, selecione Test apenas se confirmado que pertence à sua controladora. O WS fará a descoberta BLE e abrirá o diagnóstico ao vivo. Não haverá diálogo genérico A201/FD50 para anúncio sem identidade v3. A seleção e conexão não enviam comandos de motor.
4. Aguarde concluir ou falhar, toque **Copiar relatório completo** e cole no chat. O relatório preserva o inventário GATT e o histórico mesmo desconectado. Inclui endereço e anúncio do seu equipamento; não é necessário enviar senha, conta ou chave.
5. Se o Tuya for necessário para ativar o anúncio, utilize Reconectar após usar o Tuya ou GATT já conectado (Tuya) conforme README-3.8-HISTORICO.md. O relatório será aberto ao tentar conectar após a observação.
6. Se houver GATT, a opção Ler identificação padrão consulta atributos SIG disponíveis. Não equivale a autenticação Tuya. Abrir serviços e perfis é opção avançada.

## Alterações
- Um toque inicia diagnóstico GATT para anúncios Tuya sem identidade A201 v3 comprovada. A201 v3 candidato mantém confirmação de pareamento/seleção de opção.
- Não abrir uma janela de seleção repetida para o mesmo equipamento enquanto está conectando. Tocar no alvo ativo abre relatório. Impede outra seleção durante tentativa e pede confirmação para trocar equipamento conectado.
- Diagnóstico vivo separado de conexão, descoberta, autenticação. Botão de cópia gera relatório atual, não snapshot antigo. Mostra último nome/endereço/sinal, UUIDs anunciados, AD, metadados, inventário observado de serviços/características/propriedades, classificação e histórico dos callbacks. O inventário é retido na memória depois da queda até começar outra tentativa; copie antes de repetir ou fechar o app.
- Diferencia FD50 e A201 no anúncio e identifica os pares publicados de características dentro do serviço correto. Não presume versão de protocolo, função de DP ou autenticação. Serviço 1910 permanece candidato de provisionamento.
- O exportador JSON incorpora o relatório e identifica corretamente a versão 3.9.0.
- Etiqueta GATT OK somente após descoberta, distinta de BLE autenticado. Sem alterações nos comandos comerciais, sem flash, sem desassociação, sem extração de credenciais.
- 110 registros de famílias/modelos e 35 referências preservados.

## Validação
287 verificações automatizadas de lógica, protocolo e simulação passaram; oito novas verificações de evidência GATT. Build e assinatura verificados. A captura do usuário confirma descoberta GATT na versão 3.8, não demonstra a versão 3.9 executando no telefone. A nova interface ainda requer validação física. A autenticação FD50/Tuya v4 não está implementada; uma sessão legítima e identificação dos Data Points ainda são necessárias para leitura ou controle específico.

## Recompilar
Android Studio: JDK 17+, plataforma Android 34 e Build Tools 34.0.0, assembleDebug. Linux: ./build-apk-linux.sh. Testes: ./tests/run.sh. SDK/JDK e chave de assinatura são dependências externas. APK com assinatura de debug da sequência anterior, versionCode 18, app ID preservado. Arquivo não é release de produção.
