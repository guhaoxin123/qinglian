#!/system/bin/sh
set -eu
TC=${TC:-/data/local/tmp/tc}
J=$TC/jvm/java-17-openjdk/bin
P=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
SRC=$P/app/src/main
OUT=$P/build-$(date +%Y%m%d-%H%M%S)-$$
export LD_LIBRARY_PATH=$TC/jvm/java-17-openjdk/lib:$TC/jvm/java-17-openjdk/lib/server:$TC/lib
CP=$P/third_party/jna-classes.jar:$P/third_party/snakeyaml-2.5.jar
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/apk" "$OUT/gen" "$OUT/tools" "$OUT/stubs"
"$J/javac" -d "$OUT/tools" "$P/tools/SourceList.java" "$P/tools/ZipPack.java" "$P/tools/VerifyInputs.java"
"$J/java" -cp "$OUT/tools" VerifyInputs "$P"
"$J/java" -cp "$OUT/tools" SourceList .java "$SRC/java" > "$OUT/sources.txt"
"$TC/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$TC/aapt2" link -o "$OUT/base.apk" -I "$TC/android.jar" --manifest "$SRC/AndroidManifest.xml" --java "$OUT/gen" -A "$SRC/assets" -R "$OUT/res.zip" --min-sdk-version 24 --target-sdk-version 35 --auto-add-overlay
"$J/java" -cp "$OUT/tools" SourceList .java "$OUT/gen" >> "$OUT/sources.txt"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$TC/android.jar" -d "$OUT/stubs" "$P/tools/compiler-stubs/java/lang/invoke/LambdaMetafactory.java"
"$J/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$OUT/stubs:$TC/android.jar" -cp "$CP" -d "$OUT/classes" @"$OUT/sources.txt"
"$J/java" -cp "$OUT/tools" SourceList .class "$OUT/classes" > "$OUT/classes.txt"
"$J/java" -cp "$TC/d8.jar" com.android.tools.r8.D8 --min-api 24 --lib "$TC/android.jar" --output "$OUT/dex" @"$OUT/classes.txt" "$P/third_party/jna-classes.jar" "$P/third_party/snakeyaml-2.5.jar"
(cd "$OUT/apk" && unzip -q "$OUT/base.apk")
cp "$OUT"/dex/classes*.dex "$OUT/apk/"
mkdir -p "$OUT/apk/lib/arm64-v8a"
cp "$SRC"/jniLibs/arm64-v8a/*.so "$OUT/apk/lib/arm64-v8a/"
"$J/java" -cp "$OUT/tools" ZipPack "$OUT/apk" "$OUT/unsigned.apk"
: "${KEYSTORE:?Set KEYSTORE to a signing key; never include the key in source}"
: "${KEYSTORE_PASSWORD:?Set KEYSTORE_PASSWORD}"
export KEYSTORE_PASSWORD
"$J/java" -jar "$TC/apksigner.jar" sign --ks "$KEYSTORE" --ks-type JKS --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEYSTORE_PASSWORD --out "$OUT/qinglian-little_1.0-arm64.apk" "$OUT/unsigned.apk"
"$J/java" -jar "$TC/apksigner.jar" verify --verbose --print-certs "$OUT/qinglian-little_1.0-arm64.apk"
BYTES=$(wc -c < "$OUT/qinglian-little_1.0-arm64.apk")
[ "$BYTES" -le 10000000 ] || { echo "APK exceeds 10 MB target" >&2; exit 1; }
printf '%s\n' "$OUT/qinglian-little_1.0-arm64.apk"
