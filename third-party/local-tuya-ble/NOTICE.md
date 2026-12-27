# Referência de interoperabilidade classic BLE v3
- Original: https://github.com/Wheemer/local-tuya-ble (MIT; a partir do projeto PlusPlus-ua/ha_tuya_ble).
- Arquivos consultados: custom_components/tuya_ble/local_pairing.py; custom_components/tuya_ble/tuya_ble/security.py, tuya_ble.py e const.py; tests/test_local_pairing.py.
- Implementação independente em Java no WS Patinete, sem importar dependências Python, SDK Tuya, código comercial ou acesso a nuvem. O protocolo e formatos são baseados nos arquivos acima. LICENSE acompanha a referência.
- Pareamento A201 clássico é experimental; a referência documenta teste físico de um sensor SGS01, não de patinetes. O WS não reproduziu esse teste em hardware.
