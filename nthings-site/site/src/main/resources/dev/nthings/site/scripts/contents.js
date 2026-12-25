// Marks the section being read: the last heading above the upper third of the viewport.
const nav = document.querySelector('[data-scope^="contents"]');
const links = nav ? [...nav.querySelectorAll('a[href^="#"]')] : [];
const headings = links.map((link) =>
  document.getElementById(decodeURIComponent(link.hash.slice(1))),
);
let current = -1;
let queued = false;

function update() {
  queued = false;
  const line = innerHeight / 3;
  let next = headings.findLastIndex((h) => h && h.getBoundingClientRect().top <= line);
  const end = scrollY + innerHeight >= document.documentElement.scrollHeight - 2;
  if (end && scrollY > 0) next = headings.length - 1;
  if (next === current) return;
  links[current]?.removeAttribute('aria-current');
  links[next]?.setAttribute('aria-current', 'location');
  current = next;
  const box = nav.closest('[data-follow]');
  const link = links[next];
  if (box && link && box.scrollHeight > box.clientHeight) {
    box.scrollTop = link.offsetTop - box.clientHeight / 2;
  }
}

function queue() {
  if (!queued) {
    queued = true;
    requestAnimationFrame(update);
  }
}

addEventListener('scroll', queue, { passive: true });
addEventListener('resize', queue);
update();
