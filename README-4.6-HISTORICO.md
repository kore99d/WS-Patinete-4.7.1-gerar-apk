# WS Patinete 4.6.0 — Bancada
Instale o APK assinado sobre a versão 4.5 para preservar dados e autenticação. O projeto mantém as funções Tuya Smart Mobility e acrescenta uma tela de planejamento.
 
## Oficina → Bancada • velocidade e corrente
- Informe velocidade de 0 a 70 km/h e corrente da bateria de 0 a 100 A. Salve o perfil completo e confira o cálculo de RPM/ERPM a partir da geometria do perfil. Os alvos não são enviados automaticamente.
- **Simulação:** o destino carrega os campos; o motor virtual não envia comandos para hardware. Configure os cortes virtuais e inicie a simulação. Alvos podem ser recusados pelos cortes. O modelo térmico é didático, não um modelo de uma placa real.
- **ESP32 (VBEMU2):** firmware de teste incluído; grava e lê os valores na RAM, sem atuação de motor. VBEMU1 continua compatível em 0–30 A; VBEMU2 em 0–100 A. Identifique o protótipo e leia a configuração antes de gravar. Não conectar esta implementação a um estágio de potência.
- **VESC:** o app permite ajustar temporariamente avanço até 70 km/h e corrente positiva de bateria até 100 A, desde que as duas estejam dentro da configuração original lida nesta sessão, em USB e versões previamente reconhecidas (5.3/6.0). Continua exigindo dados recentes, ausência de movimento, confirmação, releitura prévia e releitura após envio. Corrente de motor é uma escala percentual distinta da corrente de bateria, não amperagem de fase. Configuração restaurável, sem flash ou comando de aceleração. Um limite original lido não garante que seja seguro.
- **Tuya Smart Mobility 7k4r1iry:** sete funções de fábrica mantidas. Não há definição de escrita de limite de corrente ou velocidade no mapa autorizado; parâmetros 101–103 continuam sem semântica comprovada. Não envia ajustes por tentativa. Consulte README-4.5-HISTORICO.md.

O valor máximo da interface não é autorização para usar o valor em qualquer placa. Use bancada com proteção física independente, componentes especificados, instrumentação e isolamento da saída do motor durante configuração. O telefone não é um botão de parada de emergência. A configuração de 100 A não equivale a uma corrente aplicada; 70 km/h não é comando de aceleração. Os valores de perfis antigos permanecem armazenados; alvos superiores aos novos tetos de execução são recusados ao aplicar.

## Compilar e validar
Android Studio, JDK 17, SDK 34 ou build-apk-linux.sh. Ver DIRETRIZES_DESENVOLVIMENTO.md. A chave privada não é distribuída. O APK incluído foi assinado com a chave utilizada na 4.5. O firmware ESP32 não foi compilado ou testado em placa neste ambiente. Os testes Android de protocolo são sintéticos e não substituem o ensaio de hardware.

Referências para VESC: https://github.com/vedderb/bldc/blob/master/comm/commands.c e https://github.com/vedderb/bldc/blob/master/hwconf/BMESC/hw_FOCSTrot_core.h (separação dos limites de corrente e limites de hardware; exemplos não aplicáveis universalmente). O suporte continua limitado às versões anteriormente analisadas.
