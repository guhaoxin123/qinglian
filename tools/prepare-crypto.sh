#!/system/bin/sh
# Explicit private Provider namespace: Android's bootclasspath BC must never shadow it.
set -eu
P=$1
OUT=$2
J=/data/local/tmp/tc/jvm/java-17-openjdk/bin
BC=$P/app/libs/bcprov-jdk18on-1.83.jar
JJ=$P/tools/lib/jarjar-assembly-1.18.1.jar
case "$(sha256sum "$BC")" in
  "82cf3a2af766c3bc874f6d36b9f20a8b99a8f09762dc776e8a227a45d8daaafb "*) ;;
  *) echo 'Bouncy Castle checksum mismatch' >&2; exit 1 ;;
esac
case "$(sha256sum "$JJ")" in
  "0315ca7f439f23b9e099170407c89fd4e06c1a1785669c4125bf501cc5d87fb0 "*) ;;
  *) echo 'JarJar checksum mismatch' >&2; exit 1 ;;
esac
"$J/javac" -d "$OUT" "$P/tools/JarForAndroid.java"
"$J/java" -cp "$OUT" JarForAndroid "$BC" "$OUT/bc-root.jar"
"$J/java" -Djava.io.tmpdir="$OUT" -jar "$JJ" process "$P/tools/crypto-rules.txt" "$OUT/bc-root.jar" "$OUT/bc-android.jar"
