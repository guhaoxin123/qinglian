#!/system/bin/sh
set -eu
TC=${TC:-/data/local/tmp/tc}
P=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
O=${1:?Pass build output directory}
J=$TC/jvm/java-17-openjdk/bin
export LD_LIBRARY_PATH=$TC/jvm/java-17-openjdk/lib:$TC/jvm/java-17-openjdk/lib/server:$TC/lib
mkdir -p "$O/testclasses" "$O/testconfigs" "$O/testdex"
CP=$O/classes:$P/third_party/jna-classes.jar:$P/third_party/snakeyaml-2.5.jar
"$J/javac" -encoding UTF-8 -source 8 -target 8 -cp "$CP:$TC/android.jar" -d "$O/testclasses" "$P/tools/testsrc/OfflineTest.java" "$P/tools/testsrc/NativeConfigTest.java" "$P/tools/testsrc/SubscriptionUpdateTest.java" "$P/tools/testsrc/AndroidStateTest.java" "$P/tools/testsrc/Feature14Test.java" "$P/tools/testsrc/DiagnosticNativeTest.java" "$P/tools/testsrc/Update15Test.java" "$P/tools/testsrc/UpdateCacheTest.java" "$P/tools/testsrc/UpdateProviderTest.java" "$P/tools/testsrc/UpdatePublicProbe.java"
"$J/java" -cp "$O/testclasses:$CP" OfflineTest "$O/testconfigs"
"$J/java" -cp "$O/testclasses:$CP" SubscriptionUpdateTest
"$J/java" -cp "$O/testclasses:$CP" Update15Test "$O"
"$J/java" -cp "$O/testclasses:$CP" UpdateCacheTest "$O"
"$J/java" -cp "$O/testclasses:$CP" Feature14Test "$O/testconfigs"
"$J/java" -cp "$O/testclasses:$CP" DiagnosticNativeTest "$P/app/src/main/jniLibs/arm64-v8a"
"$J/java" -cp "$O/testclasses:$CP" NativeConfigTest "$P/app/src/main/jniLibs/arm64-v8a" "$O/testconfigs" --require-protocol
"$J/java" -cp "$O/tools" SourceList .class "$O/testclasses" > "$O/testclasses.txt"
"$J/java" -cp "$TC/d8.jar" com.android.tools.r8.D8 --min-api 24 --lib "$TC/android.jar" --classpath "$O/classes" --classpath "$P/third_party/jna-classes.jar" --classpath "$P/third_party/snakeyaml-2.5.jar" --output "$O/testdex" @"$O/testclasses.txt"
# Execute DEX under Android ART in a standalone shell process: no APK install, Activity or VPN.
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin OfflineTest "$O/testconfigs"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin SubscriptionUpdateTest
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin Update15Test "$O"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin UpdateCacheTest "$O"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin Feature14Test "$O/testconfigs"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin DiagnosticNativeTest "$P/app/src/main/jniLibs/arm64-v8a"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin UpdateProviderTest "$O"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin AndroidStateTest "$O"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin NativeConfigTest "$P/app/src/main/jniLibs/arm64-v8a" "$O/testconfigs" --require-protocol

# Synthetic PackageManager on the JVM only; public certificate, never a signing key.
mkdir -p "$O/signature-testclasses"
"$J/java" -cp "$O/tools" SourceList .java "$P/tools/testsrc/signature-stubs" > "$O/signature-stubs.txt"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -cp "$CP" -d "$O/signature-testclasses" @"$O/signature-stubs.txt" "$P/app/src/main/java/io/ql/little/core/SignatureGuard.java" "$P/tools/testsrc/UpdateSignatureTest.java"
"$J/java" -cp "$O/signature-testclasses:$CP" UpdateSignatureTest "$P/tools/testsrc/fixtures/original-public-cert.der"
