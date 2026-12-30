# Redux site rebuilt with Tessera

Static rebuild of [redux.js.org](https://redux.js.org/) with Tessera. The homepage and
[Getting Started](https://redux.js.org/introduction/getting-started) are full pages. Shared chrome
matches the live Docusaurus 3.10.2 layout: top nav, library dropdown, search, color mode, docs
sidebar, breadcrumbs, table of contents, and footer.

Other Redux docs routes exist as chrome-complete stubs so sidebar and pager links stay local. Their
body text is not copied from the full docset.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd rebuilds/redux
tessera build --resolve --sizes --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8088
```

Open `http://localhost:8088/` and `http://localhost:8088/introduction/getting-started/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Color mode cycles system, light, and dark.

## Guide styles and sources

The Getting Started article owns the heading spacing, lists and livestream thumbnail crop in a `DocumentScope`. Route styles keep those rules out of the homepage and the placeholder pages. A keyboard-focused article link uses its current text color for the underline.

Tessera reads the guide as an imported Markdown document. Diagnostics point to `src/main/resources/content/getting-started.md` and the source line. Validation stays strict.

## Browser journeys

Open and dismiss the mobile drawer, then expand and collapse the article outline. The summary keeps focus through both changes.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate a plan without starting a browser.

```sh
id=$(tessera --json prepare | jq -er '.data.snapshot.id')
for engine in chromium firefox; do
  tessera --json journey /introduction/getting-started/ --snapshot "$id" --engine "$engine" --plan journeys/guide.json --run
done
```

Use the same publication for a layout check at phone and desktop widths.

```sh
tessera --json inspect /introduction/getting-started/ --snapshot "$id" --press Tab --press Enter --width 390 --width 1440 --selector main --layout
```

## Check the published files

Run `tessera --json build --sizes --output target/site-cli` to inspect the same build from a script. The report in `data.sizes` counts each published file once before HTTP compression. Use `files` to find the largest assets and `htmlBytes` to compare page output across builds. The site total includes every route.
