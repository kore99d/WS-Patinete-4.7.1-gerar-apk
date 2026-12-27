# WS Patinete 3.4.0 — busca avançada e BLE local, sem conta
Candidato Android nativo em português para oficina, pesquisa de protocolo e bancada. Android 8+ (API 26), pacote com.ws.eletronica.voltbench. APK de depuração; mesma assinatura das últimas versões construídas neste projeto.

## Instalar
1. Extraia este ZIP. No próprio Android instale o APK da pasta APK. Não precisa instalar Tuya Smart/Smart Life, criar projeto, fazer login nem ter internet.
2. Abra WS Patinete, aba Conectar. Toque **Buscar equipamentos**. Autorize dispositivos próximos e, quando solicitado, localização precisa; o app não lê a posição. A busca inclui BLE padrão, BLE estendido e Bluetooth clássico; pode levar aproximadamente um minuto; pare quando encontrar o equipamento.
3. Toque no equipamento da sua oficina. Se identificado como **BLE local v3**, a opção **Conectar localmente** usa o fluxo descrito abaixo. Para outros modelos, **Diagnóstico BLE** estabelece o link GATT e mostra UUIDs se o dispositivo aceitar a conexão.
4. Se o patinete não aparece na busca do WS, toque em **Encontrar pelo Android** (novo botão direto na tela Conectar). Escolha BLE primeiro, selecione o equipamento e confirme a associação. Se não aparecer, use a opção Bluetooth clássico. A associação não significa que o link GATT/SPP ou a autenticação tenha sido estabelecida.
5. Em Outros meios > Reconectar dispositivo associado ao WS, selecione a associação que você autorizou e escolha BLE direta, aguardar BLE por 2 minutos, ou SPP conforme o equipamento. A lista não acessa associações de outros aplicativos. Endereços aleatórios podem mudar.
6. Em Oficina > Conexão Tuya — opções, continua disponível a busca prolongada. Se ainda falhar, exporte o diagnóstico JSON, agora com a etapa de seleção do Android e o endereço retornado pelo sistema.

## Busca avançada (3.4)
Em Conectar → Encontrar pelo Android → **Busca avançada Tuya (filtros + Android)**, tente a busca focada. Ela percorre BLE padrão com filtro, BLE estendido quando suportado e entrega alternativa de anúncios pelo Android. Aguarde o ciclo (aprox. 75 s quando as três etapas executarem). Se encontrar o equipamento, toque nele. A associação não significa autenticação.
Em Outros meios → **Buscar pelo endereço do equipamento**, informe o MAC que o Android apresentou ou use a associação anteriormente selecionada. A busca apenas verifica o anúncio desse endereço. Não tente adivinhar endereços.
O diagnóstico JSON agora inclui metadados do scan. Caso não conecte, exporte pela Oficina.
A análise dos APKs fornecidos está em ANALISE_APK_TUYA.md. Nenhuma biblioteca ou código comercial foi incluído. Não há implementação de beacon proprietária ou credencial extraída.

## Pareamento local v3 (experimental)
O protocolo implementado corresponde ao caminho A201 (características 2B10/2B11), com anúncio A201 + fabricante 07D0 válido + versão 3. O anúncio criptograficamente decodificável fornece a identidade pública da unidade; não é senha nem prova de controle. O vínculo só é iniciado quando o anúncio recente indicar dispositivo sem vínculo, e o usuário confirmar que ele está em modo de pareamento autorizado do fabricante, imobilizado, na oficina. Feche outros aplicativos que possam manter o rádio conectado.
- O app cria uma chave local e ID aleatórios, grava os dados em cofre Android Keystore antes da operação, solicita o vínculo clássico e exige uma reconexão com identificação e autenticação criptografadas. A geração de chave não emprega credencial da Tuya. O protocolo legado de provisão usa mensagens sem criptografia: faça somente na bancada, longe de terceiros.
- Se ocorrer falha ou interrupção após o envio, o app não gera outra chave nem repete automaticamente a vinculação. A próxima seleção tenta validar a chave anterior. Desinstalar o app apaga o cofre; os perfis de parâmetros exportados **não** contêm as chaves.
- Um dispositivo vinculado por outro app e sem chave previamente gerada pelo WS não pode ser autenticado por esse fluxo. O WS não remove vínculos existentes, não extrai credenciais nem tenta senhas; nenhuma redefinição é executada. Modos proprietários FD50, v4, Wi-Fi e Mesh não têm pareamento local implementado.
- A autenticação é reportada apenas depois da resposta de sessão criptografada. Depois o app consulta status e recebe DPs simples (e relatórios com timestamp). Os IDs, tipos e valores são brutos; não inferimos significado, escala nem unidade. Não existe escrita de DP de motor, velocidade, corrente ou trava para essa família. A consulta pode não retornar dados em determinados produtos.
- A pesquisa internacional de referência realizou pareamento local de um sensor SGS01 protocolo 3.1. Não se trata de validação de patinetes.

## Outros protocolos
O catálogo e diagnósticos das versões anteriores estão preservados. Xiaomi M365 legado, VESC, Hiboy, ponte FFE0 e emulador ESP32 têm escopos específicos; ver RESEARCH_COMPATIBILIDADE.md. GATT, SPP e USB serial não implicam compatibilidade com todos os comandos. Nenhum comando genérico é enviado a dispositivos identificados como Tuya. Os controles de bancada mantêm as regras de cada protocolo já existente, e as metas do simulador não são instruções para equipamentos comerciais.
Use dinamômetro protegido, motor imobilizado nos testes de comunicação e proteção física independente do telefone; nunca trate o app como parada de emergência certificada.

## Perfis
Os campos e parâmetros digitados continuam persistentes e podem ser salvos em perfis com nome, atualizado, copiado, exportado/importado em JSON. Os Data Points locais efetivamente recebidos são incluídos como evidência histórica ao salvar um perfil conectado. Carregar perfil não transmite parâmetros. Exporte seus perfis antes de desinstalar. Não exporta chaves locais no JSON; diagnósticos incluem anúncios/endereços e devem ser revisados antes do compartilhamento.

## Gerar o APK
- Android Studio: abra a raiz, sincronize Gradle (primeira sincronização exige dependências), SDK 34, JDK 17, Build > Build APK(s).
- Linux: execute `./build-apk-linux.sh` com JDK, SDK 34/build-tools, zip e D8/R8 conforme script. Pode usar ANDROID_JAR, BUILD_TOOLS_DIR, R8_JAR. Gera APK de depuração, com chave local se não definida. O pacote não inclui a chave privada do instalador fornecido; builds de outra assinatura não atualizam o APK instalado.
- `./tests/run.sh` executa testes JVM sem hardware Android. `tests/phone-smoke.sh` auxilia teste ADB real quando disponível.
- Sem SDK oficial Tuya, credenciais de desenvolvedor, AppKey/AppSecret, projeto cloud, permissão INTERNET ou dependência comercial.

## Limites desta entrega
Compilação, testes JVM/virtual, assinatura e alinhamento APK verificados; Bluetooth com hardware, pareamento no Android, leitura real e UI em aparelho físico ainda não testados neste ambiente. Não declare compatibilidade com um modelo sem teste físico. Veja VALIDACAO.md e DIRETRIZES_DESENVOLVIMENTO.md.


## Novidade 3.3: análise do manifesto XAPK do Tuya 7.14.6
O manifesto enviado é um índice de pacote (base com.tuya.smart.apk e dois splits), não o AndroidManifest.xml completo nem código de protocolo. Ele declara BLUETOOTH_SCAN, CONNECT, ADVERTISE, WAKE_LOCK, acesso em segundo plano e permissões de dispositivos complementares. Não prova qual delas é usada para o patinete. O WS mantém permissões de scan/connect; não inicia publicidade BLE arbitrária ou atividade permanente de fundo.
O seletor CompanionDeviceManager foi atualizado para Android 13+: usa API com Executor e onAssociationCreated, além do resultado da Activity. Em Android anterior, preserva a resposta legada. O tratamento evita duplicar conexão, rejeita endereço conflitante e ignora callbacks cancelados ou antigos. Oferece opção separada Bluetooth clássico, lista de associações do próprio WS, reconexão por endereço selecionado e diagnóstico. Não há nova implementação de pareamento Tuya FD50, aumento de velocidade/corrente ou trava Tuya nesta revisão. Nenhuma conexão física foi validada.
