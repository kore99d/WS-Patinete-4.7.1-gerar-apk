# Continuidade do WS Patinete 3.4.0
- Base nativa Android: com.ws.eletronica.voltbench; namespace com.oficina.patinetetool; MainActivity, BleLink, SearchFlow, DiscoveryPolicy e ConnectionPolicy.
- Busca sem filtro de marcas, por BLE padrão/estendido e Bluetooth clássico; seletor Android e USB continuam disponíveis.
- Tuya local classic v3: TuyaLocalProtocol (framing, AES-CBC, CRC-16 e KLV), TuyaLocalSession (estado), TuyaLocalVault (Android Keystore). Nenhum SDK ou cloud. TuyaFingerprint reconhece A201/FD50, mas só A201 v3 possui fluxo de pareamento.
- Permitir provisionamento apenas mediante confirmação explícita do proprietário, anúncio recente sem vínculo e par GATT exato. Persistir chave antes de envio, nunca regenerar em tentativa incerta. Confirmar em nova conexão por respostas correlacionadas e autenticadas; sem reset, unbind, extração de credenciais ou transferência entre proprietários.
- Não presumir que DPs desconhecidos sejam velocidade, corrente ou trava. Leitura bruta até existir esquema autorizado e testes físicos. Expandir apenas por protocolo/modelo/firmware verificável.
- Preservar perfis de parâmetros persistentes, importação/exportação e evidência de leitura; nunca colocar chaves no perfil ou logs. Carregar perfil não transmite.
- Ensaios de potência somente com proteção física independente e limites certificados do equipamento; diferenciar simulador, GATT, sessão de aplicação e comando confirmado.
- Rodar tests/run.sh e build-apk-linux.sh a cada alteração. Validar hardware físico, versões de Android e equipamentos distintos antes de declarar algo compatível. Documentar versões e resultados. Fontes de referência em RESEARCH_COMPATIBILIDADE.md e third-party/local-tuya-ble.

- Seletor de dispositivos complementares: em Android 13+ callback onAssociationCreated e resultado da Activity; usar PickerFlow para aceitar uma única seleção explícita, tratar cancelamento e rejeitar dados conflitantes. Não confundir associação com vínculo BLE ou sessão. Lista apenas associações do próprio aplicativo.

- Busca dirigida: TargetScanPlan usa filtros OR públicos, SearchFlow garante etapas e cancelamento. BleScanReceiver recebe resultados de PendingIntent com token isolado, não exportado, sem conexão automática. Limpar scanner na saída/expiração e preservar diagnóstico. Não confundir presença de API no APK analisado com execução no equipamento.

## Atualização 3.5
- BatteryProtocols: JBD legado (05 identificação, 03 resumo, 04 células) e Daly A5 (90 resumo); não oferece comandos de escrita de configuração. BLE protegido por bindBattery e sendBattery com lista positiva, e USB em perfil selecionado explicitamente.
- GattIdentity: leituras SIG de identificação e bateria somente no serviço apropriado; dados de componente BLE não comprovam firmware da ECU.
- KcqProtocol: monitor passivo, checksum e fragmentação, somente notificações FFF7; sem controle. Dados de marcha importáveis como evidência histórica; não habilitam alterações.
- TargetScanPlan.controllers: busca alternativa de 14 filtros OR; preservar varredura sem filtros e fallback do Android. Não intercalar descoberta com atuação.
- Biblioteca consultável de 25 referências e catálogo de 64 linhas. O estado de candidato nunca é homologação. Não incluir firmware binário comercial, nem fazer flash de tentativa.
- Manter Tuya v4 como pendente até conseguir associação legítima e validação real. A placa de referência não conectou via YouFs-A reportado pelo usuário. Hardware físico indispensável.

## 3.6.0 — catálogo e-bike
EbikeProtocols.java contém parsers independentes e testes sintéticos. Os índices 7 a 14 de MODES são novos, preservam 0–6. Bafang fica restrito a USB 1200 e allowlist de leituras; demais perfis são passivos por construção. SLCAN exige stream de adaptador pré-configurado. Não promover um candidato a driver validado sem captura física e comparação com referência. A configuração observada é exportada em `ebike_config_observada`; restaurar perfil não envia comandos.

## 3.7.0 — passagem Tuya -> WS
HandoffService é serviço foreground connectedDevice, com início explícito, observação GATT por no máximo 4 minutos e encerramento ao conectar/cancelar ou expirar. HandoffTracker é puro Java e mantém linha de base, candidatos novos e confirmação de ausência em dois snapshots. Somente o endereço previamente confirmado e único pode acionar reconexão automaticamente quando o WS volta ao primeiro plano. Não usa dados privados de outro app nem infere autenticação. A descoberta real de serviços, não o clique, marca sucesso na preferência handoff_success_address. Não iniciar o serviço indeterminadamente nem exportar a linha de base de outros dispositivos.

## 3.8.0 — auditoria e reconexão ativa
Manter a nova lista GATT ativa como seleção explícita pelo proprietário; nenhuma atribuição do outro app. GATT Service Changed encerra sessão e exige redescoberta, sem repetição de comandos. Preservar geração de USB, perfis fixos por sessão, pacing Tuya, cooldown BLE, rascunhos validados sem efeitos de hardware. O catálogo não é certificação de compatibilidade, e as alterações de UI/Android devem ser testadas fisicamente. Ver VALIDACAO_3.8.md e build-validation.txt.

## 3.9.0 — descoberta GATT observada, sessão ainda não confirmada
A UI deve separar busca, link BLE, descoberta GATT e autenticação de aplicação. Preserve o relatório da última tentativa mesmo após desconexão até o próximo alvo/tentativa. O relatório ao vivo deve informar a situação atual e capturar UUIDs, atributos e callbacks; o código 0 de descoberta não prova continuidade ou autorização. Não tente comandos de motor ou autenticações genéricas por inferência de nome/advertisement. Ver VALIDACAO_3.9.md.

## 4.0.0 — FD50 clássico 4.2
TuyaV4Protocol, TuyaV4Session e TuyaV4Vault implementam framing, autenticação já vinculada, cofre separado e leitura. Não assumir FD50 pela presença de um anúncio; exigir serviço exato, propriedades e CCCD antes do envio. Não registrar credenciais, material criptográfico ou quadro de autenticação em logs/relatórios; não exportar credenciais de vínculo com perfis. Não usar chave fixa, não remover vínculo, não fazer DP write sem mapa e validação física. O ID virtual e vínculo devem coincidir antes de PAIR; somente resposta 2 confirma autenticação. Não estender para variantes com segurança adicional sem documentação e dados autorizados. Build e testes sintéticos passam (VALIDACAO_4.0.md); conexão física segue não validada.

## 4.1.0 — correção de desconexão + evidência FD50
A autenticação de vínculo existente não é cancelada em onPause. onStop impõe prazo de segundo plano de 25 s para tentativa em curso, cancelado no retorno; onDestroy encerra. Notificações usam espera de 120 ms antes de DEVICE_INFO. O relatório inclui contadores de fragmentos, versão, flag, etapa, último comando validado, código do PAIR e motivo da falha. Não registrar payload ou chaves. A leitura opcional FD50 00000003 só é executada explicitamente em diagnóstico GATT, sem sessão de aplicação. Nenhum fallback de autenticação, reset, flash ou escrita de DP. Se houver rejeição real, distinguir HCI/GATT de DEVICE_INFO/PAIR antes de ampliar suporte.

## 4.2.0 — FD50 Security V2
Distinguir suporte (anúncio bit 2) de ativação (bit 3). Quando ativa, exigir sec_key e usar 14/15; não tentar modo clássico. Não ativar V2 num equipamento que anuncia apenas suporte. Com anúncio desconhecido e perfil com sec_key explícita, tentar somente V2. Validar INFO AES/CRC, vínculo existente, dispositivo virtual, versão v4.7/4.8 e ativação informada no byte 54 antes de PAIR. A resposta 2 comprova vínculo preexistente. Preservar o cofre legado e armazenar sec_key com criptografia GCM + Android Keystore, nunca no APK, logs ou exportação de perfil. Corrigir ACK v4 conforme formato de 8 bytes, respeitar bit sem resposta, validar timestamp. Respostas de hora somente após autenticação. A sintaxe e a derivação V2 são testadas com credenciais fictícias e vetores independentes; nenhuma prova física ainda. Não implementar provisionamento, reset, OTA ou ajustes de motor sem evidência de compatibilidade.

## 4.3.0 — Padding AES FD50 e diagnóstico preciso
Evidência física anterior: resposta 0x0E com 129 bytes/7 fragmentos, reassemblagem concluída, falha genérica na validação interna. O TuyaOpen implementa preenchimento por quantidade restante (parcial PKCS) antes de AES-CBC, não apenas zeros. Corrigir TX V2 e receber ambos no FD50, com tamanho exato, CRC obrigatório e correlação. Não aceitar qualquer padding arbitrário, não ignorar CRC, não usar chave diferente. A201 clássico mantém zeros. Guardar apenas classificação da falha, contadores, tipo/quantidade de padding e estado já validado, sem dump de bytes. O vetor 129 bytes / sete fragmentos é sintético e reproduz formato/tamanho, não os dados reais. Não alterar vínculo ou enviar DPs de controle.

## 4.4 — próximo passo
Preservar FD50 Security V2 que funcionou em campo. Usar mapa de função do proprietário associado ao ID virtual, nunca mapear DP por coincidência numérica. Validar fisicamente a importação do esquema, leitura e confirmação de acessórios primeiro. Só então projetar comandos de movimento com faixas documentadas, confirmação de parada, proteção independente e testes reais. Não habilitar por tentativa/erro.

## 4.5.0
Perfil Smart Mobility 7k4r1iry: utilizar somente definições sanitizadas fornecidas; manter dados de autenticação no aparelho do usuário. TuyaDpMap interpreta values/value, verifica tipos e identifica velocidade pela unidade e pela função de leitura. TuyaV4Session utiliza a escrita vinculada à sessão legítima, valida precondições e aguarda confirmação. Não adivinhar significado de DPs 101–103, 27, 38. Ver README.md e VALIDACAO_4.5.md. Não substituir o canal FD50 Security V2 já confirmado no equipamento.

## 4.6.0
Tela de planejamento em Oficina; campos ensaio_A e ensaio_kmh persistidos nos perfis. BenchRange valida teto de 100 A e 70 km/h. Valores copiados para formulários não enviam comandos. VescLimits.restrict limita 100 A além do teto original; o simulador limita o alvo a 100 A. Firmware de teste VBEMU2 amplia somente memória de protótipo e mantém suporte no app a VBEMU1. Não há alteração de protocolo Tuya ou escrita de DPs desconhecidos.

## 4.7.0
Tuya P4 Security 0x0027: manter independentes sequência de envelope e SN de dados (reinicia após autenticação, incrementa por ajuste); conferir ambos na resposta. Não considerar ACK suficiente sem novo valor observado. O relatório de ajuste mostra evidência sem segredos. Comparador por identidade autenticada guarda apenas inteiros brutos; exige comparação com o Tuya para localizar IDs de limites. Não implementar escrita numérica sem função, escala e faixa comprovadas.
