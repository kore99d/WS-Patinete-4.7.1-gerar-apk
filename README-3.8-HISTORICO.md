# WS Patinete 3.8.0 — revisão de estabilidade e diagnóstico
Android 8 (API 26) ou superior. APK debug assinado disponível em APK/. Código integral do projeto incluído.

## Teste recomendado para seu patinete (Tuya)
1. Conecte o patinete no Tuya. Mantenha a conexão ativa e abra WS Patinete sem remover o Tuya da memória.
2. Na tela Conectar, toque **GATT já conectado (Tuya)**. Escolha e confirme o equipamento pelo nome/endereço.
3. Aguarde a observação iniciar. Volte ao Tuya, desconecte o equipamento e retorne ao WS. O serviço observa por até 4 minutos; a primeira conexão deve ser confirmada.
4. Se o patinete não aparecer em GATT ativo, tente **Reconectar após usar o Tuya > Iniciar observação** antes de conectar no Tuya. Em seguida conecte, desconecte e volte ao WS. Consulte README-3.7-HISTORICO.md.
5. Se não houver resultado, use **Diagnóstico BLE > Copiar** ou **Outros meios > Exportar diagnóstico**. Envie o relatório para análise. Ele pode conter endereços/anúncios próximos; compartilhe somente com quem estiver autorizado a diagnosticar seu equipamento.
6. A informação de GATT ativo vem do Android, não é o histórico nem uma autorização do Tuya. A API pode não listar o equipamento, se o aplicativo usar Wi-Fi/gateway, beacon ou outro tipo de conexão. Endereços BLE podem mudar. Link GATT não equivale à sessão Tuya autenticada.

## Correções 3.8.0
- Tela de conexão rolável: cabeçalho e resultados compartilham uma lista; o filtro não esconde a lista por falta de altura. Opções avançadas ficam em Outros meios e Oficina. Clique de resultado usa o objeto correto mesmo com cabeçalho.
- Busca BLE: aguarda intervalo do Android sem pular etapas por reinício rápido, mantém cancelamento por ticket, trata erro 6 com pausa de 30 s; mantém motivo e etapa da busca. Atualiza a capacidade de conexão pelo anúncio BLE real mais recente.
- GATT: rejeita descoberta vazia e callback atrasado e invalida a sessão se os serviços mudarem; reabrir a conexão para descobrir serviços novamente. Não repete ajuste automaticamente. Bloqueia operações de protocolo rejeitadas pelo GATT e preserva cadência local Tuya.
- USB: valida geração da permissão e dispositivo, cancela pedidos antigos; impede usar um perfil diferente do escolhido na abertura USB. Permite solicitar desconexão durante conexão USB/SPP. Pausa consultas ao sair da tela e invalida operações pendentes.
- Perfis: rascunho numérico válido persistido automaticamente; carregar perfil nunca envia comando. Arquivos de importação de até 4 MiB e exportação via worker separado de comunicação. Estados lidos continuam históricos, não autorizam atuação.
- Monitor: sessões de equipamentos distintos não se misturam; linhas de gráfico não atravessam lacunas de dados inválidos.
- Catálogo: 110 registros de famílias de equipamentos/firmwares, 35 referências. Nova referência Xiaomi 4 Pro 2ª geração com autenticação MIoT, somente pesquisa (não um driver ativo).

## Compilação
- Android Studio: abrir a pasta do projeto, JDK 17+, instalar plataforma Android 34 e Build Tools 34.0.0, executar assembleDebug.
- Linux: ./build-apk-linux.sh (ver requisitos e dependências no script). O R8 é verificado por SHA256. SDK/JDK são dependências externas. Chave privada não incluída.
- Executar ./tests/run.sh para testes independentes de hardware.
- O APK fornecido utiliza a mesma chave de debug usada nesta sequência, app ID com.ws.eletronica.voltbench e versionCode 17. A atualização pode ser instalada sem apagar perfis se a versão instalada tiver assinatura igual; se tiver outra assinatura, exporte perfis antes de remover a antiga.
- APK debug, não build de produção.

## Limitações
Código compilado, assinatura verificada e 279 verificações automatizadas de lógica/protocolo/simulação. Não há telefone nem controladora física acessíveis neste ambiente. A lista de 110 registros é catálogo de pesquisa, não lista de dispositivos homologados. Não foi implementado driver de controle universal, desbloqueio de firmware comercial nem sessão FD50/Tuya v4 autenticada. O pareamento local v3 existente continua experimental. Não testar mudanças de corrente/velocidade em via pública; em laboratório use proteção independente e limites certificados para cada placa.
