#!/usr/bin/env bash
# ThuChi Pro - đóng gói APK trên Linux / macOS, KHÔNG cần Android Studio.
# Yêu cầu: JDK 17+, curl, unzip và có Internet.
# Lần đầu chạy sẽ tự tải Android SDK (~1 GB) vào thư mục .android-sdk.
set -euo pipefail
cd "$(dirname "$0")"

command -v java >/dev/null || { echo "[LỖI] Chưa cài Java. Hãy cài JDK 17 (https://adoptium.net/) rồi chạy lại."; exit 1; }

export ANDROID_HOME="${ANDROID_HOME:-$PWD/.android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
SDKM="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"

if [ ! -x "$SDKM" ]; then
  echo "[1/4] Đang tải Android command-line tools ..."
  case "$(uname -s)" in Darwin) OS=mac ;; *) OS=linux ;; esac
  tmp="$(mktemp -d)"
  curl -fL -o "$tmp/cmdtools.zip" "https://dl.google.com/android/repository/commandlinetools-${OS}-11076708_latest.zip"
  unzip -q "$tmp/cmdtools.zip" -d "$tmp"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$tmp"
fi

echo "[2/4] Đồng ý điều khoản Android SDK ..."
yes | "$SDKM" --sdk_root="$ANDROID_HOME" --licenses >/dev/null || true

echo "[3/4] Cài Android SDK Platform 35 và Build-Tools ..."
"$SDKM" --sdk_root="$ANDROID_HOME" "platforms;android-35" "build-tools;34.0.0"

echo "[4/4] Đang build APK (lần đầu Gradle tải thư viện nên hơi lâu) ..."
[ -x ./gradlew ] || chmod +x ./gradlew
./gradlew assembleDebug

cp app/build/outputs/apk/debug/app-debug.apk ThuChiPro.apk
echo
echo "XONG! File APK: $PWD/ThuChiPro.apk"
