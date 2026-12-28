for (const button of document.querySelectorAll("[data-tessera-code-controls] > button[data-code-wrap]")) {
  const pre = document.getElementById(button.getAttribute("aria-controls"));
  button.addEventListener("click", () => {
    button.setAttribute("aria-pressed", String(pre.classList.toggle("is-wrapped")));
  });
}
