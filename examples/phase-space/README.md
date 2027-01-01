# Phase Space

Explore the Lorenz, Aizawa, Rössler and Thomas systems in a single offline page. The simulation starts with 8,192 trajectories. Drag the field to rotate it. The wheel zooms. Try Orbit, then Pulse to perturb the ensemble and watch it settle. Change a parameter to alter the future of every trajectory. Reset parameters restores the initial conditions. Capture saves the current field as a PNG.

![Lorenz attractor and its three coordinate traces in the paused application](preview.jpg)

When the field has keyboard focus, use the arrow keys to rotate, + and − to zoom, 0 to reset the camera, Space to pause and the period key to advance one simulation step. Escape leaves focus mode. Reduced motion starts the page paused.

The application is Java and CSS. Tessera owns the canvas renderer, graphics shaders, worker transport, SVG charts, interaction bindings and PNG export. The Java application draws the background through a cached plot layer. The solver, its parameters and the colors live in the example.

## Run

Build the file as described below, then open `target/Phase-Space.html` in a current Chromium or Firefox with WebAssembly GC, JavaScript Promise Integration and dedicated workers enabled. The file embeds the application, workers, font and styles. It runs without a server or a JVM installation.

## Build

Use the Tessera CLI from this checkout, Oracle GraalVM 25.6.5.1 on JAVA_HOME and PATH, and Binaryen with wasm-opt on PATH. The standalone build uses Bash and realpath.

```sh
tessera doctor
./build.sh
```

To install the matching CLI from the repository root, run `./mvnw -Pcli -pl tessera-cli -am package -DskipTests` and add `$PWD/tessera-cli/target/tessera/bin` to PATH before building the example.

The build produces `target/site/` and `target/Phase-Space.html`. Tessera caches each of the two Web Images independently. For a site build and a browser check against the same release, run the following from this directory with the CLI browsers installed.

```sh
tessera --json build --sizes > target/release.json
id=$(jq -r .data.snapshot.id target/release.json)
tessera journey / --plan journey.json --snapshot "$id"
tessera journey / --plan journey.json --snapshot "$id" --engine chromium --run
tessera journey / --plan journey.json --snapshot "$id" --engine firefox --run
tessera --json profile / --snapshot "$id" --engine chromium --ready 'canvas[width]' --duration 10s
tessera --json profile / --snapshot "$id" --engine firefox --ready 'canvas[width]' --duration 10s
```

The journey starts with reduced motion and checks keyboard stepping, a change of system, a pulse and touch-sized layout controls. To measure Chromium throughput with the display cap removed, pass `--uncapped` to the Chromium profile. Inspect `data.metrics.groups` for completed steps and `data.metrics.writesAfterBatch` for canvas updates following worker replies.

## How the data moves

1. `Site` registers a worker module and a live Tessera root. Both the site and the offline page use those registrations.
2. Tessera’s `SimulationClock` drives the model while the canvas is visible. A reset waits for the next complete set of positions and discards replies from previous generations. At normal speed the integrator takes 120 fixed steps per second. The playback rate changes how many steps are requested, leaving the numerical step size of each equation intact. Only one batch can be outstanding. A slow tab can fall behind real time.
3. Each of four dedicated Web Workers runs its own copy of the Java `Engine` Web Image. `NumericWorkers.serve` runs the solver on a virtual thread in each worker. The four workers provide parallel execution. The Web Images share no Java heap.
4. `Swarm` integrates 2,048 particles per worker with the double-precision fourth-order Runge–Kutta solver in `Flow`. Each partition keeps 64 continuous trails and regularly scatters a small fraction of the other particles around them. Pulse applies a raised-cosine force for 32 integration steps. A guard reseeds a particle that escapes the simulation bounds. These choices keep the field visible at extreme parameter settings and make this a visual experiment.
5. Workers append normalized positions to the `positions` column in single precision. The first worker publishes raw measurements in the double-precision `probe` column. Tessera transfers the buffers, joins the results in partition order and recycles their storage on the next request.
6. `ParticlePlot` keeps the positions and a circular trail history. WebGL 2 projects points and trail segments on the GPU. A camera change updates uniforms without uploading geometry. Tessera uses a software canvas when WebGL is unavailable or loses its context. The controls and rolling 12-second SVG chart update at a lower cadence.

The FPS display counts draws with fresh data or a changed view over a running one-second interval. It measures application draws. Browser compositing, display refresh and recording can each have a different rate.

Archivo is distributed under the SIL Open Font License in [LICENSE-archivo.txt](LICENSE-archivo.txt).
