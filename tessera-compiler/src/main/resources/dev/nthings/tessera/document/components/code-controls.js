for (const button of document.querySelectorAll("[data-tessera-code-controls] > button[data-code-wrap]")) {
  const pre = document.getElementById(button.getAttribute("aria-controls"));
  button.addEventListener("click", () => {
    button.setAttribute("aria-pressed", String(pre.classList.toggle("is-wrapped")));
  });
}

for (const button of document.querySelectorAll("[data-tessera-code-controls] > button[data-code-copy]")) {
  const status = button.parentElement.querySelector("[data-code-status]");
  let reset;
  button.addEventListener("click", async () => {
    if (button.getAttribute("aria-busy") === "true") return;
    button.setAttribute("aria-busy", "true");
    clearTimeout(reset);
    try {
      await navigator.clipboard.writeText(button.dataset.codeCopy);
      status.textContent = "Copied";
    } catch {
      status.textContent = "Copy failed";
    } finally {
      button.removeAttribute("aria-busy");
      reset = setTimeout(() => { status.textContent = ""; }, 3000);
    }
  });
}
