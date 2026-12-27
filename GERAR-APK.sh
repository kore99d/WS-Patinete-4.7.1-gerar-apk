#!/usr/bin/env bash
# Baixa o Android SDK (só as peças necessárias) e gera o APK. Uso: bash GERAR-APK.sh
set -euo pipefail
cd "$(dirname "$0")"
sudo apt-get update || echo "Aviso: apt update falhou, continuando."
sudo apt-get install -y openjdk-17-jdk zip unzip curl
export ANDROID_HOME="$HOME/Android/Sdk"
T="$ANDROID_HOME/cmdline-tools/latest"
if [[ ! -x "$T/bin/sdkmanager" ]]; then
  tmp=$(mktemp -d)
  curl -fL https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -o "$tmp/c.zip"
  unzip -q "$tmp/c.zip" -d "$tmp"
  mkdir -p "$T"; cp -r "$tmp/cmdline-tools/." "$T/"; rm -rf "$tmp"
fi
echo ">>> Quando aparecer a licença do Android, digite y e Enter."
"$T/bin/sdkmanager" "platforms;android-34" "build-tools;34.0.0"
bash build-apk-linux.sh
cp build/manual/WS-VoltBench-4.7.1-debug.apk ./WS-Patinete-4.7.1.apk
echo; echo "PRONTO: $PWD/WS-Patinete-4.7.1.apk"
