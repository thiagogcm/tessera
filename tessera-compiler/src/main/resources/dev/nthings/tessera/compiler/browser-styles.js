(target, property) => {
  if (target.getRootNode() !== document) throw new Error("Expected a connected light DOM element");
  if (!CSS.supports(property, "initial") || property === "all") {
    throw new Error("Expected a CSS longhand or custom property: " + property);
  }

  const elements = [];
  for (let el = target; el; el = el.parentElement) elements.push(el);
  const nodes = elements.map(el => ({
    element: el.localName + (el.id ? "#" + el.id : ""),
    source: el.getAttribute("data-src"),
    computed: getComputedStyle(el).getPropertyValue(property).trim(),
    matches: []
  }));
  const warnings = new Set();
  if (elements.some(el => el.getAnimations().length)) {
    warnings.add("Active animations or transitions may affect computed values.");
  }

  // Give every declaration the same private property, with its own ID and original
  // priority. The browser resolves nesting, conditions, specificity, layers and scope.
  const marker = "--tessera-probe-" + crypto.getRandomValues(new Uint32Array(4)).join("-");
  const candidates = [];
  function declaration(style, path, key) {
    const value = style.getPropertyValue(property);
    if (!value) return null;
    return {path, key, value: value.trim(), priority: style.getPropertyPriority(property)};
  }

  function visit(rules, parents, key) {
    for (const rule of rules) {
      if (rule instanceof CSSImportRule) {
        if (rule.styleSheet) collect(rule.styleSheet, [...parents, "@import " + rule.href]);
        else warnings.add("Unloaded import: " + rule.href);
        continue;
      }
      if (rule instanceof CSSKeyframesRule || rule instanceof CSSPageRule) continue;
      const selector = rule.selectorText;
      const header = selector ?? (rule.cssRules ? rule.cssText.split("{", 1)[0].trim() : "");
      const path = header ? [...parents, header] : parents;
      const scope = header.startsWith("@scope") && header.match(/\[data-scope=["']?([\w-]+)/);
      const utility = selector?.match(/^\.(u-[a-z0-9]+)\b/);
      const owner = scope?.[1] ?? utility?.[1] ?? (selector === ":root" ? ":root" : key);
      if (rule instanceof CSSStyleRule || rule.constructor.name === "CSSNestedDeclarations") {
        const entry = declaration(rule.style, path, owner);
        if (entry) candidates.push({style: rule.style, entry});
      }
      if (rule.cssRules) visit(rule.cssRules, path, owner);
    }
  }

  function collect(sheet, parents) {
    if (sheet.disabled) return;
    try {
      const media = sheet.media.mediaText;
      visit(sheet.cssRules, media ? [...parents, "@media " + media] : parents, null);
    } catch (error) {
      if (error.name !== "SecurityError") throw error;
      warnings.add("Unreadable stylesheet: " + sheet.href);
    }
  }

  for (const sheet of [...document.styleSheets, ...document.adoptedStyleSheets]) collect(sheet, []);
  // var() resolves at the declaring element. An inherited marker thus carries
  // the ancestor's depth even if the same selector also matches the target.
  const depths = new CSSStyleSheet();
  depths.replaceSync(elements.map((_, i) =>
    ":root" + " > *".repeat(elements.length - i - 1) + "{" + marker + "-depth:" + i + "}"
  ).join("\n"));
  function install(candidate, id) {
    candidate.style.setProperty(marker, id + " var(" + marker + "-depth)", candidate.entry.priority);
  }

  document.adoptedStyleSheets.push(depths);
  try {
    candidates.forEach(install);
    for (const [i, el] of elements.entries()) {
      const matches = nodes[i].matches;
      const removed = [];
      const computed = getComputedStyle(el);
      // Peel off one winner at a time, leaving the real declarations untouched.
      while (removed.length < candidates.length) {
        const [id, depth] = computed.getPropertyValue(marker).trim().split(/\s+/);
        if (depth !== String(i)) break;
        const candidate = candidates[id];
        matches.push(candidate.entry);
        candidate.style.removeProperty(marker);
        removed.push(Number(id));
      }
      for (const id of removed) install(candidates[id], id);
      // Avoid touching the style attribute, which could affect attribute selectors.
      const inline = el.style && declaration(el.style, ["style attribute"], null);
      if (inline) {
        const firstNormal = matches.findIndex(match => !match.priority);
        matches.splice(inline.priority ? 0 : firstNormal < 0 ? matches.length : firstNormal, 0, inline);
      }
    }
  } finally {
    document.adoptedStyleSheets.pop();
    for (const {style} of candidates) style.removeProperty(marker);
  }
  return {property, computed: nodes[0].computed, nodes, warnings: [...warnings]};
}
