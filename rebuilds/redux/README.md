# Redux site rebuilt with Tessera

Static rebuild of [redux.js.org](https://redux.js.org/) with Tessera. The homepage and
[Getting Started](https://redux.js.org/introduction/getting-started) are full pages. Shared chrome
matches the live Docusaurus 3.10.2 layout: top nav, library dropdown, search, color mode, docs
sidebar, breadcrumbs, table of contents, and footer.

Other Redux docs routes exist as chrome-complete stubs so sidebar and pager links stay local. Their
body text is not copied from the full docset.

## Build and preview

Use JDK 25, Maven and `jq`. The project uses Maven to resolve Tessera Markdown. From the repository root, install the matching libraries and CLI.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests -DskipITs
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd rebuilds/redux
mkdir -p target
tessera --json build --resolve --sizes --output target/site-cli > target/release.json
id=$(jq -er '.data.snapshot.id' target/release.json)
tessera serve --snapshot "$id" --port 8088
```

Open `http://localhost:8088/` and `http://localhost:8088/introduction/getting-started/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Color mode cycles system, light, and dark.

## Guide styles and sources

The Getting Started article owns the heading spacing, lists and livestream thumbnail crop in a `DocumentScope`. Route styles keep those rules out of the homepage and the placeholder pages. A keyboard-focused article link uses its current text color for the underline.

Tessera reads the guide as an imported Markdown document. Diagnostics point to `src/main/resources/content/getting-started.md` and the source line. Validation stays strict.

## Browser journeys

Dismiss the mobile drawer, then expand and collapse the guide outline. Change the system appearance and press Space on the theme control. Its accessible name must announce the next action and focus must remain on the button.

Use the ID in `target/release.json` for both engines. Stop the preview with Ctrl+C or open another terminal in the project directory.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate a plan without starting a browser.

```sh
id=$(jq -er '.data.snapshot.id' target/release.json)
for engine in chromium firefox; do
  tessera --json journey /introduction/getting-started/ --snapshot "$id" --engine "$engine" --plan journeys/guide.json --run
done
```

Use the same publication for a layout check at phone and desktop widths.

```sh
tessera --json inspect /introduction/getting-started/ --snapshot "$id" --press Tab --press Enter --width 390 --width 1440 --selector main --layout
```

## Check the published files

```sh
jq '.data.sizes | {totalBytes, htmlBytes, largest: (.files | sort_by(.bytes) | reverse | .[:5])}' target/release.json
```

The report counts every file in the release once before HTTP compression. For Java source locations, make a separate inspection build with `tessera --json prepare` and use its snapshot ID.
