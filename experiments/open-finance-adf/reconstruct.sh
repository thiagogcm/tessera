#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
EXP="$(cd "$(dirname "$0")" && pwd)"
JAVA_HOME="${JAVA_HOME:-/opt/jdk-25}"
export PATH="$JAVA_HOME/bin:$PATH"

TESSERA_JAR="$ROOT/tessera/target/tessera-1.0.0-SNAPSHOT.jar"
COMPILER_JAR="$ROOT/tessera-compiler/target/tessera-compiler-1.0.0-SNAPSHOT.jar"
if [[ ! -f "$TESSERA_JAR" || ! -f "$COMPILER_JAR" ]]; then
  (cd "$ROOT" && ./mvnw -B -ntp -DskipTests package)
fi

# Runtime needs the compiler's encoder dependency.
ENCODER_JAR="$(find "$HOME/.m2/repository/org/owasp/encoder/encoder" -name 'encoder-*.jar' ! -name '*sources*' ! -name '*javadoc*' | sort | tail -n 1)"
if [[ -z "$ENCODER_JAR" ]]; then
  echo "OWASP encoder jar not found in the local Maven repository" >&2
  exit 1
fi

OUT_CLASSES="$EXP/out/classes"
mkdir -p "$OUT_CLASSES"
javac --release 25 -cp "$TESSERA_JAR:$COMPILER_JAR" -d "$OUT_CLASSES" "$EXP/src/Json.java" "$EXP/src/Reconstruct.java"
java -cp "$OUT_CLASSES:$TESSERA_JAR:$COMPILER_JAR:$ENCODER_JAR" Reconstruct \
  "$EXP/fixtures" "$EXP/out/site" "$EXP/out/reconstruct-stats.json"
