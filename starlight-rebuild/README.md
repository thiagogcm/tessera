# Starlight rebuild

English reimplementation of [starlight.astro.build](https://starlight.astro.build/) with Tessera.
The splash homepage and Getting Started page share Starlight chrome: header, search, theme
control, language label, sidebar, and on-this-page outline.

The splash inlines its icons and partner logos. The publication contains separate files only for images that need their own URLs.

## Build and preview

Use JDK 25, the Tessera CLI and `jq`. This project uses `build=javac` and the libraries bundled with the CLI. To build the CLI from this repository, run the following from the repository root. With the matching CLI already installed, start at `cd`.

```sh
./mvnw -Pcli -pl tessera-cli -am clean package -DskipTests -DskipITs
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd starlight-rebuild
mkdir -p target
tessera --json build --sizes --output target/site-cli > target/release.json
id=$(jq -er '.data.snapshot.id' target/release.json)
tessera serve --snapshot "$id" --port 8088
```

Open `http://127.0.0.1:8088/` and `http://127.0.0.1:8088/getting-started/`.

Search uses Tessera’s palette (`Ctrl+K` or `/`). Theme uses a Starlight-style Auto / Light / Dark
select backed by Tessera’s `data-color-scheme` attribute. Package-manager samples use Tessera
content tabs. Navigation is full page loads.

## Stylesheets

The splash is a `DocumentScope`. Its hero, feature grid, logo wall, testimonials and responsive rules are compiled with the home route. The shared stylesheet covers the common page shell. Open Getting Started directly to check the docs without warming the home cache. Resizing across the tablet breakpoint should preserve the sidebar and the content outline.

## Browser journeys

Dismiss the search dialog with Escape and verify that the title regains focus. The theme plan compares the saved choice across a reload, then checks that system appearance changes update the logo while the selector keeps its value and focus.

Use the ID in `target/release.json` for both engines. Stop the preview with Ctrl+C or open another terminal in the project directory.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate a plan without starting a browser.

```sh
id=$(jq -er '.data.snapshot.id' target/release.json)
for engine in chromium firefox; do
  tessera --json journey /getting-started/ --snapshot "$id" --engine "$engine" --plan journeys/search.json --run
  tessera --json journey /getting-started/ --snapshot "$id" --engine "$engine" --plan journeys/theme.json --run
done
```

Use the same publication for a layout check at phone and desktop widths.

```sh
tessera --json inspect /getting-started/ --snapshot "$id" --press Tab --press Enter --width 390 --width 1440 --selector main --layout
```

## Check the published files

```sh
jq '.data.sizes | {totalBytes, htmlBytes, largest: (.files | sort_by(.bytes) | reverse | .[:5])}' target/release.json
```

The report counts every file in the release once before HTTP compression. For Java source locations, make a separate inspection build with `tessera --json prepare` and use its snapshot ID.
