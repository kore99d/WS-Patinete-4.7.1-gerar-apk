#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAR:?Set JSON_JAR to org.json 20240303 jar (JVM test only; Android uses built-in org.json)}"
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
SRC=app/src/main/java/com/oficina/patinetetool
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$JSON_JAR" -d "$TMP" "$SRC/TuyaFingerprint.java" "$SRC/TuyaLocalProtocol.java" "$SRC/TuyaDpMonitor.java" "$SRC/TuyaDpDefinition.java" "$SRC/TuyaDpMap.java" tests/TuyaDpMapTests.java
java -cp "$TMP:$JSON_JAR" com.oficina.patinetetool.TuyaDpMapTests
