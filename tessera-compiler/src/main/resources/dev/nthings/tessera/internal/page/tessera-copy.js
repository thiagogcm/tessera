const resets = new WeakMap();

document.addEventListener("click", async (event) => {
  const button = event.target instanceof Element
    ? event.target.closest("button[data-tessera-copy]")
    : null;
  if (!button || button.getAttribute("aria-busy") === "true") return;
  const status = button.parentElement?.querySelector("[data-tessera-copy-status]");
  button.setAttribute("aria-busy", "true");
  button.removeAttribute("data-copied");
  button.removeAttribute("data-copy-failed");
  clearTimeout(resets.get(button));
  try {
    await navigator.clipboard.writeText(button.dataset.tesseraCopy ?? "");
    button.setAttribute("data-copied", "true");
    if (status) status.textContent = button.dataset.copiedLabel || "Copied";
  } catch {
    button.setAttribute("data-copy-failed", "true");
    if (status) status.textContent = button.dataset.failedLabel || "Copy failed";
  } finally {
    button.removeAttribute("aria-busy");
    resets.set(
      button,
      setTimeout(() => {
        button.removeAttribute("data-copied");
        button.removeAttribute("data-copy-failed");
        if (status) status.textContent = "";
      }, 3000),
    );
  }
});
