#!/usr/bin/env bash
# Run from the repository root. Only the requested backend goes on the consumer's path.
set -euo pipefail
target=${1:-static}
profile=()
group=static
module=example.pages
artifact=tessera-compiler
case "$target" in
  static) names=(Outline Rail Trail Menu Metadata Inspect Diagnose Tabs Notice Capture Crop Listing) ;;
  outline|rail|trail|menu|metadata|inspect|diagnose|tabs|notice|capture|crop|listing) names=("${target^}") ;;
  rejected) names=() ;;
  counter)
    names=(Counter)
    profile=(-Pwasm)
    group=live
    module=example.live
    artifact=tessera-browser
    ;;
  *) echo "Choose static, outline, rail, trail, menu, metadata, inspect, diagnose, rejected, tabs, notice, capture, crop, listing or counter." >&2; exit 2 ;;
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
  if (( ${#sources[@]} )); then
    if ! javac -proc:none -d "$out/$mode" "${flags[@]}" "${sources[@]}"; then
      echo "For parent, part owner or backend errors, run just check-example rejected." >&2
      exit 1
    fi
  fi
  for name in "${names[@]}"; do
    if [[ $mode == class-path ]]; then
      java -ea -cp "$out/$mode:$path" "example.$name"
    else
      java -ea --module-path "$out/$mode:$path" -m "$module/example.$name"
    fi
    echo "PASS $name ($mode)"
  done

  [[ $target == static || $target == rejected ]] || continue
  invalid=examples/rejected/Rejected.java
  if javac -proc:none -XDrawDiagnostics -d "$out/rejected" "${flags[@]}" "$invalid" 2>"$out/errors"; then
    echo "Expected $invalid to fail" >&2
    exit 1
  fi
  # Require a specific failure and a working alternative for every marked line. Reject unrelated errors too.
  awk '
    NR == FNR {
      if (NF >= 3 && $(NF-2) == "reject") { first[NR] = $(NF-1); second[NR] = $NF }
      next
    }
    /compiler.err/ {
      split($1, loc, ":")
      n = loc[2]
      if (loc[1] != "Rejected.java" || !(n in first) || !index($0, first[n]) ||
          !index($0, second[n])) exit 1
      if (second[n] == "onClick") {
        if (!/compiler.err.cant.resolve.location.args/) exit 1
        fix = "LiveElement.of(button).onClick(handler) for Java events. See just api Button.onClick"
      } else {
        if (!/compiler.misc.inconvertible.types/) exit 1
        if (second[n] == "IntoElement")
          fix = "DocumentElement.of(div(), outline) for document children. See just api outline"
        else if (second[n] == "ContentTabs")
          fix = "ContentTabs.SELECTED_TAB inside ContentTabs.scopeStyles. See just api tabs"
        else if (second[n] == "SearchPalette")
          fix = "SearchPalette.INDEXED_RESULT for fetched links or AUTHORED_RESULT for items. See just api metadata"
        else if (second[n] == "TableOfContents")
          fix = "TableOfContents.LINK inside TableOfContents.scopeStyles. See just api rail"
        else exit 1
      }
      print "Rejected.java:" n " (" first[n] " / " second[n] ")  Try " fix
      delete first[n]
    }
    END { if (!n || length(first)) exit 1 }
  ' "$invalid" "$out/errors" || { cat "$out/errors" >&2; exit 1; }
  echo "PASS invalid parent, backend and part owners rejected ($mode)"
done
