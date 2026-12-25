// Shows the card of a name in the code while the name is hovered or focused, or its card is hovered,
// and marks the other uses of the name in the same example. On a touch screen the first tap shows
// the card and the second one follows the link. Escape or a press elsewhere closes the card.
const OPEN_DELAY = 140;
const SWITCH_DELAY = 70;
const CLOSE_DELAY = 160;

const uses = new Highlight();
CSS.highlights.set("name", uses);

let current = null;
let timer = 0;

const nameAt = (target) => target.closest?.("[data-name]") ?? null;
const cardOf = (name) => document.getElementById(name.getAttribute("aria-describedby"));

function hide() {
  clearTimeout(timer);
  if (!current) return;
  cardOf(current).hidePopover();
  uses.clear();
  current = null;
}

function show(name) {
  clearTimeout(timer);
  if (name === current) return;
  hide();
  current = name;
  const card = name.getAttribute("aria-describedby");
  for (const use of name.closest("pre").querySelectorAll("[data-name]")) {
    if (use.getAttribute("aria-describedby") !== card) continue;
    const range = new Range();
    range.selectNodeContents(use);
    uses.add(range);
  }
  // The source makes the name the anchor that positions the card.
  cardOf(name).showPopover({ source: name });
}

function later(action, delay) {
  clearTimeout(timer);
  timer = setTimeout(action, delay);
}

document.addEventListener("pointerover", (event) => {
  if (event.pointerType === "touch") return;
  const name = nameAt(event.target);
  if (name === current && name) clearTimeout(timer);
  else if (name) later(() => show(name), current ? SWITCH_DELAY : OPEN_DELAY);
  else if (current && cardOf(current).contains(event.target)) clearTimeout(timer);
  else later(hide, CLOSE_DELAY);
});

document.addEventListener("focusin", (event) => {
  const name = nameAt(event.target);
  if (!name) hide();
  else if (name.matches(":focus-visible")) show(name);
});

document.addEventListener("click", (event) => {
  const name = nameAt(event.target);
  if (event.pointerType === "touch" && name && name !== current) {
    event.preventDefault();
    show(name);
  } else if (!name && current && !cardOf(current).contains(event.target)) {
    hide();
  }
});

document.addEventListener("keydown", (event) => {
  if (event.key !== "Escape" || !current) return;
  event.preventDefault();
  hide();
});
