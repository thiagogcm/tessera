# Astro homepage rebuild

Tessera reimplementation of the [astro.build](https://astro.build/) marketing homepage. Inner Astro pages and [docs.astro.build](https://docs.astro.build/) are out of scope; links leave this site.

The live homepage reports Astro v7.5.2. This rebuild copies the visible homepage sections: header, hero, announcement, CTAs, install chip, logo wall, feature sections, themes, agencies, sponsors, and footer.

## Build and preview

Use JDK 25, the Tessera CLI and `jq`. This project uses `build=javac` and the libraries bundled with the CLI. To build the CLI from this repository, run the following from the repository root. With the matching CLI already installed, start at `cd`.

```sh
./mvnw -Pcli -pl tessera-cli -am clean package -DskipTests -DskipITs
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd astro-homepage
mkdir -p target
tessera --json build --sizes --output target/site-cli > target/release.json
id=$(jq -er '.data.snapshot.id' target/release.json)
tessera serve --snapshot "$id" --port 8090
```

Open `http://127.0.0.1:8090/`.

## Preview under a path

Set `RECONSTRUCTION_URL` on the build to publish this draft under a project path. Keep application routes and CLI journey arguments relative to the site root. Tessera adds the prefix when it publishes links and serves the snapshot.

```sh
RECONSTRUCTION_URL=https://example.org/demos/astro \
  tessera --json build --sizes --output target/site-prefix > target/preview.json
id=$(jq -er '.data.snapshot.id' target/preview.json)
tessera serve --snapshot "$id" --port 8090
```

Open `http://localhost:8090/demos/astro/`. To replay the plans on this build, read the ID from `target/preview.json` in the commands below.

## Responsive images

The build derives PNG dimensions, candidate URLs and `srcset` from the images in `src/main/resources/assets`. Generated files are cached under `target/image-cache` outside the published directory. Theme cards use their actual layout width for lazy loading. The `sizes` fallback follows the one, two and three column grid. The original Darkrise WebP stays in its supplied format.

Open a theme category at a 390 px viewport and inspect a preview’s `currentSrc`. A regular display can fetch the 400 px candidate. A higher density display can select a larger file. The decorative background keeps its CSS dimensions and blur while its preload and image reference the same smaller file.

## Browser journeys

Visit the last, first and next ecosystem tabs by keyboard. Verify that the Vue panel is visible and its tab has focus. The theme stays dark when the system appearance changes. Check visible focus on the first feature. Open the commerce gallery at 1× and 2×. Each run brings the first preview into view and waits for it to decode before measuring it.

Use the ID in `target/release.json` for both engines. Stop the preview with Ctrl+C or open another terminal in the project directory.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate the plan and snapshot without installing browser tools.

```sh
id=$(jq -er '.data.snapshot.id' target/release.json)
jq '.density = 1' journeys/gallery.json > target/gallery-1x.json
for engine in chromium firefox; do
  tessera --json journey / --snapshot "$id" --engine "$engine" --plan journeys/ecosystem.json --run
  tessera --json journey / --snapshot "$id" --engine "$engine" --plan target/gallery-1x.json --run
  tessera --json journey / --snapshot "$id" --engine "$engine" --plan journeys/gallery.json --run
done
```

Use the same publication for a layout check at phone and desktop widths.

```sh
tessera --json inspect / --snapshot "$id" --press Tab --press Enter --width 390 --width 1440 --selector main --layout
```

## Check the published files

```sh
jq '.data.sizes | {totalBytes, htmlBytes, largest: (.files | sort_by(.bytes) | reverse | .[:5])}' target/release.json
```

The report counts every file in the release once before HTTP compression. For Java source locations, make a separate inspection build with `tessera --json prepare` and use its snapshot ID.
