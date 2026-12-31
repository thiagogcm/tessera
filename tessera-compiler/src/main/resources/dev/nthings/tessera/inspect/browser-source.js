() => {
  const sites = globalThis[Symbol.for('dev.nthings.tessera.sources')];
  function site(token) {
    if (!token) return null;
    const descriptor = /^@\d+$/.test(token) ? sites?.[token.slice(1)] : token;
    if (typeof descriptor !== "string") return null;
    const parts = descriptor.match(/^([^#|]+)#([^@|]+)@([^:/\\|]+):([1-9]\d*)$/);
    return parts ? {type: parts[1], member: parts[2], file: parts[3], line: Number(parts[4])} : null;
  }

  function primary({application, placement, renderer}) {
    return application ?? placement ?? renderer;
  }

  function read(node) {
    const tokens = node.getAttribute("data-tessera-origin")?.split("|");
    if (tokens?.length !== 6) return null;
    const [application, renderer, dimensions, placement, caller, placementCaller] = tokens.map(site);
    const calls = {application, renderer, dimensions, placement, caller, placementCaller};
    return primary(calls) ? calls : null;
  }

  // The Java calls that made an element, or the nearest tracked ancestor as context.
  function origin(element) {
    const direct = read(element);
    if (direct) return {status: "tracked", ...direct, context: null};
    for (let node = element.parentElement; node; node = node.parentElement) {
      const calls = read(node);
      if (calls) {
        const name = node.localName + (node.id ? "#" + node.id : "");
        return {status: "unknown", context: {element: name, site: primary(calls)}};
      }
    }
    return {status: "unknown", context: null};
  }

  // The Java call that wrote a matched declaration. A deduplicated rule can have many writers.
  // Require the selected placement, property, direct selector and canonical CSS value to agree.
  function writer(element, match, property) {
    const writes = element.getAttribute("data-tessera-writes");
    if (!writes || !match.key || match.path.at(-1) !== "." + match.key ||
        !element.classList.contains(match.key)) return null;
    const [key, ...lines] = writes.split("\n");
    if (key !== match.key) return null;
    for (const line of lines) {
      const [name, value, token] = line.split("\t");
      if (name !== property) continue;
      const style = document.createElement("span").style;
      style.setProperty(name, value);
      if (style.getPropertyValue(name).trim() === match.value) return site(token);
    }
    return null;
  }

  return {origin, writer};
}
