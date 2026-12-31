const PREVIOUS = "--tessera-carousel-prev";
const NEXT = "--tessera-carousel-next";

const wire = (track) => {
  const buttons = (command) =>
    document.querySelectorAll(`button[commandfor="${CSS.escape(track.id)}"][command="${command}"]`);
  const prev = buttons(PREVIOUS);
  const next = buttons(NEXT);
  const step = () => {
    const first = track.querySelector(":scope > .carousel-item");
    if (!first) return track.clientWidth * 0.8;
    const gap = parseFloat(getComputedStyle(track).columnGap) || 0;
    return first.getBoundingClientRect().width + gap;
  };
  const sync = () => {
    const max = Math.max(0, track.scrollWidth - track.clientWidth);
    const offset = Math.abs(track.scrollLeft);
    for (const b of prev) b.disabled = offset <= 1;
    for (const b of next) b.disabled = offset >= max - 1;
  };
  track.addEventListener("command", (event) => {
    if (event.command !== PREVIOUS && event.command !== NEXT) return;
    // The left edge is where a left-to-right track starts and a right-to-left one ends.
    const rtl = getComputedStyle(track).direction === "rtl";
    const left = (event.command === PREVIOUS) !== rtl;
    // The track's own scroll-behavior decides whether this is smooth.
    track.scrollBy({ left: left ? -step() : step() });
  });
  track.addEventListener("scroll", sync, { passive: true });
  new ResizeObserver(sync).observe(track);
  sync();
};

for (const track of document.querySelectorAll("[data-tessera-carousel]")) {
  wire(track);
}
