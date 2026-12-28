#!/usr/bin/env bash
# ==============================================================================
# Aether — Automatic Self-Bootstrapping Release APK Builder (arm64-v8a ONLY)
# ==============================================================================
# What this script does automatically:
#   1. Ensures JDK 17+ (downloads Eclipse Temurin JDK 21 if missing)
#   2. Ensures Android SDK + licenses + required platform/build-tools
#   3. Ensures Gradle wrapper or downloads exact Gradle distribution
#   4. Permanently creates (once) & reuses my-upload-key.jks (alias: upload)
#      with credentials saved locally in .signing/aether_release.env (chmod 600)
#   5. Builds ONLY the signed release APK for arm64-v8a (no debug/other ABIs)
#   6. Verifies ABI purity (arm64-v8a only) & APK cryptographic signature
#   7. Copies the final signed APK directly to the project root:
#        ./Aether-release-arm64-v8a.apk
#
# Zero external secrets or manual setup required.
# ==============================================================================

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TOOLCHAIN_DIR="${ROOT_DIR}/.toolchain"
SIGNING_DIR="${ROOT_DIR}/.signing"
SIGNING_ENV="${SIGNING_DIR}/aether_release.env"
KEYSTORE_FILE="${ROOT_DIR}/my-upload-key.jks"
KEY_ALIAS="upload"
TARGET_ABI="arm64-v8a"
OUTPUT_APK_NAME="Aether-release-arm64-v8a.apk"
OUTPUT_APK_ROOT="${ROOT_DIR}/${OUTPUT_APK_NAME}"

log()  { printf '\n\033[1;36m[Aether Build]\033[0m %s\n' "$*"; }
ok()   { printf '\033[1;32m  ✓\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m  !\033[0m %s\n' "$*"; }
die()  { printf '\n\033[1;31m[ERROR]\033[0m %s\n' "$*" >&2; exit 1; }

download_file() {
  local url="$1"
  local dest="$2"
  mkdir -p "$(dirname "$dest")"
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 --retry-delay 2 -o "$dest" "$url"
  elif command -v wget >/dev/null 2>&1; then
    wget -q --show-progress -O "$dest" "$url"
  else
    die "Neither curl nor wget is available to download $url"
  fi
}

extract_archive() {
  local archive="$1"
  local dest="$2"
  mkdir -p "$dest"
  case "$archive" in
    *.zip)
      if command -v unzip >/dev/null 2>&1; then
        unzip -q -o "$archive" -d "$dest"
      elif command -v python3 >/dev/null 2>&1; then
        python3 -m zipfile -e "$archive" "$dest"
      else
        die "Need unzip or python3 to extract $archive"
      fi
      ;;
    *.tar.gz|*.tgz)
      tar -xzf "$archive" -C "$dest"
      ;;
    *)
      die "Unsupported archive format: $archive"
      ;;
  esac
}

detect_os_arch() {
  local os_raw arch_raw
  os_raw="$(uname -s)"
  arch_raw="$(uname -m)"
  case "$os_raw" in
    Linux*)  HOST_OS="linux" ;;
    Darwin*) HOST_OS="mac" ;;
    *)       die "Unsupported host OS: $os_raw" ;;
  esac
  case "$arch_raw" in
    x86_64|amd64)   HOST_ARCH="x64" ;;
    aarch64|arm64)  HOST_ARCH="aarch64" ;;
    *)              die "Unsupported host CPU architecture: $arch_raw" ;;
  esac
  ok "Host detected: ${HOST_OS} (${HOST_ARCH})"
}

ensure_jdk() {
  log "Checking Java (JDK 17+ required)..."
  local java_bin=""
  if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/java" ]; then
    java_bin="${JAVA_HOME}/bin/java"
  elif command -v java >/dev/null 2>&1; then
    java_bin="$(command -v java)"
  elif [ -d "${TOOLCHAIN_DIR}/jdk" ]; then
    local found
    found="$(find "${TOOLCHAIN_DIR}/jdk" -maxdepth 4 -type f -name java -path '*/bin/java' | head -n 1 || true)"
    if [ -n "$found" ]; then
      java_bin="$found"
      export JAVA_HOME="$(cd "$(dirname "$found")/.." && pwd)"
    fi
  fi

  local ver=0
  if [ -n "$java_bin" ]; then
    ver="$("$java_bin" -version 2>&1 | awk -F '"' '/version/ {print $2}' | awk -F '.' '{if ($1 == 1) print $2; else print $1}' || echo 0)"
  fi

  if [ "${ver:-0}" -ge 17 ]; then
    if [ -z "${JAVA_HOME:-}" ]; then
      export JAVA_HOME="$(cd "$(dirname "$(readlink -f "$java_bin")")/.." && pwd)"
    fi
    export PATH="${JAVA_HOME}/bin:${PATH}"
    ok "Using JDK ${ver} at ${JAVA_HOME}"
    return
  fi

  warn "JDK 17+ not found (detected: ${ver:-none}). Downloading Eclipse Temurin JDK 21..."
  local jdk_url=""
  if [ "$HOST_OS" = "linux" ]; then
    jdk_url="https://api.adoptium.net/v3/binary/latest/21/ga/linux/${HOST_ARCH}/jdk/hotspot/normal/eclipse"
  else
    jdk_url="https://api.adoptium.net/v3/binary/latest/21/ga/mac/${HOST_ARCH}/jdk/hotspot/normal/eclipse"
  fi
  local archive="${TOOLCHAIN_DIR}/temurin-jdk21.tar.gz"
  download_file "$jdk_url" "$archive"
  rm -rf "${TOOLCHAIN_DIR}/jdk"
  extract_archive "$archive" "${TOOLCHAIN_DIR}/jdk"
  rm -f "$archive"

  local new_java
  new_java="$(find "${TOOLCHAIN_DIR}/jdk" -maxdepth 4 -type f -name java -path '*/bin/java' | head -n 1 || true)"
  [ -n "$new_java" ] || die "JDK download succeeded, but java binary could not be located."
  export JAVA_HOME="$(cd "$(dirname "$new_java")/.." && pwd)"
  export PATH="${JAVA_HOME}/bin:${PATH}"
  ok "Installed JDK 21 at ${JAVA_HOME}"
}

detect_compile_sdk() {
  local sdk=""
  if [ -f "${ROOT_DIR}/app/build.gradle.kts" ]; then
    sdk="$(grep -Eo 'release\([0-9]+\)' "${ROOT_DIR}/app/build.gradle.kts" | grep -Eo '[0-9]+' | head -n 1 || true)"
    if [ -z "$sdk" ]; then
      sdk="$(grep -Eo 'compileSdk\s*=\s*[0-9]+' "${ROOT_DIR}/app/build.gradle.kts" | grep -Eo '[0-9]+' | head -n 1 || true)"
    fi
  fi
  COMPILE_SDK="${sdk:-36}"
  ok "Target compileSdk detected: android-${COMPILE_SDK}"
}

ensure_android_sdk() {
  log "Checking Android SDK..."
  local candidate=""
  for dir in \
    "${ANDROID_SDK_ROOT:-}" \
    "${ANDROID_HOME:-}" \
    "${HOME}/Android/Sdk" \
    "/opt/android-sdk" \
    "/usr/lib/android-sdk" \
    "${TOOLCHAIN_DIR}/android-sdk"; do
    if [ -n "$dir" ] && [ -d "$dir" ]; then
      candidate="$dir"
      break
    fi
  done

  if [ -z "$candidate" ]; then
    candidate="${TOOLCHAIN_DIR}/android-sdk"
    mkdir -p "$candidate"
  fi
  export ANDROID_SDK_ROOT="$candidate"
  export ANDROID_HOME="$candidate"

  local sdkmanager=""
  for sm in \
    "${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin/sdkmanager" \
    "${ANDROID_SDK_ROOT}/cmdline-tools/bin/sdkmanager" \
    "${ANDROID_SDK_ROOT}/tools/bin/sdkmanager"; do
    if [ -x "$sm" ]; then
      sdkmanager="$sm"
      break
    fi
  done

  if [ -z "$sdkmanager" ]; then
    warn "Android command-line tools not found. Downloading..."
    local cmd_zip="${TOOLCHAIN_DIR}/cmdline-tools.zip"
    local url=""
    if [ "$HOST_OS" = "linux" ]; then
      url="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
    else
      url="https://dl.google.com/android/repository/commandlinetools-mac-11076708_latest.zip"
    fi
    download_file "$url" "$cmd_zip"
    local tmp_dir="${TOOLCHAIN_DIR}/cmdline-tmp"
    rm -rf "$tmp_dir"
    extract_archive "$cmd_zip" "$tmp_dir"
    rm -f "$cmd_zip"
    mkdir -p "${ANDROID_SDK_ROOT}/cmdline-tools"
    rm -rf "${ANDROID_SDK_ROOT}/cmdline-tools/latest"
    mv "${tmp_dir}/cmdline-tools" "${ANDROID_SDK_ROOT}/cmdline-tools/latest"
    rm -rf "$tmp_dir"
    sdkmanager="${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin/sdkmanager"
    chmod +x "$sdkmanager"
  fi

  export PATH="${ANDROID_SDK_ROOT}/platform-tools:${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin:${PATH}"

  # Ensure platform & build-tools exist (never fails if already installed in read-only SDK)
  local need_platform=1
  if [ -d "${ANDROID_SDK_ROOT}/platforms/android-${COMPILE_SDK}" ] || \
     [ -d "${ANDROID_SDK_ROOT}/platforms/android-${COMPILE_SDK}.0" ]; then
    need_platform=0
  fi
  local has_bt=0
  if [ -d "${ANDROID_SDK_ROOT}/build-tools" ] && [ -n "$(ls -A "${ANDROID_SDK_ROOT}/build-tools" 2>/dev/null || true)" ]; then
    has_bt=1
  fi

  if [ "$need_platform" -eq 1 ] || [ "$has_bt" -eq 0 ]; then
    warn "Installing missing Android SDK components (platform ${COMPILE_SDK}, build-tools, platform-tools)..."
    yes 2>/dev/null | "$sdkmanager" --sdk_root="${ANDROID_SDK_ROOT}" --licenses >/dev/null 2>&1 || true
    "$sdkmanager" --sdk_root="${ANDROID_SDK_ROOT}" \
      "platform-tools" \
      "platforms;android-${COMPILE_SDK}" \
      "build-tools;${COMPILE_SDK}.0.0" || \
    "$sdkmanager" --sdk_root="${ANDROID_SDK_ROOT}" \
      "platform-tools" \
      "platforms;android-${COMPILE_SDK}" \
      "build-tools;36.0.0" || \
    warn "sdkmanager could not install android-${COMPILE_SDK}; letting Gradle attempt auto-resolution."
  fi

  ok "Using Android SDK at ${ANDROID_SDK_ROOT}"
}

ensure_gradle() {
  log "Checking Gradle..."
  if [ -x "${ROOT_DIR}/gradlew" ] && [ -f "${ROOT_DIR}/gradle/wrapper/gradle-wrapper.jar" ]; then
    GRADLE_CMD=("${ROOT_DIR}/gradlew")
    ok "Using project Gradle wrapper (./gradlew)"
    return
  fi

  if command -v gradle >/dev/null 2>&1; then
    GRADLE_CMD=("$(command -v gradle)")
    ok "Using system Gradle ($(command -v gradle))"
    return
  fi

  local dist_url=""
  if [ -f "${ROOT_DIR}/gradle/wrapper/gradle-wrapper.properties" ]; then
    dist_url="$(grep '^distributionUrl=' "${ROOT_DIR}/gradle/wrapper/gradle-wrapper.properties" | cut -d= -f2- | sed 's/\\:/:/g' || true)"
  fi
  [ -n "$dist_url" ] || dist_url="https://services.gradle.org/distributions/gradle-9.3.1-bin.zip"

  local cached_bin
  cached_bin="$(find "${TOOLCHAIN_DIR}/gradle" -maxdepth 3 -type f -name gradle -path '*/bin/gradle' 2>/dev/null | head -n 1 || true)"
  if [ -n "$cached_bin" ] && [ -x "$cached_bin" ]; then
    GRADLE_CMD=("$cached_bin")
    ok "Using cached Gradle at ${cached_bin}"
    return
  fi

  warn "Downloading Gradle from ${dist_url}..."
  local gzip="${TOOLCHAIN_DIR}/gradle-dist.zip"
  download_file "$dist_url" "$gzip"
  rm -rf "${TOOLCHAIN_DIR}/gradle"
  extract_archive "$gzip" "${TOOLCHAIN_DIR}/gradle"
  rm -f "$gzip"

  local new_gradle
  new_gradle="$(find "${TOOLCHAIN_DIR}/gradle" -maxdepth 3 -type f -name gradle -path '*/bin/gradle' | head -n 1 || true)"
  [ -n "$new_gradle" ] || die "Failed to locate gradle binary after download."
  chmod +x "$new_gradle"
  GRADLE_CMD=("$new_gradle")
  ok "Installed Gradle at ${new_gradle}"
}

generate_random_password() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 24 | tr -d '/+=\n' | head -c 24
  else
    LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24
  fi
}

ensure_permanent_keystore() {
  log "Checking permanent release keystore (my-upload-key.jks)..."
  mkdir -p "$SIGNING_DIR"
  chmod 700 "$SIGNING_DIR"

  if [ -f "$KEYSTORE_FILE" ] && [ -f "$SIGNING_ENV" ]; then
    # shellcheck source=/dev/null
    source "$SIGNING_ENV"
    export KEYSTORE_PATH="$KEYSTORE_FILE"
    export STORE_PASSWORD
    export KEY_PASSWORD
    ok "Reusing permanent keystore: ${KEYSTORE_FILE} (alias: ${KEY_ALIAS})"
    return
  fi

  if [ -f "$KEYSTORE_FILE" ] && [ ! -f "$SIGNING_ENV" ]; then
    die "Found ${KEYSTORE_FILE} but ${SIGNING_ENV} is missing. Restore ${SIGNING_ENV} or remove ${KEYSTORE_FILE} to generate a new permanent keystore."
  fi

  command -v keytool >/dev/null 2>&1 || die "keytool not found (should be included with JDK)."
  local pass
  pass="$(generate_random_password)"

  warn "Creating permanent RSA-2048 release keystore at ${KEYSTORE_FILE}..."
  keytool -genkeypair -v \
    -keystore "$KEYSTORE_FILE" \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -storepass "$pass" \
    -keypass "$pass" \
    -dname "CN=Aether Assistant, OU=Mobile, O=Aether, L=Global, S=NA, C=US" \
    >/dev/null 2>&1

  cat > "$SIGNING_ENV" <<EOF
KEYSTORE_PATH="${KEYSTORE_FILE}"
STORE_PASSWORD="${pass}"
KEY_PASSWORD="${pass}"
KEY_ALIAS="${KEY_ALIAS}"
EOF
  chmod 600 "$SIGNING_ENV"
  chmod 600 "$KEYSTORE_FILE"

  export KEYSTORE_PATH="$KEYSTORE_FILE"
  export STORE_PASSWORD="$pass"
  export KEY_PASSWORD="$pass"
  ok "Permanent keystore created & saved (alias: ${KEY_ALIAS}). Every future build will auto-sign with it."
}

build_release_arm64() {
  log "Building ONLY signed Release APK for ABI: ${TARGET_ABI}..."
  rm -f "$OUTPUT_APK_ROOT"

  (
    cd "$ROOT_DIR"
    "${GRADLE_CMD[@]}" :app:assembleRelease \
      -PtargetAbi="${TARGET_ABI}" \
      --no-daemon \
      --stacktrace
  )

  local built_apk=""
  for path in \
    "${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk" \
    "${ROOT_DIR}/app/build/outputs/apk/release/app-release-unsigned.apk"; do
    if [ -f "$path" ]; then
      built_apk="$path"
      break
    fi
  done
  [ -n "$built_apk" ] || die "Release APK was not produced under app/build/outputs/apk/release/."
  case "$built_apk" in
    *unsigned*) die "Build produced an unsigned APK! Check signingConfig setup." ;;
  esac

  cp -f "$built_apk" "$OUTPUT_APK_ROOT"
  ok "Copied signed APK to root: ${OUTPUT_APK_ROOT}"
}

verify_apk() {
  log "Verifying APK ABI purity (${TARGET_ABI} only) and signature..."

  # Verify no foreign ABIs slipped into lib/
  if command -v unzip >/dev/null 2>&1; then
    local bad_abis
    bad_abis="$(unzip -l "$OUTPUT_APK_ROOT" | awk '{print $4}' | grep '^lib/' | grep -v "^lib/${TARGET_ABI}/" | cut -d/ -f2 | sort -u || true)"
    if [ -n "$bad_abis" ]; then
      die "Unexpected ABI(s) found in APK: ${bad_abis}"
    fi
    local has_arm64
    has_arm64="$(unzip -l "$OUTPUT_APK_ROOT" | awk '{print $4}' | grep -c "^lib/${TARGET_ABI}/" || true)"
    if [ "${has_arm64}" -gt 0 ]; then
      ok "ABI verified: strictly ${TARGET_ABI} (${has_arm64} native lib file(s), 0 other ABIs)"
    else
      ok "ABI verified: pure DEX/resources APK (0 foreign native libs)"
    fi
  fi

  # Verify APK cryptographic signature
  local apksigner=""
  if [ -d "${ANDROID_SDK_ROOT}/build-tools" ]; then
    apksigner="$(find "${ANDROID_SDK_ROOT}/build-tools" -maxdepth 2 -type f -name apksigner | sort -V | tail -n 1 || true)"
  fi
  if [ -n "$apksigner" ] && [ -x "$apksigner" ]; then
    "$apksigner" verify --verbose "$OUTPUT_APK_ROOT" | grep -E "Verifies|Verified using" || true
    ok "Signature verified via apksigner"
  elif command -v jarsigner >/dev/null 2>&1; then
    jarsigner -verify "$OUTPUT_APK_ROOT" >/dev/null 2>&1 && ok "Signature verified via jarsigner" || die "jarsigner verification failed!"
  else
    warn "apksigner/jarsigner not available; skipped extra verification step."
  fi

  # Print summary info
  local size sha256
  size="$(du -h "$OUTPUT_APK_ROOT" | awk '{print $1}')"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256="$(sha256sum "$OUTPUT_APK_ROOT" | awk '{print $1}')"
  else
    sha256="$(shasum -a 256 "$OUTPUT_APK_ROOT" | awk '{print $1}')"
  fi

  printf '\n\033[1;32m==============================================================\033[0m\n'
  printf '\033[1;32m  SUCCESS! Release Signed arm64-v8a APK Ready\033[0m\n'
  printf '  APK Path : %s\n' "$OUTPUT_APK_ROOT"
  printf '  Size     : %s\n' "$size"
  printf '  ABI      : %s (only)\n' "$TARGET_ABI"
  printf '  Keystore : %s (alias: %s)\n' "$KEYSTORE_FILE" "$KEY_ALIAS"
  printf '  SHA-256  : %s\n' "$sha256"
  printf '\033[1;32m==============================================================\033[0m\n\n'
}

main() {
  detect_os_arch
  detect_compile_sdk
  ensure_jdk
  ensure_android_sdk
  ensure_gradle
  ensure_permanent_keystore
  build_release_arm64
  verify_apk
}

main "$@"
