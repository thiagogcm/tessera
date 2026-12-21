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

function score(entry, terms, weights) {
  let total = 0;
  let local = !entry.parent;
  for (const term of terms) {
    let best = 0;
    for (const [i, field] of entry.fields.entries()) {
      if (weights[i] && field.includes(term)) {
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
    position += normalize(char).length;
  }
  return (start ? "…" : "") + entry.text.slice(start, end) + (end < entry.text.length ? "…" : "");
}

function resultLink(entry, terms) {
  const link = document.createElement("a");
  link.className = "palette-item";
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
  return { link };
}

class TesseraSearch extends HTMLDialogElement {
  #controller;
  #input;
  #entries;
  #empty;
  #fallback;
  #index;
  #loading = false;
  #results;
  #weights;

  connectedCallback() {
    this.#controller = new AbortController();
    const { signal } = this.#controller;
    this.#input = this.querySelector("input[type=search]");
    this.#empty = this.querySelector(".palette-empty");
    this.#results = document.createElement("div");
    this.#empty.before(this.#results);
    this.#weights = this.dataset.searchWeights?.split(" ").map(Number);
    this.#fallback = Array.from(this.querySelectorAll(".palette-item"), (link) => ({
      link,
      text: normalize(`${link.closest(".palette-group").querySelector(".palette-group-title").textContent} ${link.textContent}`),
    }));

    this.#input.addEventListener("input", () => this.#filter(), { signal });
    this.addEventListener("keydown", (event) => this.#navigate(event), { signal });
    this.addEventListener("click", (event) => {
      if (
        !event.defaultPrevented && event.button === 0 &&
        !event.altKey && !event.ctrlKey && !event.metaKey && !event.shiftKey &&
        event.target.closest(".palette-item")
      ) this.requestClose();
    }, { signal });
    this.addEventListener("toggle", (event) => {
      if (event.newState === "open") this.#filter();
    }, { signal });
    this.#filter();
  }

  disconnectedCallback() {
    this.#controller.abort();
    this.#results.remove();
    this.#input.removeAttribute("aria-busy");
    this.#loading = false;
  }

  #visibleEntries() {
    return this.#entries.filter(({ link }) => !link.hidden);
  }

  async #load(url) {
    this.#loading = true;
    const { signal } = this.#controller;
    this.#input.setAttribute("aria-busy", "true");
    try {
      const response = await fetch(url, { signal });
      if (!response.ok) return;
      const pages = await response.json();
      if (signal.aborted) return;
      this.#index = pages.flatMap(indexPage);
    } catch {
      // Offline and invalid indexes leave the authored links searchable.
    } finally {
      if (!signal.aborted) {
        this.#input.removeAttribute("aria-busy");
        this.#loading = false;
        if (this.#index) this.#filter();
      }
    }
  }

  #filter() {
    const terms = normalize(this.#input.value).trim().split(/\s+/).filter(Boolean);
    const url = this.dataset.searchIndex;
    if (terms.length && url && !this.#index && !this.#loading) void this.#load(url);
    const indexed = terms.length && this.#index;
    for (const { link, text } of this.#fallback) {
      link.hidden = Boolean(indexed) || !terms.every((term) => text.includes(term));
    }
    this.#results.replaceChildren();
    if (indexed) {
      this.#entries = this.#index
        .map(entry => ({ entry, score: score(entry, terms, this.#weights) }))
        .filter(result => result.score > 0)
        .sort((a, b) => b.score - a.score)
        .slice(0, MAX_RESULTS)
        .map(({ entry }) => resultLink(entry, terms));
      for (const { link } of this.#entries) this.#results.append(link);
    } else {
      this.#entries = this.#fallback;
    }
    this.#empty.hidden = this.#visibleEntries().length !== 0;
  }

  #navigate(event) {
    if (event.isComposing || event.altKey || event.ctrlKey || event.metaKey) return;
    if (event.target !== this.#input && !event.target.matches(".palette-item")) return;

    if (event.key === "Escape") {
      event.preventDefault();
      this.requestClose();
      return;
    }

    const visible = this.#visibleEntries();
    if (event.key === "Enter" && event.target === this.#input) {
      event.preventDefault();
      visible.at(0)?.link.click();
    } else if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      if (visible.length === 0) return;
      event.preventDefault();
      const forward = event.key === "ArrowDown";
      const current = visible.findIndex(({ link }) => link === document.activeElement);
      const next = current < 0
        ? (forward ? 0 : -1)
        : (current + (forward ? 1 : -1) + visible.length) % visible.length;
      visible.at(next).link.focus();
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
  if (letter && event.shiftKey !== parts.includes("Shift")) return false;
  // A bare character is typing while focus is in a field.
  return parts.length > 0 || !event.target.closest?.(EDITABLE);
};

// Each trigger lists its chords in aria-keyshortcuts. The first trigger that advertises the chord
// pressed opens its palette, in every browser, whatever the browser does with accesskey.
document.addEventListener("keydown", (event) => {
  if (event.defaultPrevented || event.isComposing || event.repeat) return;
  for (const trigger of document.querySelectorAll("button[aria-keyshortcuts][commandfor]")) {
    const dialog = document.getElementById(trigger.getAttribute("commandfor"));
    if (!(dialog instanceof TesseraSearch)) continue;
    const shortcuts = trigger.getAttribute("aria-keyshortcuts").split(/\s+/).filter(Boolean);
    if (!shortcuts.some((shortcut) => matches(event, shortcut))) continue;
    event.preventDefault();
    // Like the button itself, the chord does nothing while a modal dialog covers the page.
    if (!document.querySelector("dialog:modal")) trigger.click();
    return;
  }
});
