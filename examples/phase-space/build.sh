#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

tessera build --sizes
# Use the exact same compiler, browser API and Web Image SDK as the installed CLI.
bin=$(realpath "$(command -v tessera)")
lib=$(dirname "$bin")/../examples
cp="$lib/common/*:$lib/live/*:$lib/static/*"
modules="$lib/common:$lib/live:$lib/static"
javac --module-path "$modules" --add-modules dev.nthings.tessera.compiler,dev.nthings.tessera.browser \
    -encoding UTF-8 -proc:none -d target/standalone src/main/java/phase/*.java
java -cp "target/standalone:$cp" phase.Site
echo "Saved target/Phase-Space.html"
