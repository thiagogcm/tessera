#!/usr/bin/env bash
set -euo pipefail

# Rule lookups use the checked-in guide even when the Java build is broken.
query=${1:-}
if [[ $query =~ ^[[:space:]]*\[([a-z0-9-]+)\] ]]; then
  query=${BASH_REMATCH[1]}
  pasted=true
else
  pasted=false
fi
if [[ $query == rules || $query =~ ^[a-z]+(-[a-z0-9]+)+$ || $pasted == true ]]; then
  if awk -v query="$query" -F ' *[|] *' '
    $2 == "Rule" && $4 == "How to fix it" { rules = 1; next }
    !/^\|/ { rules = 0 }
    rules && $2 ~ /^`[a-z0-9-]+`$/ {
      code = substr($2, 2, length($2) - 2)
      if (query == "rules") {
        print code "  " $3
        found = 1
      } else if (code == query) {
        print "[" code "] " $3
        print "  Fix: " $4
        print "  " FILENAME ":" NR
        found = 1
      }
    }
    END { exit !found }
  ' docs/diagnostics.md; then
    if [[ $query == empty-content-tabs ]]; then
      cat examples/static/example/Diagnose.java
    fi
    exit 0
  elif [[ $pasted == true || $query == rules ]]; then
    echo "No matching diagnostic. Run just api rules to list known codes." >&2
    exit 1
  fi
fi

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
