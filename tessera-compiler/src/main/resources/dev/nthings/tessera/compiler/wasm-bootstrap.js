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

// Reads `response` whole, reporting the share of `size` bytes read so far.
async function readImage(response, size, progress) {
  const bytes = new Uint8Array(size);
  let read = 0;
  for await (const chunk of response.body) {
    if (read + chunk.length > size) throw new Error("The image is larger than expected.");
    bytes.set(chunk, read);
    read += chunk.length;
    progress(read / size);
  }
  if (read !== size) throw new Error("The image is incomplete.");
  return bytes.buffer;
}

async function verify(bytes, integrity) {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-384", bytes));
  if (`sha384-${digest.toBase64()}` !== integrity) throw new Error("Integrity check failed.");
}

async function loadImage(url, integrity, size, progress) {
  try {
    requireIntegrity(integrity);
    const source = await locate(url);
    try {
      // A response with integrity metadata arrives only when it is complete, so progress needs the
      // check done here. The browser has no digests outside a secure context.
      const streamed = Boolean(globalThis.crypto?.subtle);
      const response = await fetch(source.url, {
        mode: "same-origin", ...(streamed ? {} : { integrity })
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      if (response.headers.get("Content-Type")?.split(";")[0] !== "application/wasm") {
        throw new Error("Expected application/wasm.");
      }
      if (!streamed) return await response.arrayBuffer();
      const bytes = await readImage(response, size, progress);
      await verify(bytes, integrity);
      return bytes;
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

// Resolves when one of `hosts` is due to start, as its `data-tessera-activation` says.
function activation(hosts) {
  return Promise.any(hosts.map(host => new Promise(resolve => {
    switch (host.dataset.tesseraActivation) {
      case "visible": {
        const observer = new IntersectionObserver(entries => {
          if (!entries.some(entry => entry.isIntersecting)) return;
          observer.disconnect();
          resolve();
        }, { rootMargin: "50%" });
        observer.observe(host);
        break;
      }
      case "press": {
        const press = event => {
          if (!event.target.closest("button")) return;
          host.removeEventListener("click", press);
          resolve();
        };
        host.addEventListener("click", press);
        break;
      }
      default:
        resolve();
    }
  })));
}

function loading(hosts, share) {
  for (const host of hosts) {
    host.dataset.tesseraLoading = "";
    host.style.setProperty("--tessera-progress", `${share * 100}%`);
  }
}

function loaded(hosts) {
  for (const host of hosts) {
    delete host.dataset.tesseraLoading;
    host.style.removeProperty("--tessera-progress");
  }
}

// Only launcher execution is serialized; images download in parallel.
let launchers = Promise.resolve();

async function startEntry(group) {
  try {
    const {
      tesseraEntry, tesseraIntegrity, tesseraImage, tesseraImageIntegrity, tesseraImageSize
    } = group[0].dataset;
    loading(group, 0);
    const image = loadImage(tesseraImage, tesseraImageIntegrity, Number(tesseraImageSize),
      share => loading(group, share));
    image.catch(() => {});
    const launcher = launchers.then(() => loadLauncher(tesseraEntry, tesseraIntegrity));
    launchers = launcher.catch(() => {});
    await runEntry(await launcher, group, image);
  } catch (error) {
    report(group.filter(host => !host.hasAttribute("data-tessera-root")), error);
  } finally {
    loaded(group);
  }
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
  try {
    const probe = await WebAssembly.instantiate(capabilities);
    probe.instance.exports.check();
  } catch (error) {
    report(hosts, error);
    return;
  }

  await Promise.all([...entries.values()].map(async group => {
    await activation(group);
    await startEntry(group);
  }));
}

start();
