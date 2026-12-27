#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
SRC=app/src/main/java/com/oficina/patinetetool
java com.sun.tools.javac.Main -encoding UTF-8 -d "$TMP" "$SRC/Protocols.java" "$SRC/BatteryProtocols.java" "$SRC/GattIdentity.java" "$SRC/KcqProtocol.java" "$SRC/BenchSim.java" "$SRC/BenchRange.java" "$SRC/VescLimits.java" "$SRC/Stationary.java" "$SRC/PassiveDisplays.java" "$SRC/DiscoveryPolicy.java" "$SRC/SearchFlow.java" "$SRC/TuyaFingerprint.java" "$SRC/GattEvidence.java" "$SRC/TuyaLocalProtocol.java" "$SRC/TuyaLocalSession.java" "$SRC/ConnectionPolicy.java" "$SRC/ParameterDraft.java" tests/ProtocolTests.java
java -cp "$TMP" com.oficina.patinetetool.ProtocolTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" tests/TuyaLocalTests.java
java -cp "$TMP" com.oficina.patinetetool.TuyaLocalTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" "$SRC/PickerFlow.java" tests/PickerFlowTests.java
java -cp "$TMP" com.oficina.patinetetool.PickerFlowTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" "$SRC/TargetScanPlan.java" tests/TargetScanTests.java
java -cp "$TMP" com.oficina.patinetetool.TargetScanTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" tests/BatteryTests.java
java -cp "$TMP" com.oficina.patinetetool.BatteryTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" tests/KcqTests.java
java -cp "$TMP" com.oficina.patinetetool.KcqTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" "$SRC/EbikeProtocols.java" tests/EbikeTests.java
java -cp "$TMP" com.oficina.patinetetool.EbikeTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" "$SRC/HandoffTracker.java" tests/HandoffTests.java
java -cp "$TMP" com.oficina.patinetetool.HandoffTests
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$TMP" -d "$TMP" "$SRC/TuyaDpDefinition.java" "$SRC/TuyaDpMonitor.java" "$SRC/TuyaV4Protocol.java" "$SRC/TuyaV4Session.java" tests/TuyaV4Tests.java tests/TuyaDpTests.java
java -cp "$TMP" com.oficina.patinetetool.TuyaV4Tests
java -cp "$TMP" com.oficina.patinetetool.TuyaDpTests
