const copyText = async (text) => {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
};

for (const block of document.querySelectorAll(".code-block-wrapper")) {
  if (!(block instanceof HTMLElement) || block.querySelector("[data-copy-code]")) continue;
  const pre = block.querySelector("pre");
  if (!pre) continue;
  const button = document.createElement("button");
  button.type = "button";
  button.dataset.copyCode = "";
  button.setAttribute("aria-label", "Copy code");
  button.textContent = "Copy";
  button.addEventListener("click", async () => {
    const ok = await copyText(pre.innerText);
    button.textContent = ok ? "Copied" : "Copy";
    if (ok) setTimeout(() => { button.textContent = "Copy"; }, 1500);
  });
  block.append(button);
}
