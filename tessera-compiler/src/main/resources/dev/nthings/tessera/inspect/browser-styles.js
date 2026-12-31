(target, property) => {
  if (target.getRootNode() !== document) throw new Error("Expected a connected light DOM element");
  if (!CSS.supports(property, "initial") || property === "all") {
    throw new Error("Expected a CSS longhand or custom property: " + property);
  }

  const {origin, writer} = (/* Java source */)();
  const elements = [];
  for (let el = target; el; el = el.parentElement) elements.push(el);
  const sizing = ["width", "height", "inline-size", "block-size"].includes(property);
  let foundLayout = false;
  const nodes = elements.map((el, i) => {
    const style = getComputedStyle(el);
    const layout = /^(inline-)?(flex|grid)$/.test(style.display);
    const context = sizing && i > 0 && (i === 1 || (layout && !foundLayout));
    if (i > 0 && layout) foundLayout = true;
    return {
      element: el.localName + (el.id ? "#" + el.id : ""),
      origin: origin(el),
      computed: style.getPropertyValue(property).trim(),
      sizeContext: context ? {display: style.display, inlineSize: style.inlineSize,
        blockSize: style.blockSize, columns: style.gridTemplateColumns} : null,
      matches: []
    };
  });
  const warnings = new Set();
  if (elements.some(el => el.getAnimations().length)) {
    warnings.add("Active animations or transitions may affect computed values.");
  }

  const parts = document.createElement("span").style;
  parts.setProperty(property, "initial");
  if (parts.length > 1) {
    warnings.add(property + " is a shorthand. Rules for only some of its parts are left out. Inspect "
      + Array.from(parts).join(", ") + ".");
  }

  // Give every declaration the same private property, with its own ID and original
  // priority. The browser resolves nesting, conditions, specificity, layers and scope.
  const marker = "--tessera-probe-" + crypto.getRandomValues(new Uint32Array(4)).join("-");
  const styles = [];
  const localProperties = new Set();
  function declaration(name, style, path, key) {
    const value = style.getPropertyValue(name).trim();
    if (!value && !Array.from(style).includes(name)) return null;
    return {path, key, ...(value ? {property: name, value} : written(name, style)),
      priority: style.getPropertyPriority(name)};
  }

  // The parts of a shorthand with var() have no value of their own. Find that shorthand.
  function written(name, style) {
    const probe = document.createElement("span").style;
    for (const [, shorthand] of style.cssText.matchAll(/(?:^|;)\s*([a-z-]+)\s*:/g)) {
      const value = style.getPropertyValue(shorthand).trim();
      probe.cssText = "";
      probe.setProperty(shorthand, value);
      if (Array.from(probe).includes(name)) return {property: shorthand, value};
    }
    return {property: name, value: ""};
  }

  function visit(rules, parents, key) {
    for (const rule of rules) {
      if (rule instanceof CSSImportRule) {
        if (rule.styleSheet) collect(rule.styleSheet, [...parents, "@import " + rule.href]);
        else warnings.add("Unloaded import: " + rule.href);
        continue;
      }
      if (rule instanceof CSSKeyframesRule || rule instanceof CSSPageRule) continue;
      if (rule.constructor.name === "CSSPropertyRule" && !rule.inherits) {
        localProperties.add(rule.name);
      }
      const selector = rule.selectorText;
      const header = selector ?? (rule.cssRules ? rule.cssText.split("{", 1)[0].trim() : "");
      const path = header ? [...parents, header] : parents;
      const scope = header.startsWith("@scope") && header.match(/\[data-scope=["']?([\w-]+)/);
      const utility = selector?.match(/^\.(u-[a-z0-9]+)\b/);
      const owner = scope?.[1] ?? utility?.[1] ?? (selector === ":root" ? ":root" : key);
      if (rule instanceof CSSStyleRule || rule.constructor.name === "CSSNestedDeclarations") {
        styles.push({style: rule.style, path, key: owner});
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

  function rank(name) {
    const candidates = [];
    for (const {style, path, key} of styles) {
      const entry = declaration(name, style, path, key);
      if (entry) candidates.push({style, entry});
    }
    try {
      candidates.forEach(install);
      return elements.map((el, i) => {
        const computed = getComputedStyle(el);
        const winners = [];
        // Peel off one winner at a time, leaving the real declarations untouched.
        while (winners.length < candidates.length) {
          const [id, depth] = computed.getPropertyValue(marker).trim().split(/\s+/);
          if (depth !== String(i)) break;
          candidates[id].style.removeProperty(marker);
          winners.push(id);
        }
        const matches = winners.map(id => {
          install(candidates[id], id);
          const {entry} = candidates[id];
          return {...entry, writer: writer(el, entry)};
        });
        // Avoid touching the style attribute, which could affect attribute selectors.
        const inline = el.style && declaration(name, el.style, ["style attribute"], null);
        if (inline) {
          const firstNormal = matches.findIndex(match => !match.priority);
          matches.splice(inline.priority ? 0 : firstNormal < 0 ? matches.length : firstNormal, 0, inline);
        }
        return matches;
      });
    } finally {
      for (const {style} of candidates) style.removeProperty(marker);
    }
  }

  function definition(name, matches, start) {
    for (let i = start; i < elements.length; i++) {
      const value = matches[i][0]?.value;
      if (value === "inherit") continue;
      if (value && value !== "unset") return i;
      if (localProperties.has(name)) break;
    }
    return -1;
  }

  // An inherited alias was substituted at its definition, before inheritance.
  // A descendant's definition of the next token cannot affect that substitution.
  function trace(matches) {
    const tokens = [];
    const seen = new Set();
    let depth = property.startsWith("--") ? definition(property, matches, 0) : 0;
    while (depth >= 0) {
      const value = matches[depth][0]?.value;
      const name = value?.match(/^var\(\s*(--[\w-]+)\s*\)$/)?.[1];
      if (!name) break;
      const computed = getComputedStyle(elements[depth]).getPropertyValue(name).trim();
      matches = rank(name);
      depth = definition(name, matches, depth);
      if (seen.has(name + ":" + depth)) {
        warnings.add("Cyclic token reference: " + name);
        break;
      }
      seen.add(name + ":" + depth);
      tokens.push({name, computed, depth, declaration: matches[depth]?.[0] ?? null});
    }
    return tokens;
  }

  document.adoptedStyleSheets.push(depths);
  try {
    const matches = rank(property);
    nodes.forEach((node, i) => node.matches = matches[i]);
    const tokens = trace(matches);
    return {property, computed: nodes[0].computed, nodes, tokens, warnings: [...warnings]};
  } finally {
    document.adoptedStyleSheets.pop();
  }
}
