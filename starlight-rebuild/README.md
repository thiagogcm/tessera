# Starlight rebuild

English reimplementation of [starlight.astro.build](https://starlight.astro.build/) with Tessera.
The splash homepage and Getting Started page share Starlight chrome: header, search, theme
control, language label, sidebar, and on-this-page outline.

This directory is self-contained. It depends on the Tessera snapshot jars from the parent
repository and does not join the Maven reactor, so other rebuilds can sit beside it.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd starlight-rebuild
tessera build --resolve --sizes --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8088
```

Open `http://127.0.0.1:8088/` and `http://127.0.0.1:8088/getting-started/`.

Search uses Tessera’s palette (`Ctrl+K` or `/`). Theme uses a Starlight-style Auto / Light / Dark
select backed by Tessera’s `data-color-scheme` attribute. Package-manager samples use Tessera
content tabs. Navigation is full page loads.

## Stylesheets

The splash is a `DocumentScope`. Its hero, feature grid, logo wall, testimonials and responsive rules are compiled with the home route. The shared stylesheet covers the common page shell. Open Getting Started directly to check the docs without warming the home cache. Resizing across the tablet breakpoint should preserve the sidebar and the content outline.

## Browser journeys

Check the title after dismissing search and the theme after a reload. The system choice follows browser appearance changes.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate a plan without starting a browser.

```sh
id=$(tessera --json prepare | jq -er '.data.snapshot.id')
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

Run `tessera --json build --sizes --output target/site-cli` to inspect the same build from a script. The report in `data.sizes` counts each published file once before HTTP compression. Use `files` to find the largest assets and `htmlBytes` to compare page output across builds. The site total includes every route.
