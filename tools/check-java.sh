#!/system/bin/sh
# Compile resources, app and synthetic tests without signing/installing/starting VPN.
set -eu
TC=${TC:-/data/local/tmp/tc}
P=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
O=${1:?Pass a new absolute output directory}
[ ! -e "$O" ] || { echo 'Output exists; use a fresh directory' >&2; exit 1; }
J=$TC/jvm/java-17-openjdk/bin
export LD_LIBRARY_PATH=$TC/jvm/java-17-openjdk/lib:$TC/jvm/java-17-openjdk/lib/server:$TC/lib
SRC=$P/app/src/main
CP=$P/third_party/jna-classes.jar:$P/third_party/snakeyaml-2.5.jar
mkdir -p "$O/classes" "$O/dex" "$O/gen" "$O/tools" "$O/stubs" "$O/testclasses" "$O/testconfigs" "$O/testdex"
"$J/javac" -d "$O/tools" "$P/tools/SourceList.java"
"$J/java" -cp "$O/tools" SourceList .java "$SRC/java" > "$O/sources.txt"
"$TC/aapt2" compile --dir "$SRC/res" -o "$O/res.zip"
"$TC/aapt2" link -o "$O/base.apk" -I "$TC/android.jar" --manifest "$SRC/AndroidManifest.xml" --java "$O/gen" -A "$SRC/assets" -R "$O/res.zip" --min-sdk-version 24 --target-sdk-version 35 --auto-add-overlay
"$J/java" -cp "$O/tools" SourceList .java "$O/gen" >> "$O/sources.txt"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$TC/android.jar" -d "$O/stubs" "$P/tools/compiler-stubs/java/lang/invoke/LambdaMetafactory.java"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$O/stubs:$TC/android.jar" -cp "$CP" -d "$O/classes" @"$O/sources.txt"
"$J/java" -cp "$O/tools" SourceList .class "$O/classes" > "$O/classes.txt"
"$J/java" -cp "$TC/d8.jar" com.android.tools.r8.D8 --min-api 24 --lib "$TC/android.jar" --output "$O/dex" @"$O/classes.txt" "$P/third_party/jna-classes.jar" "$P/third_party/snakeyaml-2.5.jar"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -cp "$O/classes:$CP" -d "$O/testclasses" "$P/tools/testsrc/OfflineTest.java" "$P/tools/testsrc/NativeConfigTest.java"
"$J/java" -cp "$O/testclasses:$O/classes:$CP" OfflineTest "$O/testconfigs"
"$J/java" -cp "$O/tools" SourceList .class "$O/testclasses" > "$O/testclasses.txt"
"$J/java" -cp "$TC/d8.jar" com.android.tools.r8.D8 --min-api 24 --lib "$TC/android.jar" --classpath "$O/classes" --classpath "$P/third_party/jna-classes.jar" --classpath "$P/third_party/snakeyaml-2.5.jar" --output "$O/testdex" @"$O/testclasses.txt"
CLASSPATH="$O/testdex/classes.dex:$O/dex/classes.dex" /system/bin/app_process /system/bin OfflineTest "$O/testconfigs"
printf 'PASS Java + D8 + JVM + ART: %s\n' "$O"
