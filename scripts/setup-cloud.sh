#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

if ! command -v javac >/dev/null 2>&1 || ! javac -version 2>&1 | grep -Eq '^javac 17\.'; then
    if [[ ! -d /usr/lib/jvm/java-17-openjdk-amd64 && ! -d /usr/lib/jvm/java-17-openjdk-arm64 ]]; then
        if [[ $(id -u) -eq 0 ]]; then
            apt-get update
            apt-get install -y --no-install-recommends openjdk-17-jdk-headless
        else
            sudo -n apt-get update
            sudo -n apt-get install -y --no-install-recommends openjdk-17-jdk-headless
        fi
    fi
fi
# Populate the published environment's Gradle/Forge caches and verify its baseline.
bash scripts/build-cloud.sh
