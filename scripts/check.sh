#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)

echo "[1/2] 验证后端"
(cd "$ROOT/server" && ./mvnw -B verify)

echo "[2/2] 验证 Android"
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ]; then
  echo "未检测到 Android SDK，跳过 Android 构建；GitHub Actions 会执行完整检查。"
else
  (cd "$ROOT/android" && ./gradlew :core:model:test :core:rule:test :core:safety:test testDebugUnitTest lintDebug assembleDebug)
fi
