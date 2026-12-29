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

check 0 "brush zoom" "just check-example brush" "TimeBrush.svg" "TimeSlider.START"
check 0 "live dashboard" "just check-example monitor" "new SeriesPlot" "visibleInterval"
check 0 "plot frame" "just check-example monitor" "plot.frame(" "frame.layout("
check 0 "TimeNavigation.full" 'full(dev.nthings.tessera.visualization.TimeWindow)'
check 0 "SeriesView.follow" "follow()"
check 0 "axis ticks" "just check-example waterfall" "window.ticks"
check 0 "TagElement.markerEnd" "markerEnd(dev.nthings.tessera.core.ElementRef)"
check 0 waterfall "just check-example waterfall" ".clip(task)"

check 0 rules 'duplicate-id' 'markdown-front-matter' 'missing-route-fragment' 'nested-interactive'
check 0 "link two pages" "just check-example site" "SiteDefinition.of"
check 0 "form validation" "just check-example form" "Field.of"
check 0 "Field.o*" "of(java.lang.String, dev.nthings.tessera.components.Select)" "of(java.lang.String, dev.nthings.tessera.core.TagElement)"
check 0 duplicate-id 'firstOccurrence()' 'docs/diagnostics.md:'
check 0 '[image-dimensions] page "Gallery" > <img>' '.dimensions(width, height)' 'Fix:'
check 0 missing-route-fragment 'destination page' 'redirects'
check 0 control-selection 'bindSelectedValues'
check 0 markdown-front-matter 'YAML'
check 1 '[unknown-rule] tab' 'just api rules'
check 0 'copy selected tabs' 'just check-example tabs'
check 0 'image search metadata' 'just check-example metadata'
check 0 Markdown.parse 'parse(java.nio.file.Path) throws java.io.IOException'
check 0 'fetched results' 'SearchPalette.INDEXED_RESULT' 'SearchPalette.AUTHORED_RESULT'
check 0 'wrong parent' 'DocumentElement.of' 'just check-example outline'
check 0 'wrong part owner' 'ContentTabs.SELECTED_TAB' 'just check-example tabs'
check 0 'live backend' 'LiveElement.of' 'just check-example counter'
check 0 'empty-content-tabs' 'diagnostic.format()' 'just check-example diagnose'
check 0 'computed style' 'BrowserStyles.script()' 'explainStyles' 'just check-example inspect'
check 0 'mobile page outline' 'just check-example outline' 'TableOfContents.of("On this page")'
check 0 TableOfContents 'requires dev.nthings.tessera.compiler;' 'DocumentElement.of'
check 0 'breadcrumb separator' 'just check-example trail' 'Breadcrumbs.SEPARATOR'
check 0 'outline rail' 'just check-example rail' '.tableOfContents(outline)'
check 0 TableOfContents.SUMMARY 'ComponentPart<dev.nthings.tessera.document.components.TableOfContents>'
check 0 "responsive recipe" "just check-example responsive" "recipe::forSize"
check 0 ScopeBlock.andThen "ScopeBlock andThen("
check 0 Button.styles 'Button styles(dev.nthings.tessera.css.StyleBlock)'
check 0 Button "All signatures"
check 0 "Button.st*" "Button styles(dev.nthings.tessera.css.StyleBlock)"
check 0 "Button.*" "Button styles(" "Button command("
check 0 "*.scopeStyles" "just api dev.nthings.tessera.components.ContentTabs.scopeStyles"
check 0 "Item.withShort*" "withShortcut(java.lang.String)"
check 1 "Button.unknown*" "No accessible"
check 1 "*.viewTransition" "No accessible member"
check 1 "*.*" "exact member name"
check 0 Image.styles 'Image styles(dev.nthings.tessera.css.StyleBlock)' 'just check-example crop'
check 0 Image.rounded 'Image rounded(dev.nthings.tessera.css.CssLength)'
check 0 'image crop' 'just check-example crop' '.styles(lantern.crop(1, 1))'
check 0 Drawer.triggerButton 'Button triggerButton(java.lang.String)'
check 0 Button.onClick 'Drawer.triggerButton' 'LiveElement.of(button)' 'just api counter'
check 0 'design system' 'just check-example metric' 'extends ScopedComponent<Metric>'
check 0 ScopedComponent.defaultStyles 'protected void defaultStyles(dev.nthings.tessera.components.ComponentStyle<C>)'
check 0 ScopedComponent.buildHost 'protected dev.nthings.tessera.core.TagElement buildHost('
check 0 ComponentPart.styles 'ComponentStyle.Block<C> styles('
check 1 ScopedComponent.configureTheme 'No accessible'
check 0 'publish custom part' 'just check-example notice' 'ComponentStyle.of(Notice.class, scope)'
check 0 'copy code' 'just check-example listing' 'CodeControls.of(listing)' 'CodeBlock.TOOLBAR'
check 0 'host capture' 'just check-example capture' 'DocumentElement.of(host)'
check 0 Counter 'import dev.nthings.tessera.css.Counter;'
check 0 counter 'just check-example counter' 'context.root().update'
check 0 ContentTabs.SELECTED_TAB 'ComponentPart<dev.nthings.tessera.components.ContentTabs>'
check 0 Dropdown.Item.withShortcut 'withShortcut(java.lang.String)'
check 1 Item 'Dropdown.Item' 'SearchPalette.Item'
check 1 Button.sizes 'Related members  size'
check 1 dev.nthings.tessera.internal.engine.Placement 'No matching type'
check 1 BuiltinComponent 'No matching type'

# Exercise every documented correction and verify the line reference against the source row.
catalog=$(just api rules)
while read -r code _; do
  result=$(bash examples/api.sh "$code")
  line=$(sed -n '3s/^  docs\/diagnostics.md:\([0-9][0-9]*\)$/\1/p' <<< "$result")
  [[ -n $line && $result == *"  Fix: "?* ]] || { echo "Missing fix or location for $code" >&2; exit 1; }
  row=$(sed -n "${line}p" docs/diagnostics.md)
  [[ $row == "| \`$code\` | "* ]] || { echo "Wrong location for $code" >&2; exit 1; }
done <<< "$catalog"
echo "PASS diagnostic catalog"
