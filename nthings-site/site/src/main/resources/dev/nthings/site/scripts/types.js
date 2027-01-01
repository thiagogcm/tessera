// Search the published declarations locally. The underlying details and fragment links
// also work without this script. Save disclosure state only for the duration of a search.
const browser = document.querySelector("[data-types]");
const controls = browser.querySelector(".filter");
const input = controls.querySelector("input");
const count = controls.querySelector("[role=status]");
const clear = controls.querySelector("button");
const fold = text => text.toLowerCase();
const groups = [...browser.querySelectorAll("section")].map(section => {
  const pkg = fold(section.querySelector(".from").textContent);
  const rows = [...section.querySelectorAll("details")].map(row => ({
    row,
    type: pkg + " " + fold(row.querySelector("summary").textContent),
    members: [...row.querySelectorAll("li")].map(item => ({
      item, text: fold(item.textContent)
    }))
  }));
  return { section, rows };
});
const total = groups.reduce((sum, group) => sum + group.rows.length, 0);
const original = new Map();

function filter() {
  const query = input.value.trim().toLowerCase();
  const words = query.split(/\s+/);
  let found = 0;
  for (const { section, rows } of groups) {
    const before = found;
    for (const { row, type, members } of rows) {
      const missing = words.filter(word => !type.includes(word));
      let hit = false;
      for (const { item, text } of members) {
        const match = missing.length > 0 && missing.every(word => text.includes(word));
        item.hidden = missing.length > 0 && !match;
        item.classList.toggle("match", match);
        hit ||= match;
      }
      row.hidden = !!query && missing.length > 0 && !hit;
      if (!row.hidden) found++;
      if (query && !original.has(row)) original.set(row, row.open);
      if (original.has(row)) row.open = hit || original.get(row);
    }
    section.hidden = !!query && before === found;
  }
  if (!query) original.clear();
  clear.hidden = !query;
  count.textContent = found ? found + " of " + total + " types" : "No matching types";
}

function reset() {
  input.value = "";
  filter();
}

controls.hidden = false;
filter();
input.addEventListener("input", filter);
clear.addEventListener("click", () => {
  reset();
  input.focus();
});

// Restore the destination before native fragment navigation, including back/forward.
function reveal(hash) {
  if (!hash || !original.size) return;
  const target = document.getElementById(hash.slice(1));
  if (!target || !browser.contains(target)) return;
  reset();
  const row = target.closest("details");
  if (row) row.open = true;
  target.scrollIntoView();
}
document.addEventListener("click", event => {
  const link = event.target.closest('a[href^="#"]');
  if (link && !event.defaultPrevented && !event.ctrlKey && !event.metaKey && !event.shiftKey) {
    reveal(link.hash);
  }
});
addEventListener("hashchange", () => reveal(location.hash));
