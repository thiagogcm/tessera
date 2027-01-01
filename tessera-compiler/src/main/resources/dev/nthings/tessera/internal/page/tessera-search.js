const normalize = (text) => text.normalize("NFKD").replace(/\p{M}/gu, "").toLowerCase();

// Keep matching independent of rendering. The page's metadata is shared by its sections.
function indexPage(page) {
  const url = new URL(page.url, location.origin);
  if (url.origin !== location.origin || !["http:", "https:"].includes(url.protocol)) return [];
  const keywords = normalize([...page.keywords, page.category ?? ""].join(" "));
  const description = normalize(page.description ?? "");
  const pageTitle = normalize(page.title);
  function entry(title, text, id) {
    const href = id ? url.href + "#" + encodeURIComponent(id) : url.href;
    return {
      href, title, text, description: page.description, category: page.category,
      parent: id ? page.title : "", pageTitle,
      fields: [normalize(title), keywords, description, normalize(text)],
    };
  }
  return [
    entry(page.title, page.text),
    ...page.headings.map(({ title, text, id }) => entry(title, text, id)),
  ];
}

// Half a frame at 60 Hz, which leaves the browser the other half to handle input and paint.
const SLICE_MS = 8;

// Normalizing the text of a large site takes longer than a frame, so pause between pages.
async function indexPages(pages) {
  const entries = [];
  let end = performance.now() + SLICE_MS;
  for (const page of pages) {
    entries.push(...indexPage(page));
    if (performance.now() >= end) {
      await scheduler.yield();
      end = performance.now() + SLICE_MS;
    }
  }
  return entries;
}

function score(entry, terms, weights) {
  let total = 0;
  let local = !entry.parent;
  for (const term of terms) {
    let best = 0;
    for (let i = 0; i < entry.fields.length; i++) {
      if (weights[i] && entry.fields[i].includes(term)) {
        best = Math.max(best, weights[i]);
        if (i === 0 || i === 3) local = true;
      }
    }
    if (!best && entry.parent && entry.pageTitle.includes(term)) best = weights[0];
    if (!best) return 0;
    total += best;
  }
  return local ? total : 0;
}

// Only the best matches are rendered, so a short query stays cheap on a large site.
const MAX_RESULTS = 50;

function snippet(entry, terms) {
  const body = entry.fields[3];
  const match = terms.find(term => body.includes(term));
  if (!match) return entry.description || entry.text.slice(0, 140);
  const offset = body.indexOf(match);
  // Normalization can change string length. Locate the match in the original text.
  let start = 0;
  let end = 0;
  let position = 0;
  for (const char of entry.text) {
    if (position < offset - 50) start += char.length;
    if (position >= offset + Math.max(90, match.length)) break;
    end += char.length;
    // ASCII always occupies one normalized code unit, even when case changes.
    position += char.charCodeAt(0) < 128 ? 1 : normalize(char).length;
  }
  return (start ? "…" : "") + entry.text.slice(start, end) + (end < entry.text.length ? "…" : "");
}

function resultLink(entry, terms) {
  const link = document.createElement("a");
  link.className = "palette-item";
  link.dataset.searchSource = "indexed";
  link.href = entry.href;
  const main = document.createElement("div");
  main.className = "palette-item-main";
  const title = document.createElement("span");
  title.className = "palette-item-title";
  title.textContent = [entry.category, entry.parent, entry.title].filter(Boolean).join(" › ");
  const summary = document.createElement("span");
  summary.className = "palette-item-desc";
  summary.textContent = snippet(entry, terms);
  main.append(title, summary);
  link.append(main);
  return link;
}

class TesseraSearch extends HTMLDialogElement {
  // Each authored link with its searchable text.
  #authored;
  #index;
  #loading = false;
  // Whether the index failed to load since the dialog opened; opening again retries.
  #failed = false;
  #results = document.createElement("div");

  constructor() {
    super();
    this.addEventListener("input", (event) => {
      if (event.target === this.#input) this.#filter();
    });
    this.addEventListener("keydown", (event) => this.#navigate(event));
    this.addEventListener("click", (event) => {
      if (
        !event.defaultPrevented && event.button === 0 &&
        !event.altKey && !event.ctrlKey && !event.metaKey && !event.shiftKey &&
        event.target.closest(".palette-item")
      ) this.requestClose();
    });
    // The toggle event arrives after the dialog opens, when typing may already have requested the index.
    this.addEventListener("beforetoggle", () => {
      this.#failed = false;
    });
    this.addEventListener("toggle", (event) => {
      if (event.newState === "open") this.#filter();
    });
  }

  get #input() {
    return this.querySelector("input[type=search]");
  }

  get #empty() {
    return this.querySelector(".palette-empty");
  }

  get #visible() {
    return Array.from(this.querySelectorAll(".palette-item:not([hidden])"));
  }

  async #load(url) {
    this.#loading = true;
    this.#input.ariaBusy = "true";
    try {
      const response = await fetch(url);
      if (!response.ok) return;
      this.#index = await indexPages(await response.json());
      this.#empty.before(this.#results);
    } catch {
      // Offline and invalid indexes leave the authored links searchable.
    } finally {
      this.#input.ariaBusy = null;
      this.#loading = false;
      this.#failed = !this.#index;
      if (this.#index) this.#filter();
    }
  }

  #filter() {
    const terms = normalize(this.#input.value).trim().split(/\s+/).filter(Boolean);
    const url = this.dataset.searchIndex;
    if (terms.length && url && !this.#index && !this.#loading && !this.#failed) {
      void this.#load(url);
    }
    const indexed = terms.length > 0 && this.#index !== undefined;
    this.#authored ??= Array.from(this.querySelectorAll('[data-search-source="authored"]'), (link) => ({
      link,
      text: normalize(link.dataset.searchText),
    }));
    for (const { link, text } of this.#authored) {
      const hide = indexed || !terms.every((term) => text.includes(term));
      // A delayed index response can replace a fallback link after ArrowDown.
      if (hide && link === document.activeElement) this.#input.focus();
      if (link.hidden !== hide) link.hidden = hide;
    }
    this.#results.replaceChildren(...(indexed ? this.#search(terms) : []));
    this.#empty.hidden = this.#visible.length > 0;
  }

  #search(terms) {
    const weights = this.dataset.searchWeights.split(" ").map(Number);
    // Preserve index order on ties. Later matches in a full bucket cannot be displayed.
    const buckets = new Map();
    for (const entry of this.#index) {
      const rank = score(entry, terms, weights);
      if (!rank) continue;
      if (!buckets.has(rank)) buckets.set(rank, []);
      const bucket = buckets.get(rank);
      if (bucket.length < MAX_RESULTS) bucket.push(entry);
    }
    const links = [];
    for (const rank of [...buckets.keys()].sort((a, b) => b - a)) {
      for (const entry of buckets.get(rank)) {
        links.push(resultLink(entry, terms));
        if (links.length === MAX_RESULTS) return links;
      }
    }
    return links;
  }

  #navigate(event) {
    if (
      event.defaultPrevented || event.isComposing || event.altKey || event.ctrlKey || event.metaKey
    ) return;
    if (event.target !== this.#input && !event.target.matches(".palette-item")) return;

    if (event.key === "Escape") {
      event.preventDefault();
      this.requestClose();
      return;
    }

    if (event.key !== "Enter" && event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
    const visible = this.#visible;
    if (event.key === "Enter" && event.target === this.#input) {
      event.preventDefault();
      visible.at(0)?.click();
    } else if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      if (visible.length === 0) return;
      event.preventDefault();
      const forward = event.key === "ArrowDown";
      const current = visible.indexOf(document.activeElement);
      const next = current < 0
        ? (forward ? 0 : -1)
        : (current + (forward ? 1 : -1) + visible.length) % visible.length;
      visible.at(next).focus();
    }
  }
}

customElements.define("tessera-search", TesseraSearch, { extends: "dialog" });

const APPLE = /Mac|iPhone|iPad/.test(navigator.userAgentData?.platform ?? navigator.platform);
if (APPLE) {
  for (const key of document.querySelectorAll("kbd[data-mod-key]")) key.textContent = "⌘";
}

const EDITABLE = "input, textarea, select, [contenteditable]:not([contenteditable=false])";

// Whether `event` is the chord `shortcut`, written as in aria-keyshortcuts ("Control+K", "/").
// Letters match by physical key, so Alt+K still matches where Option turns K into another
// character. Other keys match by the character typed, ignoring the Shift some layouts need for it.
const matches = (event, shortcut) => {
  const parts = shortcut.split("+");
  const key = parts.pop();
  const letter = /^[A-Z]$/.test(key);
  if (letter ? event.code !== `Key${key}` : event.key !== key) return false;
  if (event.ctrlKey !== parts.includes("Control") || event.metaKey !== parts.includes("Meta") ||
      event.altKey !== parts.includes("Alt")) return false;
  return !letter || event.shiftKey === parts.includes("Shift");
};

// Each trigger lists its chords in aria-keyshortcuts. The first trigger that advertises the chord
// pressed opens its palette, in every browser, whatever the browser does with accesskey.
document.addEventListener("keydown", (event) => {
  if (event.defaultPrevented || event.isComposing || event.repeat) return;
  // A key without these modifiers is typing while focus is in a field.
  if (!event.ctrlKey && !event.metaKey && !event.altKey &&
      event.target.closest?.(EDITABLE)) return;
  for (const trigger of document.querySelectorAll("button[aria-keyshortcuts][commandfor]")) {
    if (!(trigger.commandForElement instanceof TesseraSearch)) continue;
    const shortcuts = trigger.getAttribute("aria-keyshortcuts").split(/\s+/).filter(Boolean);
    if (!shortcuts.some((shortcut) => matches(event, shortcut))) continue;
    event.preventDefault();
    // Like the button itself, the chord does nothing while a modal dialog covers the page.
    if (!document.querySelector("dialog:modal")) trigger.click();
    return;
  }
});
