const KEY = "tessera-color-scheme";
const root = document.documentElement;

const currentTheme = () => {
  const scheme = root.dataset.colorScheme;
  return scheme === "light" || scheme === "dark" ? scheme : "auto";
};

const resolvedTheme = () => {
  const scheme = currentTheme();
  if (scheme === "light" || scheme === "dark") return scheme;
  return matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark";
};

const syncResolvedTheme = () => {
  root.dataset.resolvedTheme = resolvedTheme();
};

syncResolvedTheme();
matchMedia("(prefers-color-scheme: light)").addEventListener("change", syncResolvedTheme);

const applyTheme = (value) => {
  try {
    if (value === "light" || value === "dark") {
      root.dataset.colorScheme = value;
      localStorage.setItem(KEY, value);
    } else {
      delete root.dataset.colorScheme;
      localStorage.removeItem(KEY);
    }
  } catch {
    if (value === "light" || value === "dark") root.dataset.colorScheme = value;
    else delete root.dataset.colorScheme;
  }
  for (const toggle of document.querySelectorAll("tessera-color-scheme")) {
    if (typeof toggle.sync === "function") toggle.sync();
  }
  syncResolvedTheme();
};

const themeSelect = document.querySelector("[data-starlight-theme]");
if (themeSelect instanceof HTMLSelectElement) {
  themeSelect.value = currentTheme();
  themeSelect.addEventListener("change", () => applyTheme(themeSelect.value));
}

addEventListener("storage", (event) => {
  if (event.key === KEY || event.key === null) {
    if (themeSelect instanceof HTMLSelectElement) themeSelect.value = currentTheme();
    syncResolvedTheme();
  }
});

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
