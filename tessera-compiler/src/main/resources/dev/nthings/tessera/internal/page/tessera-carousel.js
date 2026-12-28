const reduced = () => matchMedia("(prefers-reduced-motion: reduce)").matches;

const wire = (track) => {
  const id = track.id;
  if (!id) return;
  const escaped = CSS.escape(id);
  const prev = [...document.querySelectorAll(`button[commandfor="${escaped}"][command="--tessera-carousel-prev"]`)];
  const next = [...document.querySelectorAll(`button[commandfor="${escaped}"][command="--tessera-carousel-next"]`)];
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
    const dir = getComputedStyle(track).direction === "rtl" ? -1 : 1;
    const behavior = reduced() ? "auto" : "smooth";
    if (event.command === "--tessera-carousel-prev") {
      track.scrollBy({ left: -step() * dir, behavior });
    } else if (event.command === "--tessera-carousel-next") {
      track.scrollBy({ left: step() * dir, behavior });
    }
  });
  track.addEventListener("scroll", sync, { passive: true });
  new ResizeObserver(sync).observe(track);
  sync();
};

for (const track of document.querySelectorAll("[data-tessera-carousel]")) {
  wire(track);
}
