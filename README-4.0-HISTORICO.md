# WS Patinete 4.0.0 — sessão local Tuya FD50 clássica 4.2

APK Android 8+ (min API 26, alvo 34; execução no Android 15 ainda requer ensaio físico). Mantém as funções da versão 3.9.0. O APK debug assinado está em APK/. O código-fonte inclui os perfis anteriores, o diagnóstico GATT, a base de pesquisa e os testes.

## O que mudou

O WS já estabelece uma tentativa de sessão **BLE FD50, protocolo clássico 4.2, com vínculo existente autorizado**, sem chamar o Tuya, sem login em nuvem e sem depender do SDK Tuya durante a conexão. O app só marca "BLE AUTENTICADO" após a sequência de autenticação completa e a resposta que confirma o vínculo anterior. Descoberta GATT não é autenticação.

- Serviço FD50 e características de escrita/notificação exatas, sem fallback genérico.
- DEVICE_INFO protegido: preferência de dados de 20 bytes (o protocolo 4.2 requer payload de 2 bytes), CRC, fragmentação v4, AES-CBC e derivação das chaves clássicas a partir da chave local autorizada.
- Validação de versão 4.2, estado já vinculado, ID virtual, resposta correlacionada, sequência e chave de sessão.
- PAIR apenas para a identidade/credenciais existentes, sem provisionar, apagar ou alterar vínculo; exige resultado 2.
- Consulta de estado, relatórios 8006/8007 e 8001, leitura de DPs brutos sem adivinhar a semântica dos parâmetros do motor.
- Importação JSON/entrada manual protegida; cofre AES-GCM Android Keystore por endereço BLE (não exportável com perfis/diagnósticos); apagar o perfil local não apaga o vínculo no patinete.
- Salvamento dos parâmetros e dos dados lidos continua disponível no app, sem envio automático ao restaurar um perfil.

## Primeiro teste com a sua controladora

1. Instale APK/WS-Patinete-4.0.0-debug.apk sobre a anterior; a assinatura foi mantida. Se o Android exigir remoção, exporte perfis primeiro. Não apague o vínculo Tuya.
2. Deixe seu veículo imobilizado, telefone próximo. Feche o app Tuya depois de despertar/conectar o equipamento nele, se necessário. Não fale com equipamentos de terceiros.
3. No WS, use Buscar equipamentos e selecione o aparelho. Se houver anúncio FD50, aparece opção de autenticação ou diagnóstico. Se não aparecer, use o Diagnóstico BLE e toque **Autenticar Tuya FD50 (v4.2)**.
4. Informe/importe uma vez os três dados do vínculo autorizado: UUID de fábrica (16 ASCII), local_key (16 ASCII) e ID virtual do dispositivo (até 22 alfanuméricos). São dados do dispositivo, NÃO a senha da sua conta.
5. Toque Salvar e conectar. O app verifica as características FD50 reais antes de enviar a primeira mensagem. Ao voltar a selecionar o mesmo endereço Bluetooth, use o perfil salvo. Se o aparelho mudar o endereço por privacidade, será necessário selecionar novamente o perfil correto/credenciais.
6. Se a sessão for autenticada, toque Consultar dados Tuya autenticados. Caso falhe, copie somente o relatório completo de diagnóstico (nunca a chave ou arquivo de credenciais). O diagnóstico diferencia a falha de GATT, falta de canal, protocolo diferente, identidade divergente, chave inválida/ausência de resposta, variante de segurança adicional ou sessão recusada.

### Como obter os dados de vínculo

O endereço MAC, nome de anúncio, conta/senha e captura de UUIDs GATT NÃO equivalem ao segredo de vínculo. O app não extrai chaves privadas de outro aplicativo, não tenta senhas, não usa chave fixa e não remove o vínculo.
Se o fabricante documenta esses dados para o proprietário, use a configuração exportada por ele. Outra via, se o seu equipamento for acessível na conta e no projeto autorizado do fabricante/plataforma, é usar a exportação de informações do próprio dispositivo através da API Tuya autorizada (ex.: assistente TinyTuya no computador). Ver https://github.com/jasonacox/tinytuya e a documentação oficial https://developer.tuya.com/. O assistente pode listar os dispositivos da conta vinculada com ID e chave local; o UUID de fábrica e o ID virtual devem ser confirmados nos detalhes autorizados do produto/dispositivo. Alguns dispositivos BLE, contas ou regiões não fornecem todos os campos por essa via. Nesses casos solicite ao fabricante; o WS não tem como inferir os campos ausentes.

O JSON aceito deve ser um objeto do dispositivo:
```json
{
  "mac": "AA:BB:CC:DD:EE:FF",
  "uuid": "factorytest00001",
  "local_key": "ABCDEFGHIJKLMNOP",
  "device_id": "testdevice000000000001"
}
```
Exemplo fictício, apenas ilustra o formato; NÃO funciona em equipamento real. Também aceita aliases key/id, lista de objetos, objeto devices/result com lista, ou result com objeto. Lista com múltiplos dispositivos precisa de MAC correspondente único; objeto com MAC diferente é recusado. UUID de fábrica não é o UUID de um serviço GATT. Nunca envie o JSON, sua senha ou chave para o chat. Guarde o arquivo em segurança e remova cópias desnecessárias após importar.

## Escopo e limites

- O dispositivo visto nos prints anteriores (Test) teve GATT status 0, mas as imagens não comprovavam FD50 ou a sua versão. Nesta atualização o canal real será conferido.
- O protocolo clássico 4.2 é documentado em outro produto (TH05F); não há comprovação de que a placa de patinete do usuário empregue a mesma variante. O protocolo ainda não foi validado fisicamente no WS.
- Variante com chaves adicionais, ECDH ou modos de segurança diferentes não incluída; se identificada na tentativa, o app informa a incompatibilidade.
- Os DPs individuais dependem do produto e do firmware. Não há escrita FD50 de velocidade, corrente ou trava; não interpretar DP sem mapa e fonte autorizados. Não incluímos firmware comercial de terceiros.
- A versão 3.9 permanece documentada em README-3.9-HISTORICO.md.

## Compilar em Linux / Android Studio

Abra este diretório no Android Studio (JDK 17, SDK Android 34, AGP 8.5.2). Gere Build > Build Bundle(s)/APK(s) > Build APK(s). Ou use `./build-apk-linux.sh` após instalar SDK, build-tools 34, JDK e zip. O script executa testes e usa o R8 especificado/verificado. Pode ser necessária internet para as dependências de build, não para a sessão BLE. Se usar outra chave de assinatura, não é possível atualizar o APK existente sem reinstalar; exporte os perfis antes. Nenhuma chave de assinatura privada nem credencial real está neste ZIP.

## Referências técnicas

- https://github.com/svnmsc/tuya-ble-v4/blob/main/docs/protocol-v4.md
- https://github.com/svnmsc/tuya-ble-v4/blob/main/tuya_ble_read.py
- https://github.com/hjytry/tuya-ble-sdk
- https://github.com/briis/ha_tuya_ble
- https://github.com/jasonacox/tinytuya
- Implementação Java independente com base nas especificações públicas. O formato PAIR de 44 bytes e ACK vazio de relatório seguem o cliente comunitário que leu TH05F, não as descrições conflitantes em partes do guia. Não foi feita homologação de outros perfis ou variantes por esses documentos.
