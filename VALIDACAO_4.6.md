# Validação 4.6.0
- Novo planejamento local de 0–70 km/h e 0–100 A bateria; não transmite comandos.
- VESC: faixa temporária adicional de até 100 A, limitada também pela configuração lida. Testes de limites incluem rejeição de 100,1 A e aceitação de 100 A em perfil sintético com teto original maior.
- Simulador: teto alvo de 100 A; proteção independente continua ativa.
- Firmware ESP32 VBEMU2 com extensão do parser inteiro para 1000 décimos de A; VBEMU1 respeita a faixa antiga. O sketch não foi compilado/testado em um ESP32 nesta sessão.
- Preservadas as funções e autenticação Tuya, sem inferir comandos dos DPs desconhecidos.
- Testes Java de protocolo, seleção, simulação e mapa; assinatura APK. Sem teste físico de novos comandos.
