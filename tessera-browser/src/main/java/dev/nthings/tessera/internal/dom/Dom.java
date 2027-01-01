package dev.nthings.tessera.internal.dom;

import dev.nthings.tessera.core.TagName;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Web Image interop stays here rather than in component contracts.
public final class Dom {

  private Dom() {}

  // Web Image converts strings but no typed arrays. Preserve all bytes, including zeroes.
  private static final String CHARACTERS =
      """
      const characters = buffer => {
        const bytes = ArrayBuffer.isView(buffer)
          ? new Uint8Array(buffer.buffer, buffer.byteOffset, buffer.byteLength)
          : new Uint8Array(buffer);
        let text = '';
        for (let at = 0; at < bytes.length; at += 8192)
          text += String.fromCharCode(...bytes.subarray(at, at + 8192));
        return text;
      };
      """;

  /// A document can host several independently compiled images. Each publishes only sites it uses.
  @JS.Coerce
  @JS(
      args = {"site"},
      value =
          """
          const sites = globalThis[Symbol.for('dev.nthings.tessera.sources')] ??= [];
          return sites.push(site) - 1;
          """)
  public static native int source(String site);

  @JS.Coerce
  @JS(
      args = {"id"},
      value =
          """
          const host = document.getElementById(id);
          if (!host) throw new Error('Missing Tessera mount host: ' + id);
          return host;
          """)
  public static native JSObject host(String id);

  /// Creates a detached element in the namespace of `tag`, so SVG children get SVG behavior.
  /// Strings are costly to pass, so an HTML element does not name its namespace.
  public static JSObject element(TagName tag) {
    return tag.namespace() == TagName.Namespace.HTML
        ? element(tag.tagName())
        : element(tag.namespace().uri(), tag.tagName());
  }

  @JS.Coerce
  @JS(
      args = {"tag"},
      value = "return document.createElement(tag);")
  private static native JSObject element(String tag);

  @JS.Coerce
  @JS(
      args = {"uri", "tag"},
      value = "return document.createElementNS(uri, tag);")
  private static native JSObject element(String uri, String tag);

  @JS.Coerce
  @JS(
      args = {"text"},
      value = "return document.createTextNode(text);")
  public static native JSObject text(String text);

  /// The path the site of this page is published under, or `""`. The compiler writes the attribute.
  @JS.Coerce
  @JS(
      args = {"attribute"},
      value = "return document.documentElement.getAttribute(attribute) ?? '';")
  public static native String basePath(String attribute);

  @JS("return document.createComment('');")
  public static native JSObject marker();

  @JS.Coerce
  @JS(
      args = {"node", "name", "value"},
      value = "node.setAttribute(name, value);")
  public static native void attribute(JSObject node, String name, String value);

  @JS.Coerce
  @JS(
      args = {"node", "name"},
      value = "node.removeAttribute(name);")
  public static native void removeAttribute(JSObject node, String name);

  @JS.Coerce
  @JS(
      args = {"node", "name", "value"},
      value = "node.style.setProperty(name, value);")
  public static native void setStyleProperty(JSObject node, String name, String value);

  // Let CSSOM convert the number directly, preserving subpixel precision during a drag.
  @JS.Coerce
  @JS(
      args = {"node", "name", "value"},
      value = "node.style.setProperty(name, String(value));")
  public static native void setStyleNumber(JSObject node, String name, double value);

  @JS.Coerce
  @JS(
      args = {"node", "name"},
      value = "node.style.removeProperty(name);")
  public static native void removeStyleProperty(JSObject node, String name);

  @JS.Coerce
  @JS(
      args = {"node", "text"},
      value = "node.nodeValue = text;")
  public static native void textValue(JSObject node, String text);

  @JS(
      args = {"parent", "node", "before"},
      value = "parent.insertBefore(node, before);")
  public static native void insert(JSObject parent, JSObject node, @Nullable JSObject before);

  @JS(
      args = {"parent", "first", "last", "before"},
      value =
          """
          if (first.parentNode === parent && last.nextSibling === before) return;
          const stop = last.nextSibling;
          for (let node = first; node !== stop;) {
            const next = node.nextSibling;
            if (parent.moveBefore && node.isConnected && parent.isConnected) {
              parent.moveBefore(node, before);
            } else {
              parent.insertBefore(node, before);
            }
            node = next;
          }
          """)
  public static native void moveRange(
      JSObject parent, JSObject first, JSObject last, @Nullable JSObject before);

  @JS(
      args = {"first", "last"},
      value =
          """
          const stop = last.nextSibling;
          for (let node = first; node !== stop;) {
            const next = node.nextSibling;
            node.remove();
            node = next;
          }
          """)
  public static native void removeRange(JSObject first, JSObject last);

  @JS(
      args = {"host"},
      value = "host.replaceChildren();")
  public static native void clear(JSObject host);

  /// Moves the children of `from` into `host`, replacing its content.
  @JS(
      args = {"host", "from"},
      value = "host.replaceChildren(...from.childNodes);")
  public static native void replaceChildren(JSObject host, JSObject from);

  /// The fallback content of `host` and where the reader is in it, for [#restoreFallback] or
  /// [#handOff]: its real nodes, including dirty native controls, the element in it that has focus,
  /// and, when the top of the viewport lies within `host`, the id of the first element with one
  /// that reaches below that edge, with its offset from it.
  @JS(
      args = {"host"},
      value =
          """
          const active = document.activeElement;
          const fallback = {nodes: [...host.childNodes],
                            focused: active !== host && host.contains(active) ? active : null,
                            anchor: '', offset: 0};
          const box = host.getBoundingClientRect();
          if (box.top < 0 && box.bottom > 0) {
            for (const element of host.querySelectorAll('[id]:not([id=""])')) {
              const edges = element.getBoundingClientRect();
              if (edges.bottom > 0) {
                fallback.anchor = element.id;
                fallback.offset = edges.top;
                break;
              }
            }
          }
          return fallback;
          """)
  public static native JSObject takeFallback(JSObject host);

  /// Puts the content [#takeFallback] returned back into `host`, with its focus.
  @JS(
      args = {"host", "fallback"},
      value =
          """
          host.replaceChildren(...fallback.nodes);
          fallback.focused?.focus({preventScroll: true});
          """)
  public static native void restoreFallback(JSObject host, JSObject fallback);

  /// Keeps the reader's place after `host` replaced the content [#takeFallback] returned: scrolls
  /// the window so the element with the anchor's id keeps its offset, ignoring `scroll-behavior`,
  /// then focuses the element with the focused element's id if focus fell back to the document. A
  /// missing counterpart changes nothing.
  @JS(
      args = {"host", "fallback"},
      value =
          """
          const find = id => id ? host.querySelector('#' + CSS.escape(id)) : null;
          const anchor = find(fallback.anchor);
          if (anchor) {
            const delta = anchor.getBoundingClientRect().top - fallback.offset;
            if (Math.abs(delta) >= 1) window.scrollBy({top: delta, behavior: 'instant'});
          }
          const active = document.activeElement;
          if (active === null || active === document.body || active === document.documentElement) {
            find(fallback.focused?.id)?.focus({preventScroll: true});
          }
          """)
  public static native void handOff(JSObject host, JSObject fallback);

  /// What the user changed on the fallback control `from`, as a [#captureControl] state of the
  /// newly created control `to` for [#restoreControl], or `null` when the two are different kinds
  /// of control. Only edits carry over: a value or checked flag that differs from the fallback's
  /// default, with the caret when the value carries over or already matches, and a select's choice
  /// that differs from its default, matched to `to`'s options by value. Unchanged properties keep
  /// `to`'s own state.
  @JS(
      args = {"from", "to"},
      value =
          """
          if (from.localName !== to.localName || from.type !== to.type) return null;
          if (to.localName === 'select') {
            const before = Array.from(from.options);
            let changed;
            if (from.multiple) {
              changed = before.some(option => option.selected !== option.defaultSelected);
            } else {
              const initial = before.findLast(option => option.defaultSelected)
                  ?? (from.size > 1 ? null : before.find(option => !option.disabled) ?? null);
              changed = (from.selectedOptions[0] ?? null) !== initial;
            }
            if (!changed) return null;
            const values = new Set(Array.from(from.selectedOptions, option => option.value));
            const options = Array.from(to.options);
            const selected = new Set(options.filter(option => values.has(option.value)));
            if (!to.multiple && selected.size === 0 && values.size > 0) return null;
            return {options: new Set(options), selected};
          }
          const value = from.value !== from.defaultValue ? from.value : to.value;
          const caret = value === from.value;
          return {value,
                  checked: from.checked !== from.defaultChecked ? from.checked : to.checked,
                  start: caret ? from.selectionStart : null, end: from.selectionEnd,
                  direction: from.selectionDirection};
          """)
  public static native @Nullable JSObject captureFallbackControl(JSObject from, JSObject to);

  /// Adopts a new constructed stylesheet into the document. Constructed sheets need no inline
  /// `<style>` element, so they work under a `style-src` policy without `'unsafe-inline'`.
  @JS(
      """
      const sheet = new CSSStyleSheet();
      document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];
      return sheet;
      """)
  public static native JSObject adoptStyleSheet();

  /// Removes a sheet [#adoptStyleSheet] returned from the document.
  @JS(
      args = {"sheet"},
      value =
          """
          document.adoptedStyleSheets = document.adoptedStyleSheets.filter(other => other !== sheet);
          """)
  public static native void dropStyleSheet(JSObject sheet);

  /// Appends `rule` and returns the inserted `CSSRule`. A rule the browser cannot parse is dropped,
  /// as in a parsed stylesheet, and yields `null`.
  @JS.Coerce
  @JS(
      args = {"sheet", "rule"},
      value =
          """
          try {
            return sheet.cssRules[sheet.insertRule(rule, sheet.cssRules.length)];
          } catch (error) {
            if (error instanceof DOMException && error.name === 'SyntaxError') return null;
            throw error;
          }
          """)
  public static native @Nullable JSObject insertRule(JSObject sheet, String rule);

  /// An empty set of `CSSRule`s for [#deleteRules].
  @JS("return new Set();")
  public static native JSObject ruleSet();

  /// Adds a rule returned by [#insertRule] to `rules`.
  @JS(
      args = {"rules", "rule"},
      value = "rules.add(rule);")
  public static native void addRule(JSObject rules, JSObject rule);

  /// Deletes every rule in `rules` from `sheet` in one pass; indices shift as rules come and go, so
  /// it walks from the end.
  @JS(
      args = {"sheet", "rules"},
      value =
          """
          const list = sheet.cssRules;
          for (let i = list.length - 1; i >= 0 && rules.size > 0; i--) {
            if (rules.delete(list[i])) sheet.deleteRule(i);
          }
          """)
  public static native void deleteRules(JSObject sheet, JSObject rules);

  @JS.Coerce
  @JS(
      args = {"node", "type", "capture", "passive", "once", "handler"},
      value =
          """
          const listener = event => handler(event);
          node.addEventListener(type, listener, {capture, passive, once});
          return () => node.removeEventListener(type, listener, {capture});
          """)
  public static native JSObject listen(
      JSObject node,
      String type,
      boolean capture,
      boolean passive,
      boolean once,
      Consumer<JSObject> handler);

  /// Bubble-phase listener without options, for the reconciler's own bookkeeping.
  public static JSObject listen(JSObject node, String type, Consumer<JSObject> handler) {
    return listen(node, type, false, false, false, handler);
  }

  /// Runs a cleanup returned by [#listen], [#timeout], [#interval], [#frame] or [#fetch].
  @JS(
      args = {"cleanup"},
      value = "cleanup();")
  public static native void release(JSObject cleanup);

  /// Runs `cleanup`, if any, like [#release]; returns `null` to clear the field that held it.
  public static @Nullable JSObject cancel(@Nullable JSObject cleanup) {
    if (cleanup != null) {
      release(cleanup);
    }
    return null;
  }

  /// Runs `work` in a later task; returns a cleanup for [#release].
  public static JSObject defer(Runnable work) {
    return timeout(0, work);
  }

  @JS.Coerce
  @JS(
      args = {"message"},
      value = "globalThis.reportError(new Error(message));")
  public static native void reportError(String message);

  @JS(
      args = {"event"},
      value = "event.preventDefault();")
  public static native void preventDefault(JSObject event);

  @JS(
      args = {"event"},
      value = "event.stopPropagation();")
  public static native void stopPropagation(JSObject event);

  @JS(
      args = {"event"},
      value = "event.stopImmediatePropagation();")
  public static native void stopImmediatePropagation(JSObject event);

  @JS.Coerce
  @JS(
      args = {"object", "name"},
      value = "return String(object[name] ?? '');")
  public static native String string(JSObject object, String name);

  @JS.Coerce
  @JS(
      args = {"object", "name"},
      value = "return object[name] ?? null;")
  public static native @Nullable JSObject object(JSObject object, String name);

  @JS.Coerce
  @JS(
      args = {"object", "name"},
      value = "return object[name] === true;")
  public static native boolean flag(JSObject object, String name);

  @JS.Coerce
  @JS(
      args = {"object", "name"},
      value = "return Number(object[name] ?? 0);")
  public static native double number(JSObject object, String name);

  // Firefox can change delta units if the first property read is a delta rather than deltaMode.
  @JS.Coerce
  @JS(
      args = {"event", "axis"},
      value = "void event.deltaMode; return Number(event[axis] ?? 0);")
  public static native double wheelDelta(JSObject event, String axis);

  @JS.Coerce
  @JS(
      args = {"node"},
      value = "return node.getBoundingClientRect();")
  public static native JSObject bounds(JSObject node);

  @JS.Coerce
  @JS(
      args = {"node", "x", "y"},
      value =
          """
          const screen = node.getScreenCTM?.();
          if (!screen) return null;
          // SVGMatrix lacks is2D and throws on singular inversion. DOMMatrix returns NaNs.
          const matrix = DOMMatrix.fromMatrix(screen);
          if (!matrix.is2D) return null;
          // Firefox can report identity for a collapsed SVG viewport.
          if (matrix.isIdentity && node instanceof SVGSVGElement) {
            const box = node.getBoundingClientRect();
            if (!box.width || !box.height) return null;
          }
          const p = new DOMPoint(x, y).matrixTransform(matrix.inverse());
          return Number.isFinite(p.x) && Number.isFinite(p.y) ? p : null;
          """)
  public static native @Nullable JSObject svgPoint(JSObject node, double x, double y);

  @JS.Coerce
  @JS(
      args = {"node", "id"},
      value = "node.setPointerCapture(id);")
  public static native void capturePointer(JSObject node, int id);

  @JS.Coerce
  @JS(
      args = {"node", "id"},
      value = "if(node.hasPointerCapture(id)) node.releasePointerCapture(id);")
  public static native void releasePointer(JSObject node, int id);

  @JS.Coerce
  @JS(
      args = {"node", "notify"},
      value =
          """
          const observer=new ResizeObserver(()=>notify());
          observer.observe(node,{box:'border-box'});
          return ()=>observer.disconnect();
          """)
  public static native JSObject observeSize(JSObject node, Runnable notify);

  @JS.Coerce
  @JS(
      args = {"node", "millis", "task", "leave"},
      value =
          """
          let intersects = false, visible = false, closed = false, timer = null;
          const doc = node.ownerDocument;
          const refresh = () => {
            const shown = intersects && !doc.hidden;
            if (visible === shown) return;
            visible = shown;
            if (shown) {
              if (millis > 0) timer = setInterval(() => task(), millis);
              task();
            } else {
              clearInterval(timer);
              leave();
            }
          };
          const observer = new IntersectionObserver(entries => {
            if (closed) return;
            intersects = entries.at(-1).isIntersecting;
            refresh();
          });
          doc.addEventListener('visibilitychange', refresh);
          observer.observe(node);
          return () => {
            observer.disconnect();
            closed = true;
            doc.removeEventListener('visibilitychange', refresh);
            clearInterval(timer);
          };
          """)
  public static native JSObject whileVisible(
      JSObject node, int millis, Runnable task, Runnable leave);

  @JS.Coerce
  @JS(
      args = {"query"},
      value = "return window.matchMedia(query);")
  public static native JSObject matchMedia(String query);

  @JS.Coerce
  @JS(
      args = {"node", "field", "name"},
      value =
          """
          return node.getAnimations().some(a =>
            a[field] === name && a.playState === 'running' &&
            a.effect?.target === node && !a.effect.pseudoElement);
          """)
  public static native boolean running(JSObject node, String field, String name);

  @JS.Coerce
  @JS(
      args = {"node"},
      value =
          """
          const hash=location.hash.slice(1);
          try { return decodeURIComponent(hash) === node.id; }
          catch { return hash === node.id; }
          """)
  public static native boolean fragmentTarget(JSObject node);

  @JS(
      args = {"node"},
      value = "location.hash=encodeURIComponent(node.id);")
  public static native void goToFragment(JSObject node);

  @JS("return window;")
  public static native JSObject window();

  // The entry we leave owns the return link. A fragment alone cannot distinguish two
  // visits or different links to the same task. Do not keep detached controls alive.
  @JS.Coerce
  @JS(
      args = {"region"},
      value =
          """
          const nav = window.navigation;
          if (!nav) return () => {};
          const doc = region.ownerDocument;
          const origins = new WeakMap();
          let frame;
          const change = event => {
            cancelAnimationFrame(frame);
            const here = nav.currentEntry;
            const from = event.from;
            if (!here?.url || !from?.url || !from.sameDocument || here.url === from.url ||
                here.url.split('#')[0] !== from.url.split('#')[0]) return;

            if (event.navigationType === 'push') {
              const link = doc.activeElement;
              if (region.contains(link) && link.matches('a[href]') && link.href === here.url) {
                origins.set(from, {node: new WeakRef(link), href: link.href});
              }
            } else if (event.navigationType === 'traverse' && here.index < from.index) {
              const origin = origins.get(here);
              if (!origin) return;
              const leaving = doc.activeElement;
              frame = requestAnimationFrame(() => {
                const link = origin.node.deref();
                if (!link || nav.currentEntry !== here || !region.contains(link) || link.href !== origin.href) return;
                const active = doc.activeElement;
                if (active === doc.body || active === doc.documentElement ||
                    (active === leaving && region.contains(active) && active.matches('a[href]'))) {
                  link.focus({preventScroll: true});
                }
              });
            }
          };
          nav.addEventListener('currententrychange', change);
          return () => {
            cancelAnimationFrame(frame);
            nav.removeEventListener('currententrychange', change);
          };
          """)
  public static native JSObject restoreFragmentFocus(JSObject region);

  /// Dispatches an `input` event on `node`, as the browser does after an edit.
  @JS(
      args = {"node"},
      value = "node.dispatchEvent(new InputEvent('input', {bubbles: true}));")
  public static native void dispatchInput(JSObject node);

  /// Closes open dialogs and hides open popovers beneath `host`, before it is emptied.
  @JS(
      args = {"host"},
      value =
          """
          for (const dialog of host.querySelectorAll('dialog[open]')) dialog.close();
          for (const popover of host.querySelectorAll(':popover-open')) popover.hidePopover();
          """)
  public static native void closeTransient(JSObject host);

  /// Sets the value of a form control unless it already has it.
  @JS.Coerce
  @JS(
      args = {"node", "value"},
      value = "if (node.value !== value) node.value = value;")
  public static native void value(JSObject node, String value);

  /// Sets the checked state of a checkbox or radio unless it already has it.
  @JS.Coerce
  @JS(
      args = {"node", "checked"},
      value = "if (node.checked !== checked) node.checked = checked;")
  public static native void checked(JSObject node, boolean checked);

  /// The form state of the current target of `event`, read in one call and decoded by
  /// [ControlCodec#state]: the checked and composing flags as `0` or `1`, then the value and each
  /// selected option's value (a select's options only), each as `<length>:<text>`. `null` when the
  /// target is not a form control or the dispatch has ended.
  @JS.Coerce
  @JS(
      args = {"event"},
      value =
          """
          const node = event.currentTarget;
          if (!['input', 'textarea', 'select'].includes(node?.localName)) return null;
          const text = value => value.length + ':' + value;
          let state = (node.checked === true ? '1' : '0') + (event.isComposing === true ? '1' : '0');
          state += text(String(node.value));
          if (node.options) {
            for (const option of node.options) if (option.selected) state += text(option.value);
          }
          return state;
          """)
  public static native @Nullable String controlState(JSObject event);

  /// Selects exactly the options of a multiple select whose values are in `values`, encoded by
  /// [ControlCodec#values], changing only options whose state differs.
  @JS.Coerce
  @JS(
      args = {"node", "values"},
      value =
          """
          const wanted = new Set();
          for (let at = 0; at < values.length;) {
            const colon = values.indexOf(':', at);
            const end = colon + 1 + Number(values.slice(at, colon));
            wanted.add(values.slice(colon + 1, end));
            at = end;
          }
          for (const option of node.options) {
            const selected = wanted.has(option.value);
            if (option.selected !== selected) option.selected = selected;
          }
          """)
  public static native void selectValues(JSObject node, String values);

  /// Reads actual state before DOM operations can change a control's value or selection.
  @JS(
      args = {"node"},
      value =
          """
          if (node.localName === 'select') {
            return {options: new Set(node.options), selected: new Set(node.selectedOptions)};
          }
          return {value: node.value, checked: node.checked,
                  start: node.selectionStart, end: node.selectionEnd, direction: node.selectionDirection};
          """)
  public static native JSObject captureControl(JSObject node);

  /// Restores only properties that become browser-owned. Selection follows option identity across
  /// moves. When a selected single option is removed, the browser chooses its usual fallback, and
  /// options added since the capture keep the selection their defaults gave them.
  @JS.Coerce
  @JS(
      args = {"node", "state", "keepValue", "keepChecked"},
      value =
          """
          if (state.selected) {
            const options = Array.from(node.options);
            if (node.multiple) {
              for (const option of options) {
                const selected = state.selected.has(option);
                if (state.options.has(option) && option.selected !== selected) {
                  option.selected = selected;
                }
              }
            } else {
              const index = options.findIndex(option => state.selected.has(option));
              if ((index >= 0 || (state.options.size > 0 && state.selected.size === 0))
                  && node.selectedIndex !== index) {
                node.selectedIndex = index;
              }
            }
            return;
          }
          if (keepChecked && node.checked !== state.checked) node.checked = state.checked;
          if (keepValue && node.value !== state.value) node.value = state.value;
          if (keepValue && state.start != null && node.selectionStart != null
              && (node.selectionStart !== state.start || node.selectionEnd !== state.end
                  || node.selectionDirection !== state.direction)) {
            node.setSelectionRange(state.start, state.end, state.direction);
          }
          """)
  public static native void restoreControl(
      JSObject node, JSObject state, boolean keepValue, boolean keepChecked);

  // --- Browser services ------------------------------------------------------------------------

  /// The element with `id` beneath `host`, or `null`; never an element of another root. Ids are
  /// unique across roots, so the document lookup normally finds it; the scoped query covers an
  /// element shadowed by the host or by host-page content with the same id.
  @JS.Coerce
  @JS(
      args = {"host", "id"},
      value =
          """
          const node = document.getElementById(id);
          if (node !== null && node !== host && host.contains(node)) return node;
          return host.querySelector('#' + CSS.escape(id));
          """)
  public static native @Nullable JSObject find(JSObject host, String id);

  @JS.Coerce
  @JS(args = "node", value = "node.scrollIntoView({block: 'nearest', inline: 'nearest'});")
  public static native void scrollIntoView(JSObject node);

  @JS(
      args = {"node"},
      value = "node.focus();")
  public static native void focus(JSObject node);

  /// Focuses `node` without scrolling, as closing a dialog returns focus.
  @JS(
      args = {"node"},
      value = "node.focus({preventScroll: true});")
  public static native void returnFocus(JSObject node);

  @JS("return document.activeElement;")
  public static native @Nullable JSObject activeElement();

  /// Whether `node` is no element with focus: `null`, or the document itself.
  @JS.Coerce
  @JS(
      args = {"node"},
      value = "return node == null || node === document.body || node === document.documentElement;")
  public static native boolean noFocus(@Nullable JSObject node);

  @JS.Coerce
  @JS(
      args = {"a", "b"},
      value = "return a === b;")
  public static native boolean same(@Nullable JSObject a, @Nullable JSObject b);

  /// Whether `node` supports `setSelectionRange`, which throws for inputs such as checkboxes.
  @JS.Coerce
  @JS(
      args = {"node"},
      value =
          """
          if (node instanceof HTMLTextAreaElement) return true;
          if (!(node instanceof HTMLInputElement)) return false;
          return node.selectionStart !== null;
          """)
  public static native boolean hasSelection(JSObject node);

  @JS.Coerce
  @JS(
      args = {"node", "start", "end"},
      value = "node.setSelectionRange(start, end);")
  public static native void setSelection(JSObject node, int start, int end);

  @JS(
      args = {"node"},
      value = "node.select();")
  public static native void selectAll(JSObject node);

  @JS(
      args = {"node"},
      value = "node.showModal();")
  public static native void showModal(JSObject node);

  @JS(
      args = {"node"},
      value = "node.show();")
  public static native void show(JSObject node);

  @JS(
      args = {"node"},
      value = "node.close();")
  public static native void closeDialog(JSObject node);

  /// Only an HTML source can be a popover invoker. SVG triggers use a named CSS anchor.
  @JS(
      args = {"node", "source"},
      value = "node.showPopover(source instanceof HTMLElement ? {source} : {});")
  public static native void showPopover(JSObject node, @Nullable JSObject source);

  @JS.Coerce
  @JS(
      args = {"node"},
      value = "return node.matches(':popover-open');")
  public static native boolean popoverOpen(JSObject node);

  @JS(
      args = {"node"},
      value = "node.hidePopover();")
  public static native void hidePopover(JSObject node);

  @JS.Coerce
  @JS(
      args = {"node"},
      value = "return node.togglePopover();")
  public static native boolean togglePopover(JSObject node);

  @JS.Coerce
  @JS(
      args = {"node"},
      value = "return node instanceof HTMLMediaElement;")
  public static native boolean isMedia(JSObject node);

  @JS.Coerce
  @JS(
      args = {"node", "playing", "failed"},
      value =
          "node.play().then(() => playing(), error => failed(error.name + ': ' + error.message));")
  public static native void play(JSObject node, Runnable playing, Consumer<Object> failed);

  @JS(
      args = {"node"},
      value = "node.pause();")
  public static native void pause(JSObject node);

  @JS.Coerce
  @JS(
      args = {"node", "seconds"},
      value = "node.currentTime = seconds;")
  public static native void seek(JSObject node, double seconds);

  @JS.Coerce
  @JS(
      args = {"node", "muted"},
      value = "node.muted = muted;")
  public static native void mute(JSObject node, boolean muted);

  /// Timers receive a plain function that calls the Java task: a coerced Java callable is not a
  /// `Function`, which timer wrappers (fake clocks, instrumentation) call through `apply`.
  @JS.Coerce
  @JS(
      args = {"millis", "task"},
      value =
          """
          const id = setTimeout(() => task(), millis);
          return () => clearTimeout(id);
          """)
  public static native JSObject timeout(int millis, Runnable task);

  @JS.Coerce
  @JS(
      args = {"millis", "task"},
      value =
          """
          const id = setInterval(() => task(), millis);
          return () => clearInterval(id);
          """)
  public static native JSObject interval(int millis, Runnable task);

  @JS.Coerce
  @JS(
      args = {"task"},
      value =
          """
          const id = requestAnimationFrame(() => task());
          return () => cancelAnimationFrame(id);
          """)
  public static native JSObject frame(Runnable task);

  /// Start the write within user activation. Even a throwing getter rejects asynchronously, after
  /// the owner has registered the task.
  @JS.Coerce
  @JS(
      args = {"text", "copied", "failed"},
      value =
          """
          const write = async () => {
            const clipboard = navigator.clipboard;
            if (typeof clipboard?.writeText !== 'function') throw new Error('Clipboard unavailable');
            return clipboard.writeText(text);
          };
          write().then(() => copied(), error => {
            let reason = 'Clipboard write failed';
            try {
              reason = String(error?.message ?? error ?? reason) || reason;
            } catch {
              // Even reading or converting a rejection reason can throw.
            }
            failed(reason);
          });
          """)
  public static native void copyText(String text, Runnable copied, Consumer<Object> failed);

  /// Even looking up a storage area can throw, for example in a sandbox with an opaque origin.
  @JS.Coerce
  @JS(
      args = {"area", "method", "key", "value"},
      value =
          """
          try {
            const store = window[area];
            const result = method === 'setItem' ? store.setItem(key, value) : store[method](key);
            return {missing: result === null, value: result};
          } catch (error) {
            const failure = {failed: true, name: '', message: 'Storage operation failed'};
            try {
              failure.name = String(error?.name ?? '');
              failure.message = String(error?.message ?? error ?? failure.message);
            } catch {
              // Preserve the failure even if its description is unreadable.
            }
            return failure;
          }
          """)
  public static native JSObject storage(
      String area, String method, String key, @Nullable String value);

  /// Fetches with a per-request controller; returns the abort cleanup for [#release]. An abort
  /// reports nothing, since only cancellation or disposal aborts. A `binary` body arrives as text
  /// with one character for each byte, because Web Image converts strings but no typed arrays.
  @JS.Coerce
  @JS(
      args = {"url", "binary", "completed", "failed"},
      value =
          CHARACTERS
              + """
              const controller = new AbortController();
              fetch(url, {signal: controller.signal})
                .then(async response => {
                  if (!response.ok) failed(response.status, await response.text());
                  else if (binary) completed(characters(await response.arrayBuffer()));
                  else completed(await response.text());
                })
                .catch(error => {
                  if (error.name !== 'AbortError') failed(0, String(error.message));
                });
              return () => controller.abort();
              """)
  public static native JSObject fetch(
      String url, boolean binary, Consumer<Object> completed, BiConsumer<Object, Object> failed);

  @JS.Coerce
  @JS(
      args = {"name", "ready", "numeric", "receive"},
      value =
          CHARACTERS
              + """
              let job;
              let active = true;
              let started = false;
              import('tessera:workers').then(({startWorker}) => {
                if (!active) return;
                job = startWorker(name);
                const worker = job.worker;
                worker.onmessage = ({data}) => {
                  if (!active) return;
                  if (numeric && data && typeof data === 'object') numeric(data);
                  else if (numeric) receive('DECODE', 'Expected a numerical result from worker '+name);
                  else if (typeof data === 'string') receive('text', data);
                  else if (data instanceof ArrayBuffer || ArrayBuffer.isView(data))
                    receive('bytes', characters(data));
                  else receive('DECODE', 'Expected text or binary data from worker ' + name);
                };
                worker.onmessageerror = () => {
                  if (active) receive('DECODE', 'Cannot decode message from worker ' + name);
                };
                worker.onerror = event => {
                  event.preventDefault();
                  // Before readiness the loader reports this error through job.ready.
                  if (active && started)
                    receive('RUNTIME', event.message || 'Worker ' + name + ' failed');
                };
                return job.ready;
              }).then(() => {
                if (active) {
                  started = true;
                  ready(job.worker);
                }
              }, error => {
                if (active) receive('STARTUP', String(error?.message || 'Cannot start worker ' + name));
              });
              return () => {
                active = false;
                if (job) {
                  job.worker.onmessage = job.worker.onerror = job.worker.onmessageerror = null;
                  job.terminate();
                }
              };
              """)
  public static native JSObject worker(
      String name,
      Consumer<JSObject> ready,
      @Nullable Consumer<JSObject> numeric,
      BiConsumer<Object, Object> receive);

  @JS.Coerce
  @JS(
      args = {"worker", "text", "binary"},
      value =
          """
          if (!binary) return worker.postMessage(text);
          const bytes = new Uint8Array(text.length);
          for (let i = 0; i < bytes.length; i++) bytes[i] = text.charCodeAt(i);
          worker.postMessage(bytes.buffer, [bytes.buffer]);
          """)
  public static native void post(JSObject worker, String text, boolean binary);

  // --- Cross-root identity ------------------------------------------------------------------

  /// Why `host` cannot take a new root, or `null`: it already holds one, lies inside one, or
  /// contains one. Reads the document, so it also sees roots of other compiled entries.
  @JS.Coerce
  @JS(
      args = {"host", "attribute"},
      value =
          """
          const selector = '[' + attribute + ']';
          if (host.hasAttribute(attribute)) return "already holds a browser root";
          const outer = host.parentElement && host.parentElement.closest(selector);
          if (outer) return "is inside browser root '" + outer.id + "'";
          const inner = host.querySelector(selector);
          if (inner) return "contains browser root '" + inner.id + "'";
          return null;
          """)
  public static native @Nullable String mountConflict(JSObject host, String attribute);

  /// Names an id among the newline-separated `ids` that an element outside `host` already uses, and
  /// that element's owner, or returns `null`. The document lookup returns only the first element
  /// with an id; ids whose first element is inside `host`, such as fallback content, are then
  /// checked together in one pass over every element with an id.
  @JS.Coerce
  @JS(
      args = {"host", "ids", "attribute"},
      value =
          """
          const owner = (id, element) => {
            const root = element.closest('[' + attribute + ']');
            return "DOM id '" + id + "' is already used by "
                + (root ? "browser root '" + root.id + "'" : 'the host page');
          };
          const shadowed = new Set();
          for (const id of ids.split('\\n')) {
            const first = id && document.getElementById(id);
            if (!first) continue;
            if (!host.contains(first)) return owner(id, first);
            shadowed.add(id);
          }
          if (shadowed.size === 0) return null;
          for (const element of document.querySelectorAll('[id]')) {
            if (shadowed.has(element.id) && !host.contains(element)) return owner(element.id, element);
          }
          return null;
          """)
  public static native @Nullable String foreignId(JSObject host, String ids, String attribute);
}
