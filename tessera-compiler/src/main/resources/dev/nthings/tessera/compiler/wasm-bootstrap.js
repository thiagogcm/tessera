// Executes struct allocation, try_table/throw and call_ref in a small capability probe.
// The bytes encode this module:
//
// (module
//   (type $record (struct (field i32)))
//   (type $callback (func (result i32)))
//   (tag $failure)
//   (func $callback (type $callback) (i32.const 1))
//   (elem declare func $callback)
//   (func (export "check") (result i32)
//     (drop (struct.new $record (i32.const 0)))
//     (block $caught
//       (try_table (catch $failure $caught)
//         (throw $failure)))
//     (call_ref $callback (ref.func $callback))))
const capabilities = new Uint8Array([
  0, 97, 115, 109, 1, 0, 0, 0, 1, 12, 3, 96, 0, 1, 127, 96, 0, 0, 95, 1, 127, 0,
  3, 3, 2, 0, 0, 13, 3, 1, 0, 1, 7, 9, 1, 5, 99, 104, 101, 99, 107, 0, 1, 9, 5,
  1, 3, 0, 1, 0, 10, 32, 2, 4, 0, 65, 1, 11, 25, 0, 65, 0, 251, 0, 2, 26, 2, 64,
  31, 64, 1, 0, 0, 0, 8, 0, 11, 0, 11, 210, 0, 20, 0, 11
]);

function requireIntegrity(integrity) {
  if (!/^sha384-[A-Za-z0-9+/]{64}$/.test(integrity ?? "")) {
    throw new Error("Missing or invalid SHA-384 integrity.");
  }
}

// Where the resource at `url` loads from: the block an inline page embeds it in, decompressed into a
// blob, or the published file itself. Either way the caller checks its integrity.
async function locate(url) {
  const block = document.querySelector(`[data-tessera-embedded="${CSS.escape(url)}"]`);
  if (!block) return { url, release() {} };
  const compressed = new Blob([Uint8Array.fromBase64(block.textContent)]);
  const stream = compressed.stream().pipeThrough(new DecompressionStream("gzip"));
  const headers = { "Content-Type": block.dataset.tesseraType };
  const blob = URL.createObjectURL(await new Response(stream, { headers }).blob());
  return { url: blob, release: () => URL.revokeObjectURL(blob) };
}

// One script execution per entry, with the VM captured before the next launcher runs.
async function loadLauncher(url, integrity) {
  requireIntegrity(integrity);
  const source = await locate(url);
  const previous = globalThis.GraalVM;
  globalThis.GraalVM = undefined;
  try {
    await new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = source.url;
      script.integrity = integrity;
      script.crossOrigin = "anonymous";
      script.onload = resolve;
      script.onerror = () => reject(new Error(
        `Unable to load or verify the Java launcher at ${url}.`
      ));
      document.head.append(script);
    });
    const vm = globalThis.GraalVM;
    if (typeof vm?.run !== "function" || typeof vm.Config !== "function") {
      throw new Error(`Invalid Java launcher at ${url}.`);
    }
    return vm;
  } finally {
    globalThis.GraalVM = previous;
    source.release();
  }
}

async function loadImage(url, integrity) {
  try {
    requireIntegrity(integrity);
    const source = await locate(url);
    try {
      const response = await fetch(source.url, { integrity, mode: "same-origin" });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      if (response.headers.get("Content-Type")?.split(";")[0] !== "application/wasm") {
        throw new Error("Expected application/wasm.");
      }
      return await response.arrayBuffer();
    } finally {
      source.release();
    }
  } catch (error) {
    throw new Error(`Unable to load or verify the WebAssembly image at ${url}. ${error.message}`, { cause: error });
  }
}

function report(hosts, error) {
  console.error(error);
  for (const host of hosts) {
    const status = document.createElement("p");
    status.setAttribute("role", "status");
    status.setAttribute("data-tessera-load-error", "");
    status.textContent = `Unable to start the Java browser application. ${error.message}`;
    host.append(status);
  }
}

async function runEntry(vm, group, image) {
  const config = new vm.Config();
  config.tesseraWasmBytes = await image;
  await vm.run(group.map(host => `${host.id}=${host.dataset.tesseraView}`), config);
}

async function start() {
  const hosts = [...document.querySelectorAll("[data-tessera-bundle]")];
  if (typeof WebAssembly === "undefined" || !WebAssembly.validate(capabilities)) {
    report(hosts, new Error("This application requires WebAssembly GC, exception handling and typed function references."));
    return;
  }

  const entries = Map.groupBy(hosts, ({ dataset }) => JSON.stringify([
    dataset.tesseraEntry, dataset.tesseraIntegrity, dataset.tesseraImage, dataset.tesseraImageIntegrity
  ]));
  // Every entry's image downloads while the probe runs and launchers load; only launcher
  // execution is serialized. A failed download is reported when its entry awaits it.
  const loads = [...entries.values()].map(group => {
    const { tesseraImage, tesseraImageIntegrity } = group[0].dataset;
    const image = loadImage(tesseraImage, tesseraImageIntegrity);
    image.catch(() => {});
    return { group, image };
  });
  try {
    const probe = await WebAssembly.instantiate(capabilities);
    probe.instance.exports.check();
  } catch (error) {
    report(hosts, error);
    return;
  }

  const outcomes = [];
  for (const { group, image } of loads) {
    try {
      const { tesseraEntry, tesseraIntegrity } = group[0].dataset;
      const vm = await loadLauncher(tesseraEntry, tesseraIntegrity);
      outcomes.push(runEntry(vm, group, image).catch(error =>
        report(group.filter(host => !host.hasAttribute("data-tessera-root")), error)
      ));
    } catch (error) {
      report(group, error);
    }
  }
  await Promise.all(outcomes);
}

start();
