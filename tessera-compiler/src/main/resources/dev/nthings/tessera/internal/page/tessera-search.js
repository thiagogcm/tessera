const normalize = (text) => text.normalize("NFKD").replace(/\p{M}/gu, "").toLowerCase();

// Keep matching independent of rendering. The page's metadata is shared by its sections.
function indexPage(page) {
  const url = new URL(page.url, location.origin);
  if (url.origin !== location.origin || !["http:", "https:"].includes(url.protocol)) return [];
  const keywords = normalize([...page.keywords, page.category ?? ""].join(" "));
  const description = normalize(page.description ?? "");
  const pageTitle = normalize(page.title);
  const texts = [page.text, ...page.headings.map(({ text }) => text)];
  function entry(title, text, id, position) {
    const href = id ? url.href + "#" + encodeURIComponent(id) : url.href;
    return {
      href, title, text, description: page.description, category: page.category,
      parent: id ? page.title : "", pageTitle, texts, position,
      fields: [normalize(title), keywords, description, normalize(text)],
    };
  }
  return [
    entry(page.title, page.text, "", 0),
    ...page.headings.map(({ title, text, id }, i) => entry(title, text, id, i + 1)),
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

// Where the first term found in the prose starts and ends, and the excerpt around it.
function locate(entry, terms) {
  const body = entry.fields[3];
  const term = terms.find(term => body.includes(term));
  if (!term) return null;
  const offset = body.indexOf(term);
  const marks = [
    offset - 50, offset, offset + term.length, offset + Math.max(90, term.length),
  ];
  // Normalization can change string length. Locate the marks in the original text.
  const found = [];
  let position = 0;
  let index = 0;
  for (const char of entry.text) {
    while (position >= marks[found.length]) found.push(index);
    if (found.length === marks.length) break;
    // ASCII always occupies one normalized code unit, even when case changes.
    position += char.charCodeAt(0) < 128 ? 1 : normalize(char).length;
    index += char.length;
  }
  while (found.length < marks.length) found.push(index);
  const [from, start, end, to] = found;
  return { from, start, end, to };
}

function snippet(entry, match) {
  if (!match) return entry.description || entry.text.slice(0, 140);
  const { from, to } = match;
  return (from ? "…" : "") + entry.text.slice(from, to) + (to < entry.text.length ? "…" : "");
}

const words = new Intl.Segmenter(document.documentElement.lang || undefined, { granularity: "word" });

// The words of the match and one neighbor on each side, as a text fragment. Browsers match whole
// words only, and each part must lie in one block, which a single word always does.
function textFragment(entry, { start, end }) {
  const from = Math.max(0, start - 100);
  const near = Array.from(words.segment(entry.text.slice(from, end + 100)))
    .filter(({ segment }) => segment.trim());
  const first = near.findLastIndex(({ index }) => from + index <= start);
  const last = near.findLastIndex(({ index }) => from + index < end);
  if (first < 0) return "";
  const cut = (i, j) => entry.text.slice(from + near[i].index, from + near[j].index + near[j].segment.length);
  // Punctuation there often ends another block, where the browser may not look for it.
  const before = near[first - 1]?.isWordLike ? near[first - 1] : undefined;
  const after = near[last + 1];
  // The browser opens the first occurrence on the page, which must not precede this section.
  const quote = cut(before ? first - 1 : first, after ? last + 1 : last);
  for (let i = 0; i < entry.position; i++) {
    if (entry.texts[i].includes(quote)) return "";
  }
  const encode = (text) => encodeURIComponent(text).replaceAll("-", "%2D");
  return ":~:text=" + (before ? encode(before.segment) + "-," : "") + encode(cut(first, last)) +
    (after ? ",-" + encode(after.segment) : "");
}

const HIGHLIGHT = "tessera-search-match";

// The link of a result and, when its summary quotes the prose, the range of the match there.
function resultLink(entry, terms) {
  const link = document.createElement("a");
  link.className = "palette-item";
  link.dataset.searchSource = "indexed";
  const match = locate(entry, terms);
  const fragment = match && textFragment(entry, match);
  link.href = entry.href + (fragment ? (entry.href.includes("#") ? "" : "#") + fragment : "");
  const main = document.createElement("div");
  main.className = "palette-item-main";
  const title = document.createElement("span");
  title.className = "palette-item-title";
  title.textContent = [entry.category, entry.parent, entry.title].filter(Boolean).join(" › ");
  const summary = document.createElement("span");
  summary.className = "palette-item-desc";
  summary.textContent = snippet(entry, match);
  main.append(title, summary);
  link.append(main);
  if (!match) return { link };
  const shift = match.from ? 1 - match.from : 0;
  const range = new StaticRange({
    startContainer: summary.firstChild, startOffset: match.start + shift,
    endContainer: summary.firstChild, endOffset: match.end + shift,
  });
  return { link, range };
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
    const results = indexed ? this.#search(terms) : [];
    this.#results.replaceChildren(...results.map(({ link }) => link));
    const ranges = results.map(({ range }) => range).filter(Boolean);
    CSS.highlights.set(HIGHLIGHT, new Highlight(...ranges));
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
    const results = [];
    for (const rank of [...buckets.keys()].sort((a, b) => b - a)) {
      for (const entry of buckets.get(rank)) {
        results.push(resultLink(entry, terms));
        if (results.length === MAX_RESULTS) return results;
      }
    }
    return results;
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
