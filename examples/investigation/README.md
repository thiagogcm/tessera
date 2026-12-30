# Investigate checkout latency

Open `src/main/java/example/Checkout.java`. The chart starts with seven sample values in HTML. Pressing **Load latest readings** starts the browser entry and requests `readings.txt`. A failed request leaves the chart visible and offers a keyboard retry.

## Run the investigation

Use the installed Tessera CLI with Oracle GraalVM for JDK 25, its Web Image tool and Binaryen’s `wasm-opt` on PATH. Run the following from this directory. Building executes your Java code. Install a browser with `tessera browsers install chromium` if needed.

```sh
tessera doctor
tessera --json build --sources --sizes
```

Read `data.snapshot.id` from the response. Use that ID in place of `ID` below. Review `journey.json` before running it. The first command validates the plan. The second runs it against the same publication.

```sh
tessera --json journey / --snapshot ID --plan journey.json
tessera --json journey / --snapshot ID --plan journey.json --run
```

The plan forces a 503 for `checkout.readings`, verifies that focus reaches **Retry**, then presses Enter. Look for both attempts in `data.network`. The final measurements in `data.steps` identify the Java view and chart. Add `--engine firefox` to repeat in Firefox.

## Change the chart

Replace `chart.line(` with `chart.step(` in `Checkout.java`. Build again with `--sources --sizes`. The entry decision in `images` should report a rebuild. Replay the same plan with the new ID and inspect the chart’s Java origin. Change only the numbers in `readings.txt` to reuse the compiled pair. Use seven whole milliseconds from 0 to 160.

`tessera serve --snapshot ID` previews that build. Run `tessera build --sizes` for release output without Java locations. Generated files live under `target/`.
