# Matriz do catálogo de controladoras e displays v2 — 26/12/2026
A fonte enviada lista controladoras e displays de 24 a 96 V. O cadastro adiciona modelos e variantes do PDF ao catálogo anterior. Os números de corrente/tensão do PDF não são usados como limites de configuração.
## Dados e protocolos
| Família | Implementação 3.6 | Condições / fonte |
|---|---|---|
| KT 15/17/22/25/30/35A, LCD8H/HU, LCD3/LCD5/TF04 | Captura UART 9600 8N1 de quadros 0x41 do controlador (12 bytes), XOR estrito | https://github.com/dkomeza/open-source-kt-display/wiki/Communication-protocol — a fonte alerta sobre diferenças no XOR. Veja os quadros brutos quando o parser não aceitar. |
| Bafang BBS01B/BBS02B/BBSHD UART; 500C, P850C, DPC18 UART, SW102 | Identificação 0x51, básica 0x52, PAS 0x53, acelerador 0x54; ROM/flash não alterada | https://github.com/speedysheep/ebike-protocols/blob/main/bafang/BAFANG_UART_CONFIG_PROTOCOL.md — 1200 baud, cabo próprio, checksum aditivo. A identificação exibe versão em bytes para não inventar representação. Display não é alvo da configuração. |
| JN S866/S900/UKC1, M3/M5/V889/GD01 | RX de quadros de 20/14 bytes S866, P06/P07/P08/P14/P15 e flags | https://github.com/valerii-fr/S866-Display-Protocol-Documentation-JN-Protocol-/blob/main/S866_Protocol_Documentation_EN.md — outros modelos são candidatos se o formato realmente corresponder. P14 e corrente informada não identificam fase/bateria. |
| Grin CA3-WP, Phaserunner V6/Baserunner V6 | CA3.1, serial 9600, parser cabeçalho + TSV; tensão, corrente bateria, velocidade e temperatura da sonda | https://ebikes.ca/documents/CycleAnalyst_V31_Web_Rev1.pdf, seção 7. RPM CA3 é cadência pedal, não motor. Acessório de registro TRS, não porta de programação da controladora. |
| FarDriver ND/NP | Escuta quadros AA 16 bytes, flag 2, ID 0–54 e CRC seed 0x7f3c, blocos brutos | https://github.com/jackhumbert/fardriver-controllers — CRC verificado com exemplo publicado; fluxo deve estar ativo por método autorizado. Sem inicialização, comandos de autenticação ou ajuste. |
| Sabvoton / ASI (se Modbus RTU comprovado) | Parser passivo de respostas funções 03/04 CRC16; não assume endereço do registrador nem escala | https://github.com/slothorpe/SabvotonCommandLineInterface — comprova uso Modbus em variante MQ, não em todos modelos; ASI requer documentação da revisão. |
| Votol EM, Bafang CAN, ASI CAN | SLCAN ASCII t/T, IDs 11/29 bits, DLC e timestamp opcional | https://www.canusb.com/support/canusb-support/ — adaptador em escuta configurado previamente. Nenhum comando CAN enviado; sem parâmetros específicos. |
| VESC e derivados | Driver 3.5 preservado; detecção e telemetria, ajustes restritos às versões lidas | https://github.com/vedderb/bldc — não pressupor firmware/hardware do modelo comercial nem compatibilidade do display. |
| Kelly, Lishui, S810/G51/TF-100/S966-NFC, demais variantes desconhecidas | Captura bruta de serial/BLE conforme interface; sem ajuste específico | https://cyclosonics.com/controllers/kelly/ e https://github.com/EBiCS/EBiCS_Firmware ; fabricante Lishui declara variação de protocolo https://www.lsdzs.com/message/ |
## Validação necessária em bancada
- Confirmar modelo, revisão, interface, nível lógico e pinagem; obter um adaptador previsto no manual. Nunca inferir pinagem por formato.
- Conectar e obter evidência real: quadro, identificação, versão, comparação com a ferramenta oficial. Guardar perfil ou exportar diagnóstico.
- Sem mapa de registro e limites verificados por placa, manter somente leitura. Não testar combinações de comandos de fabricantes distintos.
- Não é possível converter protocolos diferentes em compatibilidade universal instalando firmware de terceiros no APK. Firmware executa na controladora, não no Android.
