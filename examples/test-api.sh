#!/usr/bin/env bash
set -euo pipefail

check() {
  local expected=$1 query=$2 result status=0
  shift 2
  result=$(just api "$query" 2>&1) || status=$?
  if [[ $status != "$expected" ]]; then
    echo "Unexpected status $status for $query" >&2
    echo "$result" >&2
    exit 1
  fi
  for text in "$@"; do
    if [[ $result != *"$text"* ]]; then
      echo "Missing '$text' for $query" >&2
      echo "$result" >&2
      exit 1
    fi
  done
  echo "PASS lookup $query"
}

# Look up tasks in the words an author would use, including recovery from a type error.
check 0 "brush zoom" "just check-example brush"
check 0 "live dashboard" "just check-example monitor"
check 0 "wrong parent" "just check-example outline"
check 0 "wrong part owner" "just check-example tabs"
check 0 Button.onClick 'LiveElement.of(button)' 'just api counter'

# Distinguish a task from a type and guide callers when a name is ambiguous or misspelled.
check 0 counter 'just check-example counter'
check 0 Counter 'dev.nthings.tessera.css.Counter'
check 1 Item 'Dropdown.Item' 'SearchPalette.Item'
check 1 Button.sizes ' size'
check 0 'Button.st*' 'styles('
check 0 '*.scopeStyles' 'ContentTabs.scopeStyles'
check 1 '*.*' 'exact member name'

# Follow a pasted error to the relevant help, including its link into the guide.
check 1 '[unknown-rule] tab' 'just api rules'
check 0 rules 'image-dimensions'
diagnostic=$(just api '[image-dimensions] page "Gallery" > <img>')
if [[ $diagnostic != *'.dimensions(width, height)'* ||
      ! $diagnostic =~ docs/diagnostics\.md:([1-9][0-9]*) ]]; then
  echo "Missing fix or location for the image error: $diagnostic" >&2
  exit 1
fi
sed -n "${BASH_REMATCH[1]}p" docs/diagnostics.md | grep -Fq 'image-dimensions' || {
  echo "The image error points to the wrong part of the guide" >&2
  exit 1
}
echo "PASS diagnostic lookup"
