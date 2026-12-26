// Marks the section being read: the last heading above the upper third of the viewport.
const nav = document.querySelector("[data-follow] nav");
const links = nav ? [...nav.querySelectorAll('a[href^="#"]')] : [];
const headings = links.map((link) =>
  document.getElementById(decodeURIComponent(link.hash.slice(1))),
);
let current = -1;
let queued = false;

function update() {
  queued = false;
  const line = innerHeight / 3;
  let next = headings.findLastIndex((h) => h?.getClientRects().length && h.getBoundingClientRect().top <= line);
  const end = scrollY + innerHeight >= document.documentElement.scrollHeight - 2;
  if (end && scrollY > 0) next = headings.findLastIndex(h => h?.getClientRects().length);
  if (next === current) return;
  links[current]?.removeAttribute('aria-current');
  links[next]?.setAttribute('aria-current', 'location');
  current = next;
  const box = nav.closest('[data-follow]');
  const link = links[next];
  if (box && link && box.scrollHeight > box.clientHeight) {
    const offset = link.getBoundingClientRect().top - box.getBoundingClientRect().top;
    if (offset < 0 || offset + link.offsetHeight > box.clientHeight) {
      box.scrollTop += offset - box.clientHeight / 2;
    }
  }
}

function queue() {
  if (!queued) {
    queued = true;
    requestAnimationFrame(update);
  }
}

// A sidebar is always exposed. Match the disclosure state to the container query so
// assistive technology sees the same open list. Keep the user's narrow-screen choice.
for (const details of document.querySelectorAll("details.index, details.outline")) {
  const summary = details.querySelector("summary");
  let sidebar = false;
  let narrowOpen = details.open;
  function sync() {
    const wide = getComputedStyle(summary).display === "none";
    if (sidebar === wide) return;
    if (wide) narrowOpen = details.open;
    details.open = wide || narrowOpen;
    sidebar = wide;
  }
  sync();
  new ResizeObserver(sync).observe(summary);
  if (details.classList.contains("outline")) {
    details.addEventListener("click", event => {
      if (!sidebar && event.target.closest("a")) details.open = false;
    });
  }
}

if (nav) {
  new ResizeObserver(queue).observe(document.body);
  addEventListener("scroll", queue, { passive: true });
  addEventListener("resize", queue);
  update();
}
