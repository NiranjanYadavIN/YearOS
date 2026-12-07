FROM mcr.microsoft.com/devcontainers/base:ubuntu-24.04

ARG DEBIAN_FRONTEND=noninteractive
ARG ANDROID_COMPILE_SDK=36
ARG ANDROID_BUILD_TOOLS=36.0.0
ARG ANDROID_CMDLINE_TOOLS_VERSION=11076708

ENV ANDROID_HOME=/opt/android/sdk
ENV ANDROID_SDK_ROOT=/opt/android/sdk
ENV JAVA_HOME=/usr/lib/jvm/temurin-21-jdk
ENV GRADLE_USER_HOME=/home/vscode/.gradle
ENV PATH="${JAVA_HOME}/bin:${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin:${ANDROID_SDK_ROOT}/platform-tools:${PATH}"

# Install minimal system dependencies and Eclipse Temurin JDK 21 (compatible with AGP 9.1.1 & Gradle 9.3.1)
RUN apt-get update && apt-get install -y --no-install-recommends \
        bash \
        ca-certificates \
        curl \
        git \
        gnupg \
        libstdc++6 \
        unzip \
        wget \
        zip \
        zlib1g \
    && mkdir -p /etc/apt/keyrings \
    && curl -fsSL https://packages.adoptium.net/artifactory/api/gpg/key/public | gpg --dearmor -o /etc/apt/keyrings/adoptium.gpg \
    && echo "deb [signed-by=/etc/apt/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb $(. /etc/os-release && echo "$VERSION_CODENAME") main" > /etc/apt/sources.list.d/adoptium.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends temurin-21-jdk \
    && ln -sfn /usr/lib/jvm/temurin-21-jdk-* "${JAVA_HOME}" \
    && rm -rf /var/lib/apt/lists/*

# Install Android SDK command-line tools and strictly required SDK components for this project
RUN mkdir -p "${ANDROID_SDK_ROOT}/cmdline-tools" \
    && curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_TOOLS_VERSION}_latest.zip" -o /tmp/cmdline-tools.zip \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_SDK_ROOT}/cmdline-tools" \
    && mv "${ANDROID_SDK_ROOT}/cmdline-tools/cmdline-tools" "${ANDROID_SDK_ROOT}/cmdline-tools/latest" \
    && rm -f /tmp/cmdline-tools.zip \
    && yes | sdkmanager --sdk_root="${ANDROID_SDK_ROOT}" --licenses > /dev/null 2>&1 || true \
    && sdkmanager --sdk_root="${ANDROID_SDK_ROOT}" \
        "cmdline-tools;latest" \
        "platform-tools" \
        "platforms;android-${ANDROID_COMPILE_SDK}" \
        "platforms;android-${ANDROID_COMPILE_SDK}.1" \
        "build-tools;${ANDROID_BUILD_TOOLS}" \
    && yes | sdkmanager --sdk_root="${ANDROID_SDK_ROOT}" --licenses > /dev/null 2>&1 || true \
    && chmod -R a+rX "${ANDROID_SDK_ROOT}" \
    && mkdir -p "${GRADLE_USER_HOME}" \
    && chown -R vscode:vscode "${GRADLE_USER_HOME}" "${ANDROID_SDK_ROOT}"
