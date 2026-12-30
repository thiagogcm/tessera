// The inspector sends one reconstructed protobuf request. Only its gzip length comes back.
self.onmessage = async ({data}) => {
  try {
    const body = new Blob([data]).stream().pipeThrough(new CompressionStream("gzip"));
    const compressed = await new Response(body).blob();
    postMessage(String(compressed.size));
  } catch {
    postMessage("unavailable");
  }
};
