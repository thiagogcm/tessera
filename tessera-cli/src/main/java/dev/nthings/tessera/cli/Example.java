package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

record Example(String example, String words, String guidance) {
  static final List<Example> TASKS =
      List.of(
          new Example(
              "Brush",
              "brush brushing linked selection zoom pan picking svg viewport drag sliders navigation endpoints",
              "Share TimeNavigation between the brush and TimeControls. Use endpoints"
                  + " for two labelled sliders with current readings. See BuildDemo for linked views."),
          new Example(
              "Monitor",
              "monitor live dashboard presets preset buckets timecontrols streaming stream rolling series refresh pause resume polling cadence regular cursor crosshair keyboard accessible rows roving focus seek anchored tooltip gap gaps latency plot frame gridlines legend linked range chart charts request requests distribution distributions histogram histograms percentile percentiles p95 heatmap heatmaps",
              "Use LiveSeries(source) with snapshots from RollingSeries(capacity, step, combine). Give SeriesOverview the"
                  + " same view and a tap preset in buckets. Pass overview::dragging to live.watch"
                  + " and bind live::toggle to pause or resume. Use step 1000 for"
                  + " one-second reports timestamped in milliseconds. Share live.cursor() across plots."
                  + " TimeCursor.seek(time) sets the keyboard target in the series time units"
                  + " without moving focus or pinning. Use cursor.link for an anchored tooltip"
                  + " and cursor.rows for a table with a single tab stop."
                  + " Pass view.visible() to SeriesPlot and TimeHeatmap to keep the same grid across gaps."),
          new Example(
              "Comparison",
              "comparison comparisons compare sparse periods period previous baseline delta changes align aligned series chart charts annotate annotations annotation event events anomaly",
              "Use regular(step).previous for adjacent periods. SeriesReference aligns equal"
                  + " durations. Use current.series().align(previous) to reach reports from either period"
                  + " by keyboard and in the table. TimePlot.annotation clips points and spans."),
          new Example(
              "Filters",
              "filters facetmenu facet menus dropdowns native options counts alternatives",
              "Keep one FacetMenu per single choice. Bind a labelled select to the current"
                  + " CrossFilter. Pass counts for the whole time window to show alternatives."),
          new Example(
              "Checkouts",
              "checkouts crossfilter cross filtering filter filters facet facets service error category latency bucket matching requests",
              "Classify each checkout once per facet. Apply the same CrossFilter to every"
                  + " reported second. Use counts for alternatives under the other facets."),
          new Example(
              "Waterfall",
              "waterfall interval timeline visualization chart axis scales ticks",
              "Use stable interval keys and a shared TimeWindow for bars and picking. See"
                  + " WaterfallDemo in tessera-browser-showcase for interactive brushing."),
          new Example(
              "Columns",
              "columns column widths width table tables datatable tablecolumn colgroup sort sorting order comparator header cell styling",
              "Use TableColumns.of with a stable row key. Sort on the original value, then format"
                  + " and style its cell. TableGrid handles spanning headers."),
          new Example(
              "Sorting",
              "sorting sortable livetable order table interactive reorder controls ascending descending",
              "Build the report from TableColumns on each render. Pass the current TableOrder"
                  + " to table and let LiveTable.of request the next order on click, Space or Enter."),
          new Example(
              "Samples",
              "samples accessible table tabular reading row rows",
              "Use a caption and scoped headers. Look up the exact report for each row so a missing report stays distinct from a zero."),
          new Example(
              "Diagnose",
              "diagnose diagnostic diagnostics validation error warning warnings editorial import origin heading",
              "Print Diagnostic.format() for the rule, source location and fix. Build the page"
                  + " inside SourceTracking.run to include Java line numbers. Scope Compiler.withWarning to a ContentOrigin shared with the importer."),
          new Example(
              "Listing",
              "listing copy clipboard wrap codeblock",
              "Use CodeControls for document buttons. Copy uses CodeBlock.source(). Use wrapped()"
                  + " on the block to start with wrapping enabled."),
          new Example(
              "Capture",
              "host capture snapshot wrapping",
              "Configure the host and bind refs before wrapping. A wrapper keeps the current child"
                  + " list and shares the child objects."),
          new Example(
              "Images",
              "images image generate resize responsive srcset candidates variants picture resolutions raster photo jpeg png",
              "Pass the original asset, sizes and target widths to ImageVariants.of. Publish"
                  + " variants.assets() with the site and use variants.image(alt) for the fallback"
                  + " and candidates. Named modules using generation need java.desktop."),
          new Example(
              "Crop",
              "image photo crop focal",
              "Apply styles to Image directly. Use element for refs and attributes. For a widget"
                  + " with multiple parts, see tessera api tabs."),
          new Example(
              "Preferences",
              "preferences preference media @media matchmedia motion reduced forced colors scheme dark",
              "Read matchesMedia on mount, then use onMediaChange for later changes."
                  + " Use Media.MOTION_SAFE in Java and CSS. Keep the system color preference"
                  + " separate from an explicit theme."),
          new Example(
              "Motion",
              "motion animation animations animationend animationcancel transition transitions transitionend transitioncancel keyframes cancel cancellation",
              "Match the element's own keyframes or transition property in end and cancel"
                  + " handlers. Use afterRender to check whether motion started. Finish once"
                  + " when it stops or reduced motion takes effect. See MotionDemo for reversals."),
          new Example(
              "Responsive",
              "responsive breakpoints container recipe presets compose scopeblock style button",
              "Put the container on an ancestor. Pass recipe::forSize to responsive. Compose"
                  + " document rules with ScopeBlock.andThen."),
          new Example(
              "Rail",
              "rail sidebar doclayout",
              "Pass a configured TableOfContents to the layout. Its parts stay inside the outline"
                  + " scope."),
          new Example(
              "Trail",
              "breadcrumb breadcrumbs trail separator",
              "Use decorative content for the separator. The final link is the current page."),
          new Example(
              "Workers",
              "workers worker offload background computation dedicated javascript module wasm import scripts",
              "Declare a ScriptModule with context.contributeWorker. In JavaScript await task.ready"
                  + " before sending. For the Java client see tessera examples show workerclient."),
          new Example(
              "WorkerClient",
              "workerclient worker browserworker workerevent messages messaging binary offload computation",
              "Send text or bytes immediately with BrowserServices.worker in a Live.effect."
                  + " Remove the effect to terminate the worker. Publish the sum module from"
                  + " tessera examples show workers. See WorkerDemo for a live sampler."),
          new Example(
              "Outline",
              "outline toc contents collapsible headings parent placement intoelement",
              "Wrap the nearest host with DocumentElement.of. Sections register their links during"
                  + " layout."),
          new Example(
              "Menu",
              "menu drawer modal dialog native command button.onclick",
              "Use the drawer's triggerButton for a native command. Configure it before"
                  + " placement."),
          new Example(
              "Counter",
              "counter live callback click onclick interaction backend button.onclick render rendering invalidate update afterrender previewframe",
              "Pass root.update(change) to onClick to render after a change."
                  + " See WidthDemo in tessera-browser-showcase for timer, previewFrame and"
                  + " afterRender examples."),
          new Example(
              "Remember",
              "remember storage localstorage sessionstorage persist persistence save settings preferences quota",
              "Use BrowserServices.localStorage() across visits or sessionStorage() in one tab."
                  + " Match Present, Missing and Failure before choosing a fallback."),
          new Example(
              "Metadata",
              "search metadata category keywords fetched indexed authored",
              "Attach the copy from withCategory with SiteRoute.withSearch. Style authored and"
                  + " indexed links independently."),
          new Example(
              "Inspect",
              "inspect explain trace source tree computed cascade",
              "Use PageTree for structure, Inspector.styles for Java writes and BrowserStyleReport for"
                  + " computed values. Use the Inspect example to compare them on a local page."),
          new Example(
              "Metric",
              "metric design system defaults overrides variants scopedcomponent builder",
              "Extend ScopedComponent for a fluent builder. Put optional presentation in"
                  + " defaultStyles and apply caller overrides with scopeStyles."),
          new Example(
              "Notice",
              "notice custom publish",
              "Declare parts on the component. Apply caller styles after defaults in"
                  + " configureScope."),
          new Example(
              "Tabs",
              "tabs tab navigation selected part parts owner",
              "Use parts owned by ContentTabs in scopeStyles. Refine the selected tab with"
                  + " SELECTED_TAB."),
          new Example(
              "Sizes",
              "sizes size publication published bytes largest embedded inline external payload wasm activation",
              "Use Compiler.compileWithSizes for a page or site. Files are listed largest first."
                  + " Embedded bytes are already in the HTML. Measure network transfer separately."),
          new Example(
              "Site",
              "site route routes link links pages navigation multipage self host fonts fontface unicode range subset preload",
              "Give each page a route. Compile the site together so the compiler checks local"
                  + " links across pages. List equivalent files on one FontFace. For script subsets,"
                  + " call withUnicodeRange on each separate face."),
          new Example(
              "Guide",
              "guide getting started starter publish theme",
              "Run tessera guide for the two-page example. Copy Guide.java into a Maven project"
                  + " and set site=example.Guide in tessera.properties to build your own site."),
          new Example(
              "Form",
              "form field select label hint validation invalid",
              "Wrap Select in Field to connect the control, label and hint. Use validation for"
                  + " a server error or error for browser validation."));

  String name() {
    return example.toLowerCase(Locale.ROOT);
  }

  String group() {
    return Example.class.getResource("/" + path("live")) != null ? "live" : "static";
  }

  String path() {
    return path(group());
  }

  private String path(String group) {
    return "examples/" + group + "/example/" + example + ".java";
  }

  record Summary(String name, List<String> types, String guidance, String group) {}

  private static final class Index {
    static final List<Summary> ITEMS = List.of(Packaged.read("examples.json", Summary[].class));
  }

  static List<Summary> summaries() {
    return Index.ITEMS;
  }

  private Summary summary() {
    return summaries().stream()
        .filter(item -> item.name().equals(name()))
        .findFirst()
        .orElseThrow();
  }

  record Source(String name, String path, String link, String guidance, String java) {}

  static Reply list() {
    var items = summaries();
    var text =
        items.stream()
            .map(t ->
                t.name()
                    + "  "
                    + t.types().stream()
                        .map(type -> type.substring(type.lastIndexOf('.') + 1))
                        .collect(Collectors.joining(", "))
                    + "  "
                    + t.guidance())
            .collect(Collectors.joining("\n"));
    return Reply.ok(items, text);
  }

  static Optional<Example> named(String name) {
    return TASKS.stream().filter(t -> t.name().equals(name)).findFirst();
  }

  static Optional<Reply> search(String query) {
    var words = query.toLowerCase(Locale.ROOT).strip();
    // Match CSS at-rules explicitly. A literal @counter must not select the counter example.
    var tokens = Arrays.asList(words.split("[^a-z0-9.@]+"));
    if (tokens.contains("journey")) {
      return Optional.of(Reference.journey());
    }
    if (tokens.contains("snapshot")) {
      boolean release = tokens.contains("build") || tokens.contains("release");
      if (release || tokens.contains("prepare") || tokens.contains("reuse")) {
        return Optional.of(Reference.snapshot(release));
      }
    }
    if (tokens.contains("inspect")) {
      if (tokens.contains("keyboard") || tokens.contains("focus")) {
        return Optional.of(Reference.inspect("--press", "Tab"));
      }
      if (tokens.contains("layout")) {
        return Optional.of(Reference.inspect("--selector", "main", "--layout"));
      }
      if (tokens.contains("accessibility")) {
        return Optional.of(Reference.inspect("--accessibility"));
      }
    }
    var best = new java.util.ArrayList<Example>();
    long score = 0;
    for (var task : TASKS) {
      if (task.name().equals(words)) {
        return Optional.of(task.suggest());
      }
      long hits = Arrays.stream(task.words.split(" ")).filter(tokens::contains).count();
      if (hits > score) {
        best.clear();
        score = hits;
      }
      if (hits > 0 && hits == score) {
        best.add(task);
      }
    }
    if (best.isEmpty()) {
      return Optional.empty();
    }
    if (best.size() == 1) {
      return Optional.of(best.getFirst().suggest());
    }
    var reply =
        Reply.ok(
            best.stream().map(Example::summary).toList(),
            best.stream()
                .map(t -> t.name() + "  " + t.guidance())
                .collect(Collectors.joining("\n")));
    for (var task : best) {
      reply = reply.then(Reply.command("examples", "show", task.name()));
    }
    return Optional.of(reply);
  }

  private Reply suggest() {
    return Reply.ok(summary(), name() + "  " + guidance)
        .then(Reply.command("examples", "show", name()))
        .then(Reply.command("examples", "check", name()));
  }

  static Reply show(String name) {
    if (name.equals("rejected")) {
      return source(
          name, "examples/rejected/Rejected.java", "Common Java errors and working replacements");
    }
    return named(name)
        .map(t ->
            source(name, t.path(), t.guidance()).then(Reply.command("examples", "check", name)))
        .orElseGet(() -> unknown(name));
  }

  private static Reply source(String name, String path, String guidance) {
    var source = new Source(name, path, Packaged.BUILD.link(path), guidance, Packaged.source(path));
    return Reply.ok(source, guidance + "\n" + source.link() + "\n\n" + source.java());
  }

  static Reply unknown(String name) {
    return Reply.fail(
        3,
        "example.notFound",
        "Unknown example " + name,
        List.of(Reply.command("examples", "list")));
  }
}
