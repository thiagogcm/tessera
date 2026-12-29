#!/usr/bin/env bash
# Run from the repository root. Only the requested backend goes on the consumer's path.
set -euo pipefail
target=${1:-static}
profile=()
group=static
module=example.pages
artifact=tessera-compiler
case "$target" in
  static) names=(Site Form Outline Rail Trail Menu Metadata Inspect Diagnose Tabs Notice Capture Crop Listing Responsive Metric Waterfall) ;;
  site|form|outline|rail|trail|menu|metadata|inspect|diagnose|tabs|notice|capture|crop|listing|responsive|metric|waterfall) names=("${target^}") ;;
  rejected)
    echo "examples/rejected/Rejected.java"
    cat -n examples/rejected/Rejected.java
    exit 0
    ;;
  counter|brush|monitor)
    names=("${target^}")
    profile=(-Pwasm)
    group=live
    module=example.live
    artifact=tessera-browser
    ;;
  *) echo "Choose static, site, form, outline, rail, trail, menu, metadata, inspect, diagnose, rejected, tabs, notice, capture, crop, listing, responsive, metric, waterfall, brush, monitor or counter." >&2; exit 2 ;;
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
  if ! javac -proc:none -d "$out/$mode" "${flags[@]}" "${sources[@]}"; then
    echo "For parent, part owner or backend errors, run just check-example rejected." >&2
    exit 1
  fi
  for name in "${names[@]}"; do
    if [[ $mode == class-path ]]; then
      java -ea -cp "$out/$mode:$path" "example.$name"
    else
      java -ea --module-path "$out/$mode:$path" -m "$module/example.$name"
    fi
    echo "PASS $name ($mode)"
  done
done
