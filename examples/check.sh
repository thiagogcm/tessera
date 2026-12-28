#!/usr/bin/env bash
# Run from the repository root. Only the requested backend goes on the consumer's path.
set -euo pipefail
target=${1:-static}
profile=()
group=static
module=example.pages
artifact=tessera-compiler
case "$target" in
  static) names=(Outline Rail Trail Menu Metadata Inspect Tabs Notice Capture Crop Listing) ;;
  outline|rail|trail|menu|metadata|inspect|tabs|notice|capture|crop|listing) names=("${target^}") ;;
  counter)
    names=(Counter)
    profile=(-Pwasm)
    group=live
    module=example.live
    artifact=tessera-browser
    ;;
  *) echo "Choose static, outline, rail, trail, menu, metadata, inspect, tabs, notice, capture, crop, listing or counter." >&2; exit 2 ;;
esac

./mvnw -B -ntp -q "${profile[@]}" -pl "$artifact" -am -DskipTests package \
  org.apache.maven.plugins:maven-dependency-plugin:3.9.0:build-classpath \
  -DincludeScope=compile -Dmdep.outputFile=target/examples.classpath

# Use the version of the core jar selected by this reactor build.
deps=$(<"$artifact/target/examples.classpath")
jar=$(tr ':' '\n' <<< "$deps" | grep '/tessera/target/tessera-.*\.jar$')
path="$artifact/target/$artifact-${jar##*/tessera-}:$deps"
sources=()
for name in "${names[@]}"; do sources+=("examples/$group/example/$name.java"); done
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT

for mode in class-path module-path; do
  flags=("--$mode" "$path")
  if [[ $mode == module-path ]]; then
    flags+=("examples/$group/module-info.java")
  fi
  javac -proc:none -d "$out/$mode" "${flags[@]}" "${sources[@]}"
  for name in "${names[@]}"; do
    if [[ $mode == class-path ]]; then
      java -ea -cp "$out/$mode:$path" "example.$name"
    else
      java -ea --module-path "$out/$mode:$path" -m "$module/example.$name"
    fi
    echo "PASS $name ($mode)"
  done

  [[ $target == static ]] || continue
  invalid=examples/rejected/Rejected.java
  if javac -proc:none -XDrawDiagnostics -d "$out/rejected" "${flags[@]}" "$invalid" 2>"$out/errors"; then
    echo "Expected $invalid to fail" >&2
    exit 1
  fi
  # Each marked line must fail for the indicated pair of types. Reject unrelated errors too.
  awk '
    NR == FNR {
      if (NF >= 3 && $(NF-2) == "reject") { first[NR] = $(NF-1); second[NR] = $NF }
      next
    }
    /compiler.err/ {
      split($1, loc, ":")
      n = loc[2]
      if (loc[1] != "Rejected.java" || !(n in first) || !index($0, first[n]) ||
          !index($0, second[n]) || !/compiler.misc.inconvertible.types/) exit 1
      delete first[n]
    }
    END { if (length(first)) exit 1 }
  ' "$invalid" "$out/errors" || { cat "$out/errors" >&2; exit 1; }
  echo "PASS invalid placement and part owners rejected ($mode)"
done
