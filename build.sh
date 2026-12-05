#!/usr/bin/env bash
# 玲序 构建脚本（无 Gradle）
# 依赖：JDK 17、Android SDK（platforms;android-34 + build-tools;34.0.0）
# 可选环境变量：
#   ANDROID_SDK_ROOT / ANDROID_HOME  SDK 根目录
#   AAPT2 / D8 / ZIPALIGN / APKSIGNER  自定义工具路径（arm64 设备上可指向系统包）
#   KEYSTORE / KS_PASS / KEY_ALIAS / KEY_PASS  签名配置
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
BT="${BUILD_TOOLS:-$SDK/build-tools/34.0.0}"
AJ="${PLATFORM_JAR:-$SDK/platforms/android-34/android.jar}"
AAPT2="${AAPT2:-$BT/aapt2}"
D8="${D8:-$BT/d8}"
ZIPALIGN="${ZIPALIGN:-$BT/zipalign}"
APKSIGNER="${APKSIGNER:-$BT/apksigner}"
OUT="${1:-$ROOT/dist/lingxu.apk}"
KEYSTORE="${KEYSTORE:-$ROOT/keystore.jks}"
KS_PASS="${KS_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-lingxu}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"

[ -f "$AJ" ] || { echo "找不到 android.jar：$AJ（先装 platforms;android-34）"; exit 1; }
mkdir -p "$ROOT/build/gen" "$ROOT/build/classes" "$ROOT/build/dex" "$(dirname "$OUT")"
cd "$ROOT"

echo "== 编译资源"
"$AAPT2" compile --dir res -o build/res.zip
"$AAPT2" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml -A assets \
    --java build/gen -R build/res.zip --auto-add-overlay

echo "== 编译 Java"
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$AJ" -classpath "$AJ" \
    -d build/classes "$(find build/gen -name R.java)" $(find java -name '*.java') 2>&1 \
    | grep -v "uses or overrides a deprecated API" || true
[ -n "$(find build/classes -name 'MainActivity.class')" ] || { echo "javac 失败"; exit 1; }

echo "== 生成 dex"
"$D8" --lib "$AJ" --min-api 23 --release --output build/dex $(find build/classes -name '*.class')

echo "== 打包"
python3 - <<'PY'
import zipfile, shutil
shutil.copy('build/base.apk', 'build/withdex.apk')
with zipfile.ZipFile('build/withdex.apk', 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
PY
"$ZIPALIGN" -f -p 4 build/withdex.apk build/aligned.apk

echo "== 签名"
if [ ! -f "$KEYSTORE" ]; then
    echo "未找到密钥库，生成临时调试密钥：$KEYSTORE"
    keytool -genkeypair -keystore "$KEYSTORE" -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass "$KS_PASS" -keypass "$KEY_PASS" -dname "CN=Lingxu, O=Lingxu, C=CN"
fi
"$APKSIGNER" sign --min-sdk-version 23 --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KEY_PASS" --out "$OUT" build/aligned.apk
"$APKSIGNER" verify --min-sdk-version 23 "$OUT" && echo "构建成功：$OUT"
