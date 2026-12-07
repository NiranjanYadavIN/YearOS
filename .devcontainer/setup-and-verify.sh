#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${PROJECT_ROOT}"

REQUIRED_GRADLE_VERSION="9.3.1"
WRAPPER_PROPS="gradle/wrapper/gradle-wrapper.properties"
WRAPPER_JAR="gradle/wrapper/gradle-wrapper.jar"

log() {
  printf '[devcontainer-setup] %s\n' "$*"
}

fail() {
  printf '[devcontainer-setup] ERROR: %s\n' "$*" >&2
  exit 1
}

# 1. Ensure Gradle user cache directory is writable (handles named Docker volume mount permissions)
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-${HOME}/.gradle}"
if [ ! -d "${GRADLE_USER_HOME}" ]; then
  mkdir -p "${GRADLE_USER_HOME}" 2>/dev/null || sudo mkdir -p "${GRADLE_USER_HOME}"
fi
if [ ! -w "${GRADLE_USER_HOME}" ] && command -v sudo >/dev/null 2>&1; then
  sudo chown -R "$(id -u):$(id -g)" "${GRADLE_USER_HOME}"
fi

# 2. Verify Java toolchain
command -v java >/dev/null 2>&1 || fail "java is not available on PATH."
log "Java version:"
java -version 2>&1 | sed 's/^/  /'

# 3. Verify Android SDK environment (and install missing required packages if needed)
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android/sdk}}"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT}}"
[ -d "${ANDROID_SDK_ROOT}" ] || fail "ANDROID_SDK_ROOT directory not found at ${ANDROID_SDK_ROOT}."

if [ -d "${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin" ]; then
  export PATH="${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin:${ANDROID_SDK_ROOT}/platform-tools:${PATH}"
fi

missing_sdk_pkgs=()
[ -d "${ANDROID_SDK_ROOT}/platform-tools" ] || missing_sdk_pkgs+=("platform-tools")
[ -d "${ANDROID_SDK_ROOT}/platforms/android-36" ] || missing_sdk_pkgs+=("platforms;android-36")
[ -d "${ANDROID_SDK_ROOT}/platforms/android-36.1" ] || missing_sdk_pkgs+=("platforms;android-36.1")
[ -d "${ANDROID_SDK_ROOT}/build-tools/36.0.0" ] || missing_sdk_pkgs+=("build-tools;36.0.0")

if [ "${#missing_sdk_pkgs[@]}" -gt 0 ]; then
  command -v sdkmanager >/dev/null 2>&1 || fail "Missing Android SDK components (${missing_sdk_pkgs[*]}) and sdkmanager is unavailable."
  log "Installing missing Android SDK components: ${missing_sdk_pkgs[*]}"
  yes | sdkmanager --sdk_root="${ANDROID_SDK_ROOT}" --licenses >/dev/null 2>&1 || true
  sdkmanager --sdk_root="${ANDROID_SDK_ROOT}" "${missing_sdk_pkgs[@]}"
fi
log "Android SDK verified at ${ANDROID_SDK_ROOT}"

# 4. Restore debug.keystore from debug.keystore.base64 in fresh clones (since debug.keystore is gitignored)
if [ ! -f "${PROJECT_ROOT}/debug.keystore" ] && [ -f "${PROJECT_ROOT}/debug.keystore.base64" ]; then
  log "Restoring debug.keystore from debug.keystore.base64..."
  base64 -d "${PROJECT_ROOT}/debug.keystore.base64" > "${PROJECT_ROOT}/debug.keystore"
fi

# 5. Determine expected Gradle version from gradle-wrapper.properties if valid, else fallback to 9.3.1
detect_required_gradle_version() {
  if [ -f "${WRAPPER_PROPS}" ]; then
    local url
    url="$(grep -E '^distributionUrl=' "${WRAPPER_PROPS}" | head -n1 | cut -d'=' -f2- | tr -d '\r' || true)"
    if [[ "${url}" =~ gradle-([0-9]+\.[0-9]+(\.[0-9]+)?)-(bin|all)\.zip ]]; then
      printf '%s\n' "${BASH_REMATCH[1]}"
      return 0
    fi
  fi
  printf '%s\n' "${REQUIRED_GRADLE_VERSION}"
}

TARGET_GRADLE_VERSION="$(detect_required_gradle_version)"

check_wrapper_integrity() {
  [ -f "gradlew" ] || return 1
  [ -s "gradlew" ] || return 1
  sh -n "gradlew" >/dev/null 2>&1 || return 1
  [ -f "gradlew.bat" ] || return 1
  [ -s "gradlew.bat" ] || return 1
  [ -f "${WRAPPER_PROPS}" ] || return 1
  grep -qE "^distributionUrl=https\\\\?://services\.gradle\.org/distributions/gradle-${TARGET_GRADLE_VERSION}-(bin|all)\.zip" "${WRAPPER_PROPS}" || return 1
  [ -f "${WRAPPER_JAR}" ] || return 1
  [ -s "${WRAPPER_JAR}" ] || return 1

  if command -v jar >/dev/null 2>&1; then
    jar tf "${WRAPPER_JAR}" 2>/dev/null | grep -q '^org/gradle/wrapper/GradleWrapperMain\.class$' || return 1
  elif command -v unzip >/dev/null 2>&1; then
    unzip -Z1 "${WRAPPER_JAR}" 2>/dev/null | grep -q '^org/gradle/wrapper/GradleWrapperMain\.class$' || return 1
  fi

  if [ ! -x "gradlew" ]; then
    chmod +x gradlew
  fi

  ./gradlew --version >/dev/null 2>&1 || return 1
  return 0
}

recover_gradle_wrapper() {
  log "Gradle Wrapper check failed or incomplete. Recovering wrapper for Gradle ${TARGET_GRADLE_VERSION}..."
  local tmp_dir
  tmp_dir="$(mktemp -d)"
  trap 'rm -rf "${tmp_dir}"' RETURN

  local gradle_bin=""
  if command -v gradle >/dev/null 2>&1 && gradle --version 2>/dev/null | grep -q "Gradle ${TARGET_GRADLE_VERSION}"; then
    gradle_bin="$(command -v gradle)"
  else
    local dist_zip="${tmp_dir}/gradle-${TARGET_GRADLE_VERSION}-bin.zip"
    local dist_url="https://services.gradle.org/distributions/gradle-${TARGET_GRADLE_VERSION}-bin.zip"
    log "Downloading ${dist_url}..."
    curl -fsSL "${dist_url}" -o "${dist_zip}"
    unzip -q "${dist_zip}" -d "${tmp_dir}"
    gradle_bin="${tmp_dir}/gradle-${TARGET_GRADLE_VERSION}/bin/gradle"
  fi

  "${gradle_bin}" wrapper --gradle-version "${TARGET_GRADLE_VERSION}" --distribution-type bin --no-daemon
  chmod +x gradlew
  log "Gradle Wrapper recovery complete."
}

if check_wrapper_integrity; then
  log "Gradle Wrapper integrity check passed (Gradle ${TARGET_GRADLE_VERSION})."
else
  recover_gradle_wrapper
  check_wrapper_integrity || fail "Gradle Wrapper verification failed even after recovery."
fi

log "Active Gradle Wrapper version:"
./gradlew --version | sed 's/^/  /'
log "Dev container environment is ready."
