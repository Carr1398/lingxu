#!/bin/bash
set -e
export JAVA_HOME=/root/workspace/android/jdk-17.0.2
export PATH=$JAVA_HOME/bin:$PATH
A=/root/workspace/android
export LD_LIBRARY_PATH=$A/tools/usr/lib:$A/tools/usr/lib/aarch64-linux-gnu:$A/tools/usr/lib/aarch64-linux-gnu/android
BT=$A/sdk/build-tools/34.0.0; AJ=$A/sdk/platforms/android-34/android.jar; AAPT2=$A/tools/usr/bin/aapt2
P=$A/reichapter
OUT=${1:-build/reichapter.apk}
cd $P
rm -rf build; mkdir -p build/gen build/classes build/dex
$AAPT2 compile --dir res -o build/res.zip
$AAPT2 link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml -A assets --java build/gen -R build/res.zip --auto-add-overlay
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$AJ" -classpath "$AJ" -d build/classes $(find build/gen -name R.java) $(find java -name "*.java") 2>&1 | grep -v "uses or overrides a deprecated API" || true
[ -n "$(find build/classes -name MainActivity.class)" ] || { echo "JAVAC_FAILED"; exit 1; }
$BT/d8 --lib "$AJ" --min-api 23 --release --output build/dex $(find build/classes -name '*.class')
python3 - <<'EOF'
import zipfile, shutil
shutil.copy('build/base.apk','build/withdex.apk')
with zipfile.ZipFile('build/withdex.apk','a',zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex','classes.dex')
EOF
$A/tools/usr/bin/zipalign -f -p 4 build/withdex.apk build/aligned.apk
$BT/apksigner sign --min-sdk-version 23 --ks reichapter.jks --ks-pass pass:android --key-pass pass:android --out "$OUT" build/aligned.apk
$BT/apksigner verify --min-sdk-version 23 "$OUT" >/dev/null && echo "BUILD_OK $OUT"
$A/tools/usr/bin/aapt2 dump badging "$OUT" 2>/dev/null | head -1
ls -lh "$OUT"
