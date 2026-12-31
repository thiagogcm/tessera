# Redux site rebuilt with Tessera

Static rebuild of [redux.js.org](https://redux.js.org/) with Tessera. The homepage and
[Getting Started](https://redux.js.org/introduction/getting-started) are full pages. Shared chrome
matches the live Docusaurus 3.10.2 layout: top nav, library dropdown, search, color mode, docs
sidebar, breadcrumbs, table of contents, and footer.

Other Redux docs routes exist as chrome-complete stubs so sidebar and pager links stay local. Their
body text is not copied from the full docset.

## Build and preview

Use JDK 25, Maven and `jq`. The project is a Java module that requires `dev.nthings.tessera.markdown`, so one `import module` line gives a source file the whole Tessera API. Maven resolves it. From the repository root, install the matching libraries and CLI.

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

## Preview under a path

Set `RECONSTRUCTION_URL` on the build to publish this draft under a project path. Keep application routes and CLI journey arguments relative to the site root. Tessera adds the prefix when it publishes links and serves the snapshot.

```sh
RECONSTRUCTION_URL=https://example.org/demos/redux \
  tessera --json build --resolve --sizes --output target/site-prefix > target/preview.json
id=$(jq -er '.data.snapshot.id' target/preview.json)
tessera serve --snapshot "$id" --port 8088
```

Open `http://localhost:8088/demos/redux/`. To replay the plans on this build, read the ID from `target/preview.json` in the commands below.

## Guide styles and sources

The Getting Started article owns the heading spacing, lists and livestream thumbnail crop in a `DocumentScope`. Route styles keep those rules out of the homepage and the placeholder pages. A keyboard-focused article link uses its current text color for the underline.

Tessera reads the guide as an imported Markdown document. Diagnostics point to `src/main/resources/content/getting-started.md` and the source line. Validation stays strict. The guide resolves relative Markdown links against its source path. Links to headings that exist only on the live site stay external.

## Browser journeys

Dismiss the mobile drawer, then expand and collapse the guide outline. Change the system appearance and press Space on the theme control. Its accessible name must announce the next action and focus must remain on the button. Search for Redux Essentials Tutorial, then press Enter on the indexed result to jump to its heading.

Use the ID in `target/release.json` for both engines. Stop the preview with Ctrl+C or open another terminal in the project directory.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate the plan and snapshot without installing browser tools.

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
