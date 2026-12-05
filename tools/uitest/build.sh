#!/system/bin/sh
# Isolated offline APK: test-only bounded wake lock; no network, service or native libs executed.
set -eu
TC=/data/local/tmp/tc
J=$TC/jvm/java-17-openjdk/bin
P=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd -P)
OUT=$P/uitest-build
mkdir "$OUT"
mkdir "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/apk"
export LD_LIBRARY_PATH=$TC/jvm/java-17-openjdk/lib:$TC/jvm/java-17-openjdk/lib/server:$TC/lib
$TC/aapt2 compile --dir "$P/app/src/main/res" -o "$OUT/res.zip"
$TC/aapt2 link -o "$OUT/base.apk" -I "$TC/android.jar" --manifest "${AUDIT_MANIFEST:-$P/tools/uitest/AndroidManifest.xml}" --java "$OUT/gen" --custom-package io.ghx.vpn -A "$P/app/src/main/assets" -A "$P/tools/testsrc/fixtures" -R "$OUT/res.zip" --min-sdk-version 24 --target-sdk-version 35 --auto-add-overlay
sh "$P/tools/prepare-crypto.sh" "$P" "$OUT"
mkdir "$OUT/compiler-stubs"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$TC/android.jar" -d "$OUT/compiler-stubs" "$P/tools/compiler-stubs/java/lang/invoke/LambdaMetafactory.java"
find "$P/app/src/main/java" "$OUT/gen" "$P/tools/uitest" "$P/tools/testsrc/crypto" -name '*.java' ! -path '*/net/daniellehmann/*' > "$OUT/sources.txt"
$J/javac -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$OUT/compiler-stubs:$TC/android.jar" -cp "$OUT/bc-android.jar" -d "$OUT/classes" @"$OUT/sources.txt"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
$J/java -cp "$TC/d8.jar" com.android.tools.r8.D8 --min-api 24 --lib "$TC/android.jar" --output "$OUT/dex" @"$OUT/classes.txt" "$OUT/bc-android.jar"
(cd "$OUT/apk" && unzip -q "$OUT/base.apk")
cp "$OUT"/dex/classes*.dex "$OUT/apk/"
$J/javac -nowarn -d "$OUT" "$P/tools/ZipPack.java"
$J/java -cp "$OUT" ZipPack "$OUT/apk" "$OUT/unsigned.apk"
: "${KEYSTORE_PASSWORD:?Set the original keystore password in the environment}"
export KEYSTORE_PASSWORD
$J/java -jar "$TC/apksigner.jar" sign --ks "${KEYSTORE:-$TC/litlink.jks}" --ks-type JKS --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEYSTORE_PASSWORD --out "$OUT/ui-audit.apk" "$OUT/unsigned.apk"
