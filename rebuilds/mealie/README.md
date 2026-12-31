# Mealie documentation rebuild

Static Tessera copy of [mealie.io](https://mealie.io/) (Zensical 0.1.6): the marketing homepage, the introduction docs page, and the shared chrome.

This directory is not a parent Maven module, so it stays isolated from other site rebuilds.

## Build and preview

Use JDK 25, Maven and `jq`. The project uses Maven to resolve Tessera Markdown. From the repository root, install the matching libraries and CLI.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests -DskipITs
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd rebuilds/mealie
mkdir -p target
tessera --json build --resolve --sizes --output target/site-cli > target/release.json
id=$(jq -er '.data.snapshot.id' target/release.json)
tessera serve --snapshot "$id" --port 8090
```

Open `http://127.0.0.1:8090/` and `http://127.0.0.1:8090/documentation/getting-started/introduction/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Other documentation URLs open the live Mealie site.

## Preview under a path

Set `RECONSTRUCTION_URL` on the build to publish this draft under a project path. Keep application routes and CLI journey arguments relative to the site root. Tessera adds the prefix when it publishes links and serves the snapshot.

```sh
RECONSTRUCTION_URL=https://example.org/demos/mealie \
  tessera --json build --resolve --sizes --output target/site-prefix > target/preview.json
id=$(jq -er '.data.snapshot.id' target/preview.json)
tessera serve --snapshot "$id" --port 8090
```

Open `http://localhost:8090/demos/mealie/`. To replay the plans on this build, read the ID from `target/preview.json` in the commands below.

## Type and content

The two Roboto weights used above the fold preload their Latin WOFF2 files. Other weights and Roboto Mono load on demand. Separate Unicode ranges let the original fonts cover additional scripts. Emoji in the introduction can go straight to the system font. The [font license](src/main/resources/fonts/OFL.txt) covers the originals and their subsets.

The subsets are checked in. To regenerate them after replacing the TrueType sources, run this in `src/main/resources/fonts` with FontTools and Brotli installed.

```sh
for face in roboto-*.ttf
do
  pyftsubset "$face" --flavor=woff2 --unicodes='U+0000-00FF,U+2000-25FF' --layout-features='*' --output-file="${face%.ttf}-latin.woff2"
done
```

Keep the Unicode ranges in `MealieSite` in sync with the fonts’ character maps. The shell has a shared stylesheet. The introduction scopes its prose rules to the Markdown article, and each route loads only its own extra styles. Markdown diagnostics identify the imported introduction and retain its original file and line.

## Browser journeys

Dismiss the navigation drawer and change the theme by keyboard. At 568 × 260 follow the last outline link. The popover must close and the Contributing heading must be in the viewport with a visible focus indicator.

Use the ID in `target/release.json` for both engines. Stop the preview with Ctrl+C or open another terminal in the project directory.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate the plan and snapshot without installing browser tools.

```sh
id=$(jq -er '.data.snapshot.id' target/release.json)
for engine in chromium firefox; do
  tessera --json journey /documentation/getting-started/introduction/ --snapshot "$id" --engine "$engine" --plan journeys/navigation.json --run
  tessera --json journey /documentation/getting-started/introduction/ --snapshot "$id" --engine "$engine" --plan journeys/outline.json --run
done
```

Use the same publication for a layout check at phone and desktop widths.

```sh
tessera --json inspect /documentation/getting-started/introduction/ --snapshot "$id" --press Tab --press Enter --width 390 --width 1440 --selector main --layout
```

## Check the published files

```sh
jq '.data.sizes | {totalBytes, htmlBytes, largest: (.files | sort_by(.bytes) | reverse | .[:5])}' target/release.json
```

The report counts every file in the release once before HTTP compression. For Java source locations, make a separate inspection build with `tessera --json prepare` and use its snapshot ID.
