#!/bin/bash
# Build manual do APK (sem Gradle): aapt2 + javac + d8 + zipalign + apksigner
set -e
cd "$(dirname "$0")"
export JAVA_HOME="$HOME/workspace/tools/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$HOME/workspace/tools/android-sdk/build-tools/34.0.0"
AJAR="$HOME/workspace/tools/android-sdk/platforms/android-34/android.jar"
OUT="$HOME/workspace/your_files/ilha-viva-survival.apk"
rm -rf build && mkdir -p build/classes build/dex

# 1) recursos + manifest
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$AJAR" --manifest AndroidManifest.xml build/res.zip

# 2) compilar Java
find src -name '*.java' > build/sources.txt
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJAR" -d build/classes @build/sources.txt

# 3) dex
"$BT/d8" --lib "$AJAR" --output build/dex $(find build/classes -name '*.class')

# 4) juntar dex no apk, alinhar e assinar
cd build && zip -q unsigned.apk -j dex/classes.dex && cd ..
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
# IMPORTANTE: nunca apagar/regenerar a debug.keystore — a atualização dentro
# do jogo só instala por cima se o APK novo tiver a MESMA assinatura.
if [ ! -f debug.keystore ]; then
  echo "AVISO: gerando keystore nova — atualizações não vão instalar por cima das versões antigas!"
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore debug.keystore -alias androiddebugkey \
    -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=TPoll,C=BR"
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" build/aligned.apk
echo "APK pronto: $OUT"
