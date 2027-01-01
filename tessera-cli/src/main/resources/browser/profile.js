// Installed by Playwright before the document runs. Count submissions to
// connected canvases, never read pixels or retain the contents of messages.
(() => {
  if (window !== window.top) return;

  const opportunity = requestAnimationFrame.bind(window);
  const callbacks = [];
  const writes = [];
  const animation = [];
  const fresh = [];
  const groups = new Map();
  const workers = [];
  let deadline = 0;
  let wrote = false;
  let newData = false;
  let wroteFresh = false;

  function frame(time) {
    if (performance.now() >= deadline) return;
    animation.push(time);
    wrote = false;
    wroteFresh = false;
    opportunity(frame);
  }

  // Track callback cost separately from frame cadence. A callback may do
  // nothing, and many callbacks can run during one rendering opportunity.
  window.requestAnimationFrame = function (fn) {
    if (typeof fn !== "function") return opportunity(fn);
    return opportunity(time => {
      const start = performance.now();
      try {
        fn.call(window, time);
      } finally {
        if (start < deadline) callbacks.push(performance.now() - start);
      }
    });
  };

  function observe(context, methods) {
    if (!context) return;
    for (const method of methods) {
      const draw = context.prototype[method];
      if (!draw) continue;
      context.prototype[method] = function (...args) {
        const result = draw.apply(this, args);
        if ((!wrote || newData) && deadline && this.canvas?.isConnected) {
          const now = performance.now();
          if (now < deadline) {
            if (!wrote) writes.push(now);
            // A background may have been drawn before worker data arrived.
            if (newData && !wroteFresh) fresh.push(now);
            wrote = true;
            wroteFresh ||= newData;
            newData = false;
          }
        }
        return result;
      };
    }
  }
  observe(window.CanvasRenderingContext2D, [
    "drawImage", "fillRect", "strokeRect", "clearRect", "fill", "stroke",
    "fillText", "strokeText", "putImageData"
  ]);
  observe(window.ImageBitmapRenderingContext, ["transferFromImageBitmap"]);
  for (const gl of [window.WebGLRenderingContext, window.WebGL2RenderingContext]) {
    observe(gl, ["clear", "drawArrays", "drawElements", "drawArraysInstanced",
      "drawElementsInstanced", "drawRangeElements", "blitFramebuffer"]);
  }

  function numeric(data) {
    return data?.tessera === "numeric" &&
      Number.isSafeInteger(data.group) && Number.isSafeInteger(data.batch) &&
      Number.isSafeInteger(data.index) && Number.isSafeInteger(data.partitions) &&
      Number.isSafeInteger(data.steps) && data.steps >= 0 &&
      data.index >= 0 && data.index < data.partitions;
  }

  function sent(lane, data, now) {
    lane.sent++;
    if (!numeric(data)) return;
    const {group, batch, index, partitions, steps} = data;
    if (!groups.has(group)) {
      groups.set(group, {group, partitions, pending: new Map(), steps: 0, times: [], latency: []});
    }
    const pending = groups.get(group).pending;
    if (!pending.has(batch)) {
      pending.set(batch, {start: now, steps, lanes: new Map(), received: 0});
    }
    pending.get(batch).lanes.set(index, {lane, now});
  }

  function received(lane, data, now) {
    lane.received++;
    if (!numeric(data)) return;
    const group = groups.get(data.group);
    const batch = group?.pending.get(data.batch);
    const request = batch?.lanes.get(data.index);
    if (request?.lane !== lane || batch.steps !== data.steps || group.partitions !== data.partitions) return;
    batch.lanes.delete(data.index);
    const elapsed = now - request.now;
    lane.latency.push(elapsed);
    if (Number.isFinite(data.elapsedMs) && data.elapsedMs >= 0) {
      lane.compute.push(data.elapsedMs);
      lane.overhead.push(Math.max(0, elapsed - data.elapsedMs));
    }
    for (const field of Object.values(data.fields ?? {})) {
      if (ArrayBuffer.isView(field)) lane.bytes += field.byteLength;
    }
    if (++batch.received === group.partitions) {
      group.pending.delete(data.batch);
      group.steps += data.steps;
      group.times.push(now);
      group.latency.push(now - batch.start);
      newData = true;
    }
  }

  // Count all dedicated worker traffic, but pair requests only for a
  // protocol with explicit correlation IDs. Arbitrary messages need not
  // have replies, and messages may arrive out of order.
  if (window.Worker) {
    const lanes = new WeakMap();
    const post = Worker.prototype.postMessage;
    Worker.prototype.postMessage = function (...args) {
      const now = performance.now();
      const result = post.apply(this, args);
      if (now < deadline && lanes.has(this)) sent(lanes.get(this), args[0], now);
      return result;
    };
    window.Worker = new Proxy(Worker, {
      construct(target, args, type) {
        const worker = Reflect.construct(target, args, type);
        const lane = {id: workers.length, sent: 0, received: 0, bytes: 0, latency: [], compute: [], overhead: []};
        workers.push(lane);
        lanes.set(worker, lane);
        worker.addEventListener("message", event => {
          const now = performance.now();
          if (now < deadline) received(lane, event.data, now);
        });
        return worker;
      }
    });
  }

  const round = value => Math.round(value * 1000) / 1000;
  function summary(values) {
    const count = values.length;
    if (!count) return null;
    values.sort((a, b) => a - b);
    const median = (values[Math.floor((count - 1) / 2)] + values[Math.floor(count / 2)]) / 2;
    return {count, median: round(median), p95: round(values[Math.ceil(count * .95) - 1]), max: round(values[count - 1])};
  }

  // Stop accepting observations at the deadline, even if tasks delay
  // delivery of the timer which collects the report.
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
  window[Symbol.for("tessera.profile")] = async (warmup, duration) => {
    await wait(warmup);
    deadline = performance.now() + duration;
    opportunity(frame);
    while (performance.now() < deadline) await wait(deadline - performance.now());
    deadline = 0;
    const rate = count => round(count * 1000 / duration);
    const series = times => ({
      count: times.length,
      perSecond: rate(times.length),
      intervalsMs: summary(times.slice(1).map((time, i) => time - times[i]))
    });
    return {
      animation: series(animation),
      canvasWrites: series(writes),
      writesAfterBatch: series(fresh),
      callbackMs: summary(callbacks),
      workers: workers.map(lane => ({
        id: lane.id, sent: lane.sent, received: lane.received, outputBytes: lane.bytes,
        roundTripMs: summary(lane.latency), computeMs: summary(lane.compute), overheadMs: summary(lane.overhead)
      })),
      groups: Array.from(groups.values(), group => ({
        id: group.group, partitions: group.partitions, steps: group.steps, stepsPerSecond: rate(group.steps),
        batches: series(group.times), completionMs: summary(group.latency)
      }))
    };
  };
})();
