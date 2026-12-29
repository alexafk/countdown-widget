#!/usr/bin/env bash
set -euo pipefail

# 零 Gradle 依赖的 Android 原生命令行构建脚本（用于 GitHub Actions / Linux 环境）
ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
BUILD_DIR="$ROOT_DIR/build"
GEN_DIR="$BUILD_DIR/gen"
CLASSES_DIR="$BUILD_DIR/classes"
TEST_CLASSES_DIR="$BUILD_DIR/test-classes"
DEX_DIR="$BUILD_DIR/dex"
APK_DIR="$BUILD_DIR/apk"
KEYSTORE="$BUILD_DIR/debug.keystore"
OUT_APK="$BUILD_DIR/countdown-widget-debug.apk"

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$SDK_ROOT" ]]; then
  echo "错误：未找到 ANDROID_SDK_ROOT 或 ANDROID_HOME" >&2
  exit 1
fi

# 自动选择最新可用的 build-tools 与 platform（优先 35）
if [[ -d "$SDK_ROOT/build-tools/35.0.0" ]]; then
  BUILD_TOOLS="$SDK_ROOT/build-tools/35.0.0"
else
  BUILD_TOOLS="$(find "$SDK_ROOT/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
fi

if [[ -f "$SDK_ROOT/platforms/android-35/android.jar" ]]; then
  ANDROID_JAR="$SDK_ROOT/platforms/android-35/android.jar"
else
  ANDROID_JAR="$(find "$SDK_ROOT/platforms" -mindepth 2 -maxdepth 2 -name "android.jar" | sort -V | tail -n 1)"
fi

AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

echo "使用 Build-Tools: $BUILD_TOOLS"
echo "使用 Platform Jar: $ANDROID_JAR"

rm -rf "$BUILD_DIR"
mkdir -p "$GEN_DIR" "$CLASSES_DIR" "$TEST_CLASSES_DIR" "$DEX_DIR" "$APK_DIR"

echo "==> [1/7] 运行日期计算、闹钟格式化、自适应字号、分享解析与 NotifyHub 配置单元测试"
javac -encoding UTF-8 -d "$TEST_CLASSES_DIR" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/CountdownFormatter.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/WidgetSizeCalculator.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/AlarmFormatter.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/SharedItemParser.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/NotifyHubConfig.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/WeatherFormatter.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/WidgetConfig.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/WeatherConfig.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/GeelyFormatter.java" \
  "$ROOT_DIR/src/com/oneplus/countdownwidget/VersionChecker.java" \
  "$ROOT_DIR/tests/CountdownFormatterTest.java"
java -cp "$TEST_CLASSES_DIR" CountdownFormatterTest

echo "==> [2/7] 编译 Android 资源 (aapt2 compile)"
"$AAPT2" compile --dir "$ROOT_DIR/res" -o "$BUILD_DIR/res.zip"

echo "==> [3/7] 链接资源并生成 R.java (aapt2 link)"
"$AAPT2" link \
  -o "$APK_DIR/unsigned-unaligned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT_DIR/AndroidManifest.xml" \
  --java "$GEN_DIR" \
  --auto-add-overlay \
  "$BUILD_DIR/res.zip"

echo "==> [4/7] 编译 Java 源码 (javac)"
mapfile -t JAVA_FILES < <(find "$ROOT_DIR/src" "$GEN_DIR" -name "*.java" | sort)
javac -encoding UTF-8 --release 11 \
  -classpath "$ANDROID_JAR" \
  -d "$CLASSES_DIR" \
  "${JAVA_FILES[@]}"

echo "==> [5/7] 转换字节码为 DEX (d8)"
mapfile -t CLASS_FILES < <(find "$CLASSES_DIR" -name "*.class" | sort)
"$D8" \
  --min-api 26 \
  --lib "$ANDROID_JAR" \
  --output "$DEX_DIR" \
  "${CLASS_FILES[@]}"

echo "==> [6/7] 打包并对齐 APK (zipalign)"
(
  cd "$DEX_DIR"
  zip -u "$APK_DIR/unsigned-unaligned.apk" classes*.dex
)
"$ZIPALIGN" -f -p 4 "$APK_DIR/unsigned-unaligned.apk" "$APK_DIR/unsigned-aligned.apk"

echo "==> [7/7] 签署 APK (apksigner)"
if [[ -n "${ANDROID_KEYSTORE_BASE64:-}" && -n "${ANDROID_KEYSTORE_PASSWORD:-}" && -n "${ANDROID_KEY_ALIAS:-}" ]]; then
  echo "使用固定签名证书 (GitHub Secrets)"
  KEYSTORE="$BUILD_DIR/fixed-signing.p12"
  printf '%s' "$ANDROID_KEYSTORE_BASE64" | tr -d '\r\n ' | base64 -d > "$KEYSTORE"
  "$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-type PKCS12 \
    --ks-pass "env:ANDROID_KEYSTORE_PASSWORD" \
    --key-pass "env:ANDROID_KEYSTORE_PASSWORD" \
    --ks-key-alias "$ANDROID_KEY_ALIAS" \
    --out "$OUT_APK" \
    "$APK_DIR/unsigned-aligned.apk"
  rm -f "$KEYSTORE"
else
  echo "警告：未提供固定签名 Secret，回退至临时 debug.keystore"
  keytool -genkeypair \
    -keystore "$KEYSTORE" \
    -storepass android \
    -keypass android \
    -alias androiddebugkey \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" \
    -noprompt >/dev/null 2>&1

  "$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --out "$OUT_APK" \
    "$APK_DIR/unsigned-aligned.apk"
fi

echo "==> 校验 APK 元信息与签名"
"$AAPT2" dump badging "$OUT_APK" | head -n 20
"$APKSIGNER" verify --verbose --print-certs "$OUT_APK" | head -n 20

ls -lh "$OUT_APK"
echo "构建完成: $OUT_APK"
