// The same module runs in the document and boots each dedicated worker.
export function startWorker(name) {
  const data = document.querySelector('script[data-tessera-worker="' + CSS.escape(name) + '"]');
  if (!data) throw new Error("No worker declared for " + name);
  const worker = new Worker(import.meta.url, {type: "module", name});
  const {port1, port2} = new MessageChannel();
  const {promise: ready, resolve, reject} = Promise.withResolvers();
  function release() {
    port1.close();
    worker.removeEventListener("error", startupError);
  }
  function stop(error) {
    release();
    worker.terminate();
    reject(error);
  }
  function startupError(event) {
    event.preventDefault();
    stop(new Error(event.message || "Could not load worker " + name));
  }
  worker.addEventListener("error", startupError);
  port1.onmessage = ({data: error}) => {
    if (error === null) {
      release();
      resolve();
    } else stop(new Error(error));
  };
  try {
    worker.postMessage(data.textContent, [port2]);
  } catch (error) {
    port2.close();
    stop(error);
  }
  return {worker, ready, terminate: () => stop(new DOMException("Terminated", "AbortError"))};
}

if (typeof document === "undefined") {
  self.addEventListener("message", async ({data, ports: [port]}) => {
    const urls = [];
    try {
      const entry = JSON.parse(data);
      await import(typeof entry === "string" ? entry : assemble(entry, urls));
      port.postMessage(null);
    } catch (error) {
      urls.forEach(url => URL.revokeObjectURL(url));
      let reason = "Worker initialization failed";
      try {
        reason = String(error?.message ?? error ?? reason) || reason;
      } catch {
        // A rejected import can throw any value, including one with no string conversion.
      }
      port.postMessage(reason);
    } finally {
      port.close();
    }
  }, {once: true});
}

function assemble(files, urls) {
  for (const [type, content] of files) {
    const parts = Array.isArray(content)
      ? content.map(part => typeof part === "number" ? JSON.stringify(urls[part]) : part)
      : [Uint8Array.fromBase64(content)];
    urls.push(URL.createObjectURL(new Blob(parts, {type})));
  }
  return urls.at(-1);
}
