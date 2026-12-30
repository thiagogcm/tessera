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

class InvalidResource extends Error {}

function requireIntegrity(integrity) {
  if (!/^sha384-[A-Za-z0-9+/]{64}$/.test(integrity ?? "")) {
    throw new InvalidResource("Missing or invalid SHA-384 integrity.");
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

// One script execution per attempt, with the VM captured before the next launcher runs.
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
      script.addEventListener("error", () => script.remove());
      document.head.append(script);
    });
    const vm = globalThis.GraalVM;
    if (typeof vm?.run !== "function" || typeof vm.Config !== "function") {
      throw new InvalidResource(`Invalid Java launcher at ${url}.`);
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
    if (read + chunk.length > size) throw new InvalidResource("The image is larger than expected.");
    bytes.set(chunk, read);
    read += chunk.length;
    progress(read / size);
  }
  if (read !== size) throw new Error("The image is incomplete.");
  return bytes.buffer;
}

async function verify(bytes, integrity) {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-384", bytes));
  if (`sha384-${digest.toBase64()}` !== integrity) throw new InvalidResource("Integrity check failed.");
}

async function loadImage(url, integrity, size, signal, progress) {
  try {
    requireIntegrity(integrity);
    const source = await locate(url);
    try {
      // A response with integrity metadata arrives only when it is complete, so progress needs the
      // check done here. The browser has no digests outside a secure context.
      const streamed = Boolean(globalThis.crypto?.subtle);
      const response = await fetch(source.url, {
        mode: "same-origin", signal, ...(streamed ? {} : { integrity })
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      if (response.headers.get("Content-Type")?.split(";")[0] !== "application/wasm") {
        throw new InvalidResource("Expected application/wasm.");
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

// Arm only dedicated start buttons. All hosts in an entry share the first trigger.
function activation(hosts) {
  if (hosts.some(host => !host.dataset.tesseraActivation)) return Promise.resolve();
  return new Promise(resolve => {
    const listeners = new AbortController();
    const observer = new IntersectionObserver(entries => {
      if (entries.some(entry => entry.isIntersecting)) activate();
    }, { rootMargin: "50%" });
    function activate() {
      observer.disconnect();
      listeners.abort();
      resolve();
    }
    for (const host of hosts) {
      if (host.dataset.tesseraActivation === "visible") {
        observer.observe(host);
      } else {
        for (const button of triggers(host)) {
          button.addEventListener("click", activate, { signal: listeners.signal });
          button.disabled = false;
        }
      }
    }
  });
}

function triggers(host) {
  return host.querySelectorAll("button[data-tessera-start]");
}

// A failed attempt owns its recovery buttons. Pressing any one retires them all before retry.
function report(hosts, message, retryable) {
  const notices = [];
  const actions = new AbortController();
  for (const host of hosts) {
    const status = document.createElement("p");
    status.setAttribute("role", "status");
    status.dataset.tesseraLoadError = "";
    status.textContent = message;
    const focused = document.activeElement;
    const trigger = host.contains(focused) && focused.matches("[data-tessera-start]") ? focused : null;
    for (const button of triggers(host)) button.disabled = true;
    host.append(status);
    notices.push(status);
    if (!retryable) continue;
    const retry = document.createElement("button");
    retry.type = "button";
    retry.textContent = "Retry";
    retry.addEventListener("click", () => {
      actions.abort();
      const start = trigger ?? host.querySelector("button[data-tessera-start]");
      if (start && document.activeElement === retry) {
        start.disabled = false;
        start.focus({ preventScroll: true });
      }
      for (const notice of notices) notice.remove();
      startEntry(hosts);
    }, { signal: actions.signal });
    status.append(" ", retry);
    if (trigger) retry.focus({ preventScroll: true });
  }
}

// Only launcher execution is serialized. Each attempt has its own download and progress lifetime.
let launchers = Promise.resolve();

async function startEntry(group) {
  const attempt = new AbortController();
  const { signal } = attempt;
  const progress = share => {
    if (signal.aborted) return;
    for (const host of group) host.style.setProperty("--tessera-progress", `${share * 100}%`);
  };
  for (const host of group) {
    host.dataset.tesseraLoading = "";
    // Keep the activating button focused so a matching live control inherits focus on commit.
    for (const button of triggers(host)) button.setAttribute("aria-disabled", "true");
  }
  let message = "The application could not load.";
  let retryable = true;
  try {
    const {
      tesseraEntry, tesseraIntegrity, tesseraImage, tesseraImageIntegrity, tesseraImageSize
    } = group[0].dataset;
    const image = loadImage(tesseraImage, tesseraImageIntegrity, Number(tesseraImageSize),
      signal, progress);
    const launcher = launchers.then(() => {
      signal.throwIfAborted();
      return loadLauncher(tesseraEntry, tesseraIntegrity);
    });
    launchers = launcher.catch(() => {});
    const [vm, bytes] = await Promise.all([launcher, image]);
    message = "The application could not start.";
    const config = new vm.Config();
    config.tesseraWasmBytes = bytes;
    await vm.run(group.map(host => `${host.id}=${host.dataset.tesseraView}`), config);
  } catch (error) {
    console.error(error);
    if (error instanceof InvalidResource || error?.cause instanceof InvalidResource) {
      message = "The application could not be verified.";
      retryable = false;
    }
  } finally {
    attempt.abort();
    for (const host of group) {
      delete host.dataset.tesseraLoading;
      host.style.removeProperty("--tessera-progress");
    }
  }
  // BrowserEntry reports individual failures and continues mounting the other hosts.
  const failed = group.filter(host => host.isConnected && !host.hasAttribute("data-tessera-root"));
  if (failed.length) report(failed, message, retryable);
}

async function start() {
  const hosts = [...document.querySelectorAll("[data-tessera-bundle]")];
  try {
    if (typeof WebAssembly === "undefined" || !WebAssembly.validate(capabilities)) {
      throw new Error("This application requires WebAssembly GC, exception handling and typed function references.");
    }
    const probe = await WebAssembly.instantiate(capabilities);
    probe.instance.exports.check();
  } catch (error) {
    console.error(error);
    report(hosts, "This browser cannot run the application.", false);
    return;
  }

  const entries = Map.groupBy(hosts, ({ dataset }) => JSON.stringify([
    dataset.tesseraEntry, dataset.tesseraIntegrity, dataset.tesseraImage, dataset.tesseraImageIntegrity
  ]));
  await Promise.all([...entries.values()].map(async group => {
    await activation(group);
    await startEntry(group);
  }));
}

start();
