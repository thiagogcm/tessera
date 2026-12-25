const buttons = document.querySelectorAll("[data-copy]");
for (const button of buttons) {
  button.addEventListener("click", async () => {
    const value = button.getAttribute("data-copy") ?? "";
    try {
      await navigator.clipboard.writeText(value);
    } catch {
      return;
    }
    const tip = button.parentElement?.querySelector("[data-copied]");
    button.setAttribute("title", "Copied!");
    if (tip instanceof HTMLElement) {
      tip.dataset.visible = "true";
      tip.setAttribute("aria-hidden", "false");
    }
    window.setTimeout(() => {
      button.setAttribute("title", "Copy to clipboard");
      if (tip instanceof HTMLElement) {
        tip.dataset.visible = "false";
        tip.setAttribute("aria-hidden", "true");
      }
    }, 1500);
  });
}
