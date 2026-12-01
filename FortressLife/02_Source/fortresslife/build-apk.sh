#!/usr/bin/env bash
# ============================================================
# 筑基人生 FortressLife — 一键打 debug APK（v2.0）
#
# 用法（Git Bash）：  bash build-apk.sh
# 可选：              bash build-apk.sh :app:testDebugUnitTest
#
# 优先使用工作区 .build-tools 里的便携 JDK 17 / Android SDK 与已缓存的 Gradle，
# 找不到时回退到系统 JAVA_HOME / ANDROID_HOME / gradlew.bat。
# 全程不写系统注册表、不需要管理员权限。
# ============================================================
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DELIVERY="$(cd "$HERE/../.." && pwd)"                 # .../FortressLife
TOOLS="$(cd "$DELIVERY/.." && pwd)/.build-tools"      # 工作区/.build-tools
OUT_DIR="$DELIVERY/01_APK"
TASKS=("$@")
if [ ${#TASKS[@]} -eq 0 ]; then TASKS=(:app:assembleDebug); fi

# ---------- 1. JDK 17 ----------
if { [ -x "$TOOLS/jdk17/bin/java.exe" ] || [ -x "$TOOLS/jdk17/bin/java" ]; } \
   && [ -z "${FORCE_SYSTEM_JDK:-}" ]; then
    export JAVA_HOME="$TOOLS/jdk17"
fi
if [ -z "${JAVA_HOME:-}" ] || { [ ! -x "$JAVA_HOME/bin/java" ] && [ ! -x "$JAVA_HOME/bin/java.exe" ]; }; then
    echo "ERROR: 找不到 JDK 17。请先安装，或把便携 JDK 解压到 $TOOLS/jdk17" >&2
    exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"
echo "[1/4] JAVA_HOME = $JAVA_HOME"

# ---------- 2. Android SDK ----------
if [ -d "$TOOLS/sdk/platforms/android-35" ] && [ -z "${FORCE_SYSTEM_SDK:-}" ]; then
    export ANDROID_HOME="$TOOLS/sdk"
fi
if [ -z "${ANDROID_HOME:-}" ]; then
    echo "ERROR: 未设置 ANDROID_HOME，且 $TOOLS/sdk 下没有 platform-35" >&2
    exit 1
fi
export ANDROID_SDK_ROOT="$ANDROID_HOME"
echo "[2/4] ANDROID_HOME = $ANDROID_HOME"

# local.properties 需要 Windows 风格路径，且反斜杠必须转义
if command -v cygpath >/dev/null 2>&1; then
    SDK_WIN="$(cygpath -w "$ANDROID_HOME")"
else
    SDK_WIN="$ANDROID_HOME"
fi
SDK_PROP="${SDK_WIN//\\/\\\\}"
printf '# 由 build-apk.sh 生成，已在 .gitignore 中忽略\nsdk.dir=%s\n' "$SDK_PROP" \
    > "$HERE/local.properties"

# ---------- 3. Gradle ----------
CACHED="$(ls -1 "$HOME"/.gradle/wrapper/dists/gradle-*/'*'/gradle-*/bin/gradle.bat 2>/dev/null | head -1 || true)"
if [ -n "$CACHED" ] && [ -f "$CACHED" ]; then
    GRADLE=("$CACHED")
    echo "[3/4] 使用缓存 Gradle: $CACHED"
elif [ -f "$HERE/gradlew.bat" ]; then
    GRADLE=("$HERE/gradlew.bat")
    echo "[3/4] 使用项目 Gradle Wrapper"
else
    echo "ERROR: 找不到 Gradle" >&2
    exit 1
fi

# ---------- 4. 构建 ----------
cd "$HERE"
"${GRADLE[@]}" "${TASKS[@]}" --no-daemon --console=plain

# ---------- 5. 收集产物 ----------
APK="$HERE/app/build/outputs/apk/debug/app-debug.apk"
VERSION_NAME="$(sed -n 's/^fortresslife.versionName=//p' "$HERE/gradle.properties" | tail -1)"
VERSION_NAME="${VERSION_NAME:-3.0.0-PhaseA}"
APK_NAME="FortressLife_v${VERSION_NAME}-debug.apk"
if [ -f "$APK" ]; then
    mkdir -p "$OUT_DIR"
    cp -f "$APK" "$OUT_DIR/$APK_NAME"
    echo "[4/4] OK -> $OUT_DIR/$APK_NAME"
    ls -lh "$OUT_DIR/$APK_NAME"
else
    echo "[4/4] 构建完成，但没有 debug APK 产物（可能只跑了测试任务）"
fi
