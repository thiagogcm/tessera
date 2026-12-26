// Both controls act on the existing listing. Wrapping leaves symbol annotations intact.
for (const example of document.querySelectorAll("[data-example]")) {
  const wrap = example.querySelector("[data-wrap]");
  const copy = example.querySelector("[data-copy]");
  const pre = example.querySelector("pre");
  wrap.hidden = false;
  wrap.addEventListener("click", () => {
    wrap.ariaPressed = String(pre.classList.toggle("is-wrapped"));
  });

  if (!navigator.clipboard?.writeText) continue;
  copy.hidden = false;
  let timer;
  copy.addEventListener("click", async () => {
    // CodeBlock gives an empty line a single space so it takes up a line of height.
    const lines = [...pre.querySelectorAll(".code-line")];
    const code = lines.map(line => line.textContent === " " ? "" : line.textContent).join("\n");
    clearTimeout(timer);
    try {
      await navigator.clipboard.writeText(code);
      copy.textContent = "Copied";
      copy.dataset.copied = "";
    } catch {
      copy.textContent = "Copy failed";
      delete copy.dataset.copied;
    }
    timer = setTimeout(() => {
      copy.textContent = "Copy";
      delete copy.dataset.copied;
    }, 1600);
  });
}
