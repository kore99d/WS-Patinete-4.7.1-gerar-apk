#!/usr/bin/env bash
set -euo pipefail
command -v adb >/dev/null || { echo 'Instale as Android SDK Platform Tools (adb).'; exit 1; }
[[ "$(adb get-state 2>/dev/null)" = device ]] || { echo 'Conecte um único Android desbloqueado, com depuração USB autorizada.'; exit 1; }
APP=com.ws.eletronica.voltbench
adb shell pm path "$APP" | grep -q '^package:' || { echo 'Instale primeiro o APK de teste 3.4.0.'; exit 1; }
OUT="$(mktemp -d "$PWD/phone-smoke-XXXXXX")"
trap 'adb shell rm -f /sdcard/ws-patinete-smoke.xml >/dev/null 2>&1 || true' EXIT
dump() {
  adb shell uiautomator dump /sdcard/ws-patinete-smoke.xml >/dev/null
  adb pull /sdcard/ws-patinete-smoke.xml "$OUT/$1.xml" >/dev/null
}
adb shell am start -n "$APP/com.oficina.patinetetool.MainActivity"
sleep 2
dump before
COORDS="$(python3 - "$OUT/before.xml" <<'PY'
import sys,re,xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter('node'):
    if n.get('text')=='Buscar equipamentos' and n.get('enabled')=='true':
        a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds','')))
        print((a+c)//2,(b+d)//2);break
else: sys.exit('Botão não encontrado ou indisponível. Abra a aba Conectar e repita.')
PY
)"
read -r X Y <<< "$COORDS"
adb shell input tap "$X" "$Y"
sleep 2
dump after
echo "Toque enviado. Se o Android pedir permissão, responda no aparelho."
echo "Compare before.xml e after.xml em $OUT; verifique o estado da busca e os anúncios na interface."
echo "A presença do botão e o envio de um toque não validam descoberta ou conexão de rádio."
