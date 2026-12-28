#!/usr/bin/env bash
set -euo pipefail

# Include uncommitted source edits. Keep repeat lookups local without rerunning Maven.
inputs=(pom.xml)
outputs=(tessera-markdown/target/api.path tessera-browser/target/api.path)
for library in tessera tessera-compiler tessera-markdown tessera-browser; do
  inputs+=("$library/pom.xml" "$library/src/main/java")
  outputs+=("$library/target/classes/module-info.class")
done
revision=$(git rev-parse --short HEAD)
if [[ -n $(git status --porcelain -- "${inputs[@]}" examples) ]]; then
  revision+=-dirty
fi
sources=$(find "${inputs[@]}" -type f -print0 | sort -z | xargs -0 shasum -a 256 | git hash-object --stdin)
stamp=target/api.sources
ready() {
  local output
  for output in "${outputs[@]}"; do
    [[ -s $output ]] || return 1
  done
  [[ -f $stamp && $(<"$stamp") == "$sources" ]]
}
if ! ready; then
  echo "Building Tessera's Java APIs for lookup..." >&2
  ./mvnw -q -B -ntp -Pwasm -pl tessera-markdown,tessera-browser -am compile \
    org.apache.maven.plugins:maven-dependency-plugin:3.9.0:build-classpath \
    -DincludeScope=compile -Dmdep.outputFile=target/api.path
  mkdir -p target
  echo "$sources" > "$stamp"
fi
path=tessera-markdown/target/classes:tessera-browser/target/classes
path+=":$(<tessera-markdown/target/api.path):$(<tessera-browser/target/api.path)"
# Publish complete class files together. Keep the tool separate from the library module path.
tool=target/api-tool/$(git hash-object examples/Api.java).jar
if [[ ! -s $tool ]]; then
  mkdir -p target/api-tool
  tmp=$(mktemp -d target/api-tool/build.XXXXXXXX)
  trap 'rm -rf "$tmp"' EXIT
  javac --release 25 -proc:none -d "$tmp/classes" examples/Api.java
  jar --create --file "$tmp/api.jar" -C "$tmp/classes" .
  mv "$tmp/api.jar" "$tool"
fi
java -cp "$tool" Api "$path" "$revision" "$@"
