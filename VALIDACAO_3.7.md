# Validação WS Patinete 3.7.0
- 269 verificações automatizadas aprovadas (241 anteriores + 28 novas HandoffTests).
- Os testes novos verificam linha de base, conexões novas, ausência temporária, desconexão sustentada, reentrada, ordenação, ambiguidade, limites, prazo e elegibilidade da reconexão automática.
- Compilação Java, AAPT2, D8, zipalign e apksigner concluídas, assinaturas v2/v3 verificadas, APK versionCode 16, versionName 3.7.0, min SDK 26.
- Não houve teste em telefone físico ou emulador Android, Bluetooth, serviço Android em segundo plano, Tuya e patinete reais. Testes unitários não demonstram conexão física.
- Referências oficiais:
  - BluetoothManager/getConnectedDevices: https://developer.android.com/reference/android/bluetooth/BluetoothManager#getConnectedDevices(int)
  - Tipo connectedDevice e permissões: https://developer.android.com/develop/background-work/services/fgs/service-types
  - Notificações em serviços foreground: https://developer.android.com/develop/ui/views/notifications/notification-permission
- A lista do Android é global, não por app. O fluxo é assistido e exige iniciar a observação antes de usar o Tuya, com confirmação na primeira vez. Não há leitura de credencial ou contorno de autenticação.
