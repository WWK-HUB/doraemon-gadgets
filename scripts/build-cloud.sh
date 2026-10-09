#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

# Forge 1.20.1 must use Java 17, even when the environment defaults to a newer JDK.
if [[ -d /usr/lib/jvm/java-17-openjdk-amd64 ]]; then
    export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
elif [[ -d /usr/lib/jvm/java-17-openjdk-arm64 ]]; then
    export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
if ! java -version 2>&1 | head -n 1 | grep -Eq 'version "17\.'; then
    echo 'Java 17 is required. Run bash scripts/setup-cloud.sh first.' >&2
    exit 1
fi
if [[ $# -eq 0 ]]; then
    # Release compilation/decompilation memory before launching the Minecraft server.
    bash ./gradlew --no-daemon --max-workers=2 build test -x downloadAssets
    set -- runGameTestServer -x downloadAssets
fi
exec bash ./gradlew --no-daemon --max-workers=2 "$@"
