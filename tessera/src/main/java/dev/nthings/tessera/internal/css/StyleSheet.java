package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Compiler-facing: the stylesheet of one page, site or live render. The compiler registers each
/// element's typed styles and each id scope, receiving the class name or scope key to emit, and
/// identical rules are deduplicated. [#render(Theme)] writes a document stylesheet with the layers
/// in the order of [#LAYER_ORDER].
///
/// A live backend that mounts views inside a host page uses the embedded output instead: it
/// declares [#LAYER_ORDER] once, inserts [#embeddedBaseRules(Theme)] once per mounted root and each
/// render's [#embeddedRules()], and marks the root's host element with [#ROOT_ATTRIBUTE] and
/// [#THEME_ATTRIBUTE]. Embedded rules apply beneath that host rather than to `:root` and `body`, so
/// mounting never restyles the rest of the page. Both outputs are written from the same registered
/// rules and the same reset and base rules, which take the root they apply beneath.
public final class StyleSheet {

  /// Backend-facing: the attribute marking the host element of an embedded root; the embedded reset
  /// and base rules apply beneath it.
  public static final String ROOT_ATTRIBUTE = "data-tessera-root";

  /// Backend-facing: the attribute selecting an embedded host's token values; its value is
  /// [#themeKey(Theme)].
  public static final String THEME_ATTRIBUTE = "data-tessera-theme";

  /// Backend-facing: the cascade layer order statement. An embedder keeps it ahead of every layered
  /// rule it inserts.
  public static final String LAYER_ORDER = "@layer reset, base, theme, components, utilities;";

  private static final String BASE = "base";
  private static final String COMPONENTS = "components";
  private static final String UTILITIES = "utilities";

  private static final String MOTION_SAFE = "@media " + Media.MOTION_SAFE.query() + "{";

  /// Compiler-facing: the rule that animates navigation between pages. [#render(Theme)] includes
  /// it. A page that links its stylesheet also holds this rule itself: Chromium can cancel the
  /// transition into a page whose module scripts run before a late stylesheet applies.
  public static final String PAGE_TRANSITION = MOTION_SAFE + "@view-transition{navigation:auto}}";

  /// Backend-facing: one self-contained rule of this stylesheet, in `layer` or outside every layer
  /// when it is null. Its `key` is short and identifies `text` (a class name for element rules, and
  /// a selector, property name or the rule itself for the others), so an embedder can compare
  /// renders by key and read [#css()] only for rules it does not hold.
  public record Rule(String key, @Nullable String layer, String text, boolean verbatim) {

    /// The rule wrapped in its cascade layer; built on each call.
    public String css() {
      return layer == null ? text : "@layer " + layer + "{" + text + "}";
    }
  }

  /// The registered rules by key, in first-registration order.
  private final Map<String, Rule> rules = new LinkedHashMap<>();

  /// The scopes of the components whose placements all have the same styles.
  private final Map<Class<?>, SharedScope> shared = new HashMap<>();

  /// A scope with the rules it registered: the keyframes it uses, then its own.
  private record SharedScope(RegisteredScope scope, List<Rule> rules) {}

  /// One entry per placement, even when the emitted rule already exists.
  private final List<StyleReport.Block> inspected = new ArrayList<>(0);

  private void observe(String layer, String key, Location owner, CssAccess.Body body) {
    if (!body.rules().isEmpty()) {
      inspected.add(new StyleReport.Block(layer, key, owner, body.rules()));
    }
  }

  /// The declarations seen while inspecting this page, grouped in cascade layer order.
  public StyleReport report(Theme theme, List<Diagnostic> warnings) {
    var blocks = new ArrayList<StyleReport.Block>();
    inspected.stream().filter(block -> block.layer().equals(BASE)).forEach(blocks::add);
    blocks.add(
        new StyleReport.Block("theme", ":root", Location.ROOT, CssAccess.get().themeRules(theme)));
    for (var layer : List.of(COMPONENTS, UTILITIES)) {
      inspected.stream().filter(block -> block.layer().equals(layer)).forEach(blocks::add);
    }
    return new StyleReport(LAYER_ORDER, blocks, warnings);
  }

  /// The rules of an earlier stylesheet, reused instead of serializing again.
  private final Map<String, Rule> reused;

  /// The shared scopes of that stylesheet, reused instead of configuring them again.
  private final Map<Class<?>, SharedScope> reusedScopes;

  /// Creates an empty stylesheet.
  public StyleSheet() {
    this.reused = Map.of();
    this.reusedScopes = Map.of();
  }

  /// Backend-facing: creates an empty stylesheet for the render after `previous`'s, which reuses
  /// every rule and shared scope of `previous` that is registered again. Element and scope keys are
  /// structural hashes of the styles a rule serializes, so an equal key means equal text. Only
  /// `previous`'s own rules are referenced, not those it reused from its predecessor, so a chain of
  /// renders keeps one render's rules alive.
  public StyleSheet(StyleSheet previous) {
    this.reused = previous.rules;
    this.reusedScopes = previous.shared;
  }

  /// Compiler-facing: registers an element's style and returns the `u-` class that references its
  /// rule, or null for an unstyled element. The rule holds the style's plain declarations and nests
  /// its conditional ones, so their order inside it settles the cascade. The class is named by a
  /// structural hash of the style, and the rule is serialized only the first time this stylesheet
  /// sees it, unless the stylesheet it reuses built it. The keyframes the style uses are registered
  /// too, and `themes` receives each theme it sets, for the backend to check.
  public @Nullable String registerElement(
      Declarations style,
      Location owner,
      Consumer<Theme> themes,
      @Nullable SourceAttributes sources) {
    var body = CssAccess.get().element(style, uses(themes));
    if (body == null) {
      return null;
    }
    var className = "u-" + body.hash();
    if (sources != null && !body.rules().isEmpty()) {
      sources.declarations(className, body.rules());
    }
    if (!WebImageCapture.enabled()) {
      observe(UTILITIES, className, owner, body);
    }
    register(className, UTILITIES, () -> "." + className + "{" + body.css().get() + "}");
    return className;
  }

  /// Compiler-facing: a registered scope. `key` is its `data-scope` value, and `placesRoot` and
  /// `placesContent` are those of its [CssAccess.ScopeRules].
  public record RegisteredScope(String key, boolean placesRoot, boolean placesContent) {}

  /// Compiler-facing: registers the styles of a scope named `scopeName`, which `configure` writes
  /// into a fresh `ScopeStyle`. Its key is `<scopeName>-<hash>`, where the hash is structural, so a
  /// scope already registered here is not serialized again. Identical scopes share one `@scope`
  /// block, and stylesheets from different pages merge without conflicts. A scope without scoped
  /// styles keeps the bare (sanitized) name as its scope boundary. Throws IllegalArgumentException
  /// if `scopeName` is empty. `themes` receives each theme the styles set.
  ///
  /// `component` is the one whose placements all have this name and these styles, or null. Its
  /// styles are configured once here, or taken from the stylesheet this one reuses, except while
  /// inspecting, when each placement is reported.
  public RegisteredScope registerScope(
      String scopeName,
      @Nullable Class<?> component,
      Location owner,
      ScopeBlock configure,
      Consumer<Theme> themes) {
    var known = component == null ? null : sharedScope(component);
    if (known != null) {
      return known;
    }
    var safeType = Identifiers.sanitize(scopeName);
    var registeredRules = new ArrayList<Rule>(1);
    var scope = CssAccess.get().scope(configure, uses(themes, registeredRules::add));
    var body = scope.body();
    if (body == null) {
      return new RegisteredScope(safeType, false, false);
    }
    var scopeKey = safeType + "-" + body.hash();
    observe(COMPONENTS, scopeKey, owner, body);
    var selector = "[data-scope=\"" + scopeKey + "\"]";
    var rule =
        register(
            selector,
            COMPONENTS,
            body.verbatim(),
            () ->
                "@scope (" + selector + ") to (:scope [data-scope] > *){" + body.css().get() + "}");
    var registered = new RegisteredScope(scopeKey, scope.placesRoot(), scope.placesContent());
    if (component != null && body.rules().isEmpty()) {
      registeredRules.add(rule);
      shared.put(component, new SharedScope(registered, List.copyOf(registeredRules)));
    }
    return registered;
  }

  /// The scope registered for `component` here or, with its rules registered again, in the
  /// stylesheet this one reuses. Its themes were checked when it was configured.
  private @Nullable RegisteredScope sharedScope(Class<?> component) {
    var known = shared.get(component);
    if (known == null) {
      known = reusedScopes.get(component);
      if (known == null) {
        return null;
      }
      known.rules().forEach(rule -> rules.putIfAbsent(rule.key(), rule));
      shared.put(component, known);
    }
    return known.scope();
  }

  /// Compiler-facing: registers the rules of a whole document, which `configure` writes into a
  /// fresh `ScopeStyle` whose root is the `<html>` element. They stay outside every scope, in the
  /// base layer, so component and element styles win over them. `themes` receives each theme they
  /// set.
  public void registerDocument(ScopeBlock configure, Consumer<Theme> themes) {
    var body = CssAccess.get().document(configure, uses(themes));
    if (body != null) {
      var key = "document-" + body.hash();
      observe(BASE, key, Location.ROOT, body);
      register(key, BASE, body.css());
    }
  }

  private CssAccess.Uses uses(Consumer<Theme> themes) {
    return uses(themes, _ -> {});
  }

  /// Registers the keyframes a style uses, and passes on their rules and its themes.
  private CssAccess.Uses uses(Consumer<Theme> themes, Consumer<Rule> registered) {
    return new CssAccess.Uses() {
      @Override
      public void keyframes(String rule) {
        registered.accept(register(rule, BASE, false, () -> rule));
      }

      @Override
      public void theme(Theme theme) {
        themes.accept(theme);
      }
    };
  }

  /// Compiler-facing: records a view transition class whose group uses the shared 0.35s timing. The
  /// compiler passes the class of a `TransitionKey`, which the key has already validated, so it is
  /// emitted as given.
  public void registerTransitionClass(String transitionClass) {
    var selector = "::view-transition-group(*." + transitionClass + ")";
    register(
        selector,
        BASE,
        () ->
            MOTION_SAFE
                + selector
                + "{animation-duration:0.35s;"
                + "animation-timing-function:cubic-bezier(0.2,0,0,1)}}");
  }

  /// Backend-facing: writes into `into` the declarations a live backend registers for an element's
  /// `live` styles. Each plain declaration of `live` reads its value from a `--tl-<property>`
  /// custom property, so the written declarations, and the rule registered for them, stay the same
  /// however the values change. Returns every custom property the backend sets on the element, with
  /// its current value: the generated ones and `live`'s own custom properties. Embedded output
  /// declares the generated properties non-inheriting, so changing one restyles only its element.
  public Map<String, String> registerLive(Declarations live, Declarations into) {
    var values = new LinkedHashMap<String, String>();
    CssAccess.get().writeLiveShape(live, into, values, this::registerLiveProperty);
    return values;
  }

  /// Registers the inherited percentage `name`, a custom property with its dashes, at `0%` until a
  /// script sets it.
  public void registerPercentage(String name) {
    register(
        name,
        null,
        () -> "@property " + name + "{syntax:\"<percentage>\";inherits:true;initial-value:0%}");
  }

  private void registerLiveProperty(String name) {
    register(name, null, () -> "@property " + name + "{syntax:\"*\";inherits:false}");
  }

  /// Registers the rule `text` writes in `layer` under `key`, unless this stylesheet already holds
  /// that key, reusing the earlier stylesheet's rule when it has one.
  private void register(String key, @Nullable String layer, Supplier<String> text) {
    register(key, layer, false, text);
  }

  private Rule register(
      String key, @Nullable String layer, boolean verbatim, Supplier<String> text) {
    return rules.computeIfAbsent(
        key,
        _ -> {
          var previous = reused.get(key);
          return previous != null ? previous : new Rule(key, layer, text.get(), verbatim);
        });
  }

  /// Compiler-facing: the root-relative image URLs these rules load, each with the first rule that
  /// names it. URLs in authored CSS text are not included.
  public Map<String, Rule> imageUrls() {
    var urls = new LinkedHashMap<String, Rule>();
    for (var rule : rules.values()) {
      CssUrls.rootRelative(rule.text()).forEach(url -> urls.putIfAbsent(url, rule));
    }
    return urls;
  }

  /// Compiler-facing: the root-relative image URLs the tokens of `theme` load, for
  /// [#render(Theme)].
  public static List<String> imageUrls(Theme theme) {
    return CssUrls.rootRelative(CssAccess.get().themeTokens(theme));
  }

  /// Compiler-facing: merges another stylesheet's rules into this one, keeping first-registration
  /// order.
  public void mergeFrom(StyleSheet other) {
    other.rules.forEach(rules::putIfAbsent);
    if (!other.inspected.isEmpty()) {
      inspected.addAll(other.inspected);
    }
  }

  /// Compiler-facing: renders the complete stylesheet, with `theme`'s tokens as the `:root` custom
  /// properties in `@layer theme`.
  public String render(Theme theme) {
    var css = new StringBuilder(2048);
    css.append(LAYER_ORDER)
        .append("\n@layer reset{")
        .append(resetRules(null, theme.colorScheme()))
        .append("}\n@layer base{")
        .append(PAGE_TRANSITION)
        .append(MOTION_SAFE)
        .append("::view-transition-old(root),::view-transition-new(root){animation-duration:0.2s}}")
        .append(baseRules(null))
        .append(rulesIn(BASE))
        .append("}\n@layer theme{:root{")
        .append(CssAccess.get().themeTokens(theme))
        .append("}}\n")
        .append(rulesIn(null));
    return appendLayers(css);
  }

  private String appendLayers(StringBuilder css) {
    for (var layer : List.of(COMPONENTS, UTILITIES)) {
      var registered = rulesIn(layer);
      if (!registered.isEmpty()) {
        css.append("@layer ").append(layer).append('{').append(registered).append("}\n");
      }
    }
    return css.toString();
  }

  /// Common CSS and one (possibly empty) suffix per route, in the input order.
  public record Split(String shared, List<String> routes) {}

  /// Split the merged sheet without parsing CSS. Base rules, property registrations, keyframes and
  /// document transitions stay global. Every route gets verbatim blocks because they may declare
  /// names used elsewhere. Within each layer only a common prefix can be factored out without
  /// moving a later shared rule before a route's own rules.
  public Split split(Theme theme, List<StyleSheet> pages) {
    var shared = new StyleSheet();
    var suffixes = new ArrayList<StyleSheet>(pages.size());
    var owners = new HashMap<String, List<StyleSheet>>();
    for (var page : pages) {
      var suffix = new StyleSheet();
      suffixes.add(suffix);
      for (var rule : page.rules.values()) {
        if (COMPONENTS.equals(rule.layer()) || UTILITIES.equals(rule.layer())) {
          owners.computeIfAbsent(rule.key(), _ -> new ArrayList<>()).add(suffix);
        }
      }
    }
    // Walk in merged order once, visiting only the pages that use each rule.
    var splitLayers = new HashSet<String>();
    for (var rule : rules.values()) {
      var targets = rule.verbatim() ? suffixes : owners.get(rule.key());
      var layer = rule.layer();
      if (targets == null
          || layer == null
          || (targets.size() == pages.size() && !splitLayers.contains(layer))) {
        shared.rules.put(rule.key(), rule);
      } else {
        splitLayers.add(layer);
        for (var target : targets) {
          target.rules.put(rule.key(), rule);
        }
      }
    }
    return new Split(
        shared.render(theme),
        suffixes.stream().map(sheet -> sheet.appendLayers(new StringBuilder())).toList());
  }

  /// The text of the rules registered in `layer`, or outside every layer when it is null, in
  /// first-registration order.
  private String rulesIn(@Nullable String layer) {
    var text = new StringBuilder();
    for (var rule : rules.values()) {
      if (Objects.equals(layer, rule.layer())) {
        text.append(rule.text());
      }
    }
    return text.toString();
  }

  /// Backend-facing: the reset, base and theme rules of a root embedded in a host page rather than
  /// of a whole document, one rule per entry. They depend only on `theme`, so an embedder inserts
  /// them once per mounted root, after [#LAYER_ORDER] and alongside each render's
  /// [#embeddedRules()]. They select [#ROOT_ATTRIBUTE] and [#THEME_ATTRIBUTE] hosts instead of
  /// `:root` and `body`.
  public static List<String> embeddedBaseRules(Theme theme) {
    var host = "[" + ROOT_ATTRIBUTE + "]";
    var declarations = CssAccess.get().embeddedTheme(theme);
    var selector = "[" + THEME_ATTRIBUTE + "=\"" + themeKey(declarations) + "\"]";
    return List.of(
        "@layer reset{" + resetRules(host, theme.colorScheme()) + "}",
        "@layer base{" + baseRules(host) + "}",
        "@layer theme{" + selector + "{" + declarations + "}}");
  }

  /// Backend-facing: the rules registered here, for a root embedded with
  /// [#embeddedBaseRules(Theme)]. Each entry is one self-contained rule wrapped in its layer, so an
  /// embedder can insert, deduplicate and retain them individually across renders and roots.
  /// Cross-document navigation transitions are omitted; live property registrations come as
  /// `@property` rules.
  public List<Rule> embeddedRules() {
    return List.copyOf(rules.values());
  }

  /// The reset rules beneath `host`, an embedded root's selector, or of the whole document when
  /// `host` is null.
  private static String resetRules(@Nullable String host, ColorScheme scheme) {
    var colorScheme = scheme.toCss();
    var root =
        host == null
            ? ":root{interpolate-size:allow-keywords;color-scheme:"
                + colorScheme
                + ";scrollbar-gutter:stable}"
                // A chosen scheme, as `components.ColorSchemeToggle` sets it.
                + (scheme == ColorScheme.LIGHT_DARK
                    ? ":root[data-color-scheme=light]{color-scheme:light}"
                        + ":root[data-color-scheme=dark]{color-scheme:dark}"
                    : "")
            : host + "{interpolate-size:allow-keywords}";
    var boxes =
        within(host, "*")
            + ","
            + within(host, "*::before")
            + ","
            + within(host, "*::after")
            + "{box-sizing:border-box;margin:0;padding:0}";
    var media = within(host, "img,svg,video") + "{max-inline-size:100%;block-size:auto}";
    // The browser spaces matrix cells and fraction bars by padding.
    var math = within(host, "mfrac,mtd") + "{padding:revert}";
    return root + boxes + media + math;
  }

  /// The base rules beneath `host`, an embedded root's selector, or of the whole document when
  /// `host` is null.
  private static String baseRules(@Nullable String host) {
    return (host == null ? "body" : host)
        + "{font-family:"
        + Tokens.FONT_BODY.toCss()
        + ";font-size:"
        + Tokens.FONT_SIZE_MD.toCss()
        + ";background:"
        + Tokens.SURFACE_CANVAS.toCss()
        + ";color:"
        + Tokens.TEXT_PRIMARY.toCss()
        + ";line-height:"
        + Tokens.LINE_HEIGHT_BODY.toCss()
        // A long word, such as a URL, breaks at the edge of its box instead of widening the page.
        + ";overflow-wrap:break-word}"
        + within(host, "button,input,select,textarea")
        // Browsers reset the font of form controls. Size and weight stay with each component.
        + "{font-family:inherit;font-stretch:inherit;font-optical-sizing:inherit;"
        + "font-variation-settings:inherit;font-feature-settings:inherit}"
        + within(host, "code,kbd,samp,pre")
        + "{font-family:"
        + Tokens.FONT_MONO.toCss()
        + ";font-size:1em}"
        + within(host, "dialog")
        + "{margin:auto;overscroll-behavior:contain}"
        // The phrase a text fragment link leads to, which forced colors mark on their own.
        + (host == null
            ? "@media (forced-colors:none){::target-text{background-color:"
                + Tint.HIGHLIGHT.fill(Tone.ACCENT).toCss()
                + ";color:currentColor}}"
            : "");
  }

  /// `selectors` as they apply beneath `host`, or as given for a whole document.
  private static String within(@Nullable String host, String selectors) {
    if (host == null) {
      return selectors;
    }
    return host + " " + (selectors.indexOf(',') < 0 ? selectors : ":is(" + selectors + ")");
  }

  /// Backend-facing: a content-addressed key of `theme`'s values, the [#THEME_ATTRIBUTE] value of
  /// an embedded host. Equal themes have equal keys.
  public static String themeKey(Theme theme) {
    return themeKey(CssAccess.get().embeddedTheme(theme));
  }

  private static String themeKey(String declarations) {
    return "t-" + Fnv1a64.toBase36Hash(Fnv1a64.updateChars(Fnv1a64.OFFSET_BASIS, declarations));
  }
}
