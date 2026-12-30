// Each job receives a mode followed by a snapshot of the measurements in milliseconds.
let mode;
self.onmessage = ({data}) => {
  if (typeof data === "string") {
    mode = data;
    return;
  }
  if (!mode || !(data instanceof ArrayBuffer)) throw new Error("Missing sample or mode");
  const sample = new Uint8Array(data);
  const mean = sample.reduce((sum, x) => sum + x, 0) / sample.length;
  const histogram = new Float64Array(256);
  let count = 0;

  function percentile(fraction) {
    let total = 0;
    for (let ms = 0; ms < histogram.length; ms++) {
      total += histogram[ms];
      if (total >= count * fraction) return ms;
    }
  }

  // Draw with replacement. Keep one count per rounded mean instead of retaining every draw.
  function estimate() {
    for (let draw = 0; draw < 4096; draw++) {
      let total = 0;
      for (let i = 0; i < sample.length; i++)
        total += sample[Math.floor(Math.random() * sample.length)];
      histogram[Math.round(total / sample.length)]++;
    }
    count += 4096;
    postMessage(`Mean ${mean.toFixed(1)} ms · ${count} resamples`);
    const bounds = new Uint8Array([percentile(0.025), percentile(0.975)]);
    postMessage(bounds, [bounds.buffer]);
    if (mode === "continuous") setTimeout(estimate, 100);
  }

  estimate();
};
