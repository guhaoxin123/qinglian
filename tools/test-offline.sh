#!/system/bin/sh
# Run only synthetic offline tests; never invokes SelfTest, JNI, networking, or VPN.
set -eu
TC=/data/local/tmp/tc
J=$TC/jvm/java-17-openjdk/bin
P=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
SRC=$P/app/src/main/java
OUT=$P/test-$(date +%Y%m%d-%H%M%S)-$$
export LD_LIBRARY_PATH=$TC/jvm/java-17-openjdk/lib:$TC/jvm/java-17-openjdk/lib/server:$TC/lib
mkdir -p "$OUT"
# Standard license guard
grep -q "MIT + No Capture License (MITNC-1.1)" "$P/LICENSE"
grep -q "SPDX-License-Identifier: LicenseRef-MITNC-1.1" "$P/LICENSE"
grep -q "Copyright (c) 2026 guhaoxin123" "$P/LICENSE"
grep -q "MIT + No Capture License (MITNC-1.1)" "$P/app/src/main/assets/licenses/MITNC-1.1.txt"
! grep -q "The Shop" "$P/LICENSE"

"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -cp "$TC/android.jar" -d "$OUT" \
  "$SRC"/io/ghx/vpn/sub/*.java \
  "$SRC"/io/ghx/vpn/core/ConfigBuilder.java "$SRC"/io/ghx/vpn/core/ConfigOverrides.java "$SRC"/io/ghx/vpn/core/RuleFilter.java \
  "$SRC"/io/ghx/vpn/core/DocumentImport.java "$SRC"/io/ghx/vpn/core/Interval.java "$SRC"/io/ghx/vpn/ui/ColorMath.java \
  "$SRC"/io/ghx/vpn/net/Net.java "$SRC"/io/ghx/vpn/net/SpeedTest.java \
  "$SRC"/io/ghx/vpn/net/UrlSource.java "$SRC"/io/ghx/vpn/core/TrafficStats.java "$SRC"/io/ghx/vpn/core/Profile.java \
  "$P"/tools/testsrc/AuditOverrides.java "$P"/tools/testsrc/AuditConfigTest.java "$P"/tools/testsrc/AuditSubTest.java \
  "$P"/tools/testsrc/AuditDocumentImport.java "$P"/tools/testsrc/AuditAppearanceTest.java \
  "$P"/tools/testsrc/AuditSpeedTest.java "$P"/tools/testsrc/AuditIntervalTest.java "$P"/tools/testsrc/AuditTrafficTest.java \
  "$P"/tools/testsrc/AuditFormatRegression.java "$P"/tools/testsrc/AuditProfileFormat.java \
  "$SRC"/io/ghx/vpn/core/UpdatePolicy.java "$SRC"/io/ghx/vpn/core/LogReader.java "$P"/tools/testsrc/AuditUpdateQl.java \
  "$SRC"/io/ghx/vpn/core/UpdateCache.java "$P"/tools/testsrc/AuditUpdateEdges.java "$P"/tools/testsrc/AuditUpdateMirror.java \
  "$SRC"/io/ghx/vpn/core/SessionTasks.java "$P"/tools/testsrc/AuditSessionEdges.java "$P"/tools/testsrc/AuditUriEdges.java \
  "$SRC"/io/ghx/vpn/ui/LayoutPolicy.java "$SRC"/io/ghx/vpn/ui/WallpaperPolicy.java "$P"/tools/testsrc/AuditAeroLayout.java "$P"/tools/testsrc/AuditParserMore.java \
  "$SRC"/io/ghx/vpn/core/VpnLease.java "$P"/tools/testsrc/AuditVpnLease.java
for name in AuditVpnLease AuditOverrides AuditParserMore AuditAeroLayout AuditConfigTest AuditSubTest AuditDocumentImport AuditAppearanceTest io.ghx.vpn.net.AuditSpeedTest AuditIntervalTest AuditTrafficTest AuditFormatRegression AuditProfileFormat AuditUpdateQl AuditUpdateEdges AuditUpdateMirror AuditSessionEdges AuditUriEdges; do
  "$J/java" -Djava.io.tmpdir="$OUT" -cp "$OUT:$TC/android.jar" "$name"
done
# Link-time API classes only: CoreTunStatus.install()/Bridge.INSTANCE are NEVER executed.
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -cp "$TC/android.jar" -d "$OUT" \
  "$SRC"/com/github/kr328/clash/core/bridge/*.java "$SRC"/kotlin/*.java \
  "$SRC"/kotlinx/coroutines/*.java "$SRC"/io/ghx/vpn/core/CoreTunStatus.java \
  "$P"/tools/testsrc/AuditTunStatus.java
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$OUT:$TC/android.jar" io.ghx.vpn.core.AuditTunStatus
# Separate JVM classpath: Android test doubles must never enter the production APK.
SIG="$OUT/signature"
mkdir -p "$SIG"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -d "$SIG" \
  "$P"/tools/testsrc/signature-stubs/android/content/*.java \
  "$P"/tools/testsrc/signature-stubs/android/content/pm/*.java \
  "$P"/tools/testsrc/signature-stubs/android/os/*.java \
  "$SRC"/io/ghx/vpn/core/UpdatePolicy.java "$SRC"/io/ghx/vpn/core/SignatureGuard.java \
  "$P"/tools/testsrc/AuditSignature.java
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$SIG" AuditSignature "$P/tools/testsrc/fixtures/original-public-cert.der"
# Real age cryptography with a private relocated Provider; no network or native code.
CRYPTO="$OUT/crypto"
mkdir -p "$CRYPTO"
sh "$P/tools/prepare-crypto.sh" "$P" "$CRYPTO"
find "$SRC/com/exceptionfactory/jagged" -name '*.java' > "$CRYPTO/sources.txt"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -cp "$CRYPTO/bc-android.jar" -d "$CRYPTO" @"$CRYPTO/sources.txt" "$SRC/io/ghx/vpn/core/AgeDecrypt.java" "$P"/tools/testsrc/crypto/*.java
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$CRYPTO:$CRYPTO/bc-android.jar" io.ghx.vpn.audit.AgeAudit
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$CRYPTO:$CRYPTO/bc-android.jar" io.ghx.vpn.audit.CctvAgeAudit "$P/tools/testsrc/fixtures/age-cctv"
# Real Downloader with synthetic URLStreamHandler connections; no network I/O.
HTTP="$OUT/http"
mkdir "$HTTP"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -d "$HTTP" "$SRC/io/ghx/vpn/net/Downloader.java" "$P/tools/testsrc/AuditDownloader.java"
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$HTTP" AuditDownloader
# Real manager and alarm logic, isolated in-memory store/network/Android doubles only.
MGR="$OUT/manager"
mkdir -p "$MGR"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -cp "$CRYPTO:$CRYPTO/bc-android.jar" -d "$MGR" \
  "$P"/tools/testsrc/manager-stubs/android/*/*.java \
  "$P"/tools/testsrc/manager-stubs/io/ghx/vpn/core/*.java \
  "$P"/tools/testsrc/manager-stubs/io/ghx/vpn/net/*.java \
  "$P"/tools/testsrc/manager-stubs/io/ghx/vpn/svc/*.java \
  "$SRC"/io/ghx/vpn/sub/*.java \
  "$SRC"/io/ghx/vpn/core/SubscriptionManager.java "$SRC"/io/ghx/vpn/core/Profile.java \
  "$SRC"/io/ghx/vpn/core/AutoUpdate.java "$SRC"/io/ghx/vpn/core/DocumentImport.java \
  "$SRC"/io/ghx/vpn/core/Interval.java "$SRC"/io/ghx/vpn/core/ConfigBuilder.java \
  "$SRC"/io/ghx/vpn/core/ConfigOverrides.java "$SRC"/io/ghx/vpn/core/TrafficStats.java \
  "$SRC"/io/ghx/vpn/core/RuleFilter.java "$P"/tools/testsrc/AuditManagerEdges.java
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$MGR:$CRYPTO:$CRYPTO/bc-android.jar" AuditManagerEdges
# Real IKE backend with JVM-only platform counters, never the device VPN manager.
PROTO="$OUT/protocol"
mkdir "$PROTO"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -cp "$TC/android.jar" -d "$PROTO" \
  "$P"/tools/testsrc/protocol-stubs/android/content/*.java \
  "$P"/tools/testsrc/protocol-stubs/android/content/pm/*.java \
  "$P"/tools/testsrc/protocol-stubs/android/net/*.java \
  "$P"/tools/testsrc/protocol-stubs/android/os/*.java \
  "$P"/tools/testsrc/protocol-stubs/io/ghx/vpn/core/*.java \
  "$P"/tools/testsrc/protocol-stubs/io/ghx/vpn/svc/*.java \
  "$SRC"/io/ghx/vpn/core/VpnLease.java "$SRC"/io/ghx/vpn/core/ProtocolProfile.java \
  "$SRC"/io/ghx/vpn/core/ProtocolGuard.java "$SRC"/io/ghx/vpn/core/Ikev2Backend.java \
  "$P"/tools/testsrc/AuditProtocolBackend.java
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$PROTO:$TC/android.jar" AuditProtocolBackend
printf '\nOffline JVM tests passed. Source-string checks: run node tools/testsrc/AuditTunContract.js separately.\n'

# Real Cloudflare Activity/policy under inert JVM Android/WebView doubles; no renderer/network.
WEB="$OUT/web"
mkdir -p "$WEB"
find "$P/tools/testsrc/web-stubs" -name '*.java' > "$WEB/sources.txt"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -d "$WEB" @"$WEB/sources.txt" "$SRC/io/ghx/vpn/SpeedWebActivity.java" "$SRC/io/ghx/vpn/net/SpeedWebPolicy.java" "$P/tools/testsrc/AuditSpeedWeb.java"
"$J/java" -Djava.io.tmpdir="$OUT" -cp "$WEB" io.ghx.vpn.AuditSpeedWeb
