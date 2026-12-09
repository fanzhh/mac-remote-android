#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
EDDSA_JAR=$(find "$HOME/.gradle/caches" -name "eddsa-0.3.0.jar" | head -n 1)
if [ -z "${EDDSA_JAR:-}" ]; then
  echo "eddsa-0.3.0.jar not found in ~/.gradle/caches; run ./gradlew :app:compileDebugKotlin first." >&2
  exit 1
fi
exec java -cp "$EDDSA_JAR" "$SCRIPT_DIR/GlassPortKeygen.java" "$@"
