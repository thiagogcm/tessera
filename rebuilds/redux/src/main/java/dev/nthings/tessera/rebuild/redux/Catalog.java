package dev.nthings.tessera.rebuild.redux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// Routes, titles, and the Redux docs sidebar. Stub pages keep chrome links local.
final class Catalog {
  public record Page(String path, String title, String heading, String navLabel, String category) {}

  public sealed interface Node {
    public record Link(String href, String label) implements Node {}

    public record Category(String label, String href, List<Node> items) implements Node {
      boolean contains(String path) {
        if (href.equals(path)) {
          return true;
        }
        for (var item : items) {
          if (item instanceof Link link && link.href.equals(path)) {
            return true;
          }
          if (item instanceof Category nested && nested.contains(path)) {
            return true;
          }
        }
        return false;
      }
    }
  }

  static final String HOME = "/";
  static final String GETTING_STARTED = "/introduction/getting-started";
  static final String LIVE = "https://redux.js.org";

  static final List<Page> PAGES = pages();
  static final Map<String, Page> BY_PATH = index(PAGES);
  static final List<Node> SIDEBAR = sidebar();
  static final List<Page> DOC_ORDER = docOrder();

  private Catalog() {}

  static Optional<Page> page(String path) {
    var normalized = normalize(path);
    var exact = BY_PATH.get(normalized);
    if (exact != null) {
      return Optional.of(exact);
    }
    for (var entry : BY_PATH.entrySet()) {
      if (entry.getKey().equalsIgnoreCase(normalized)) {
        return Optional.of(entry.getValue());
      }
    }
    return Optional.empty();
  }

  static String href(String path) {
    var normalized = normalize(path);
    return normalized.equals("/") ? "/" : normalized + "/";
  }

  static String normalize(String path) {
    if (path.endsWith("/") && path.length() > 1) {
      return path.substring(0, path.length() - 1);
    }
    return path;
  }

  static boolean isDocs(String path) {
    var page = BY_PATH.get(normalize(path));
    return page != null && !page.path.equals(HOME) && page.category.equals("Docs");
  }

  private static Map<String, Page> index(List<Page> pages) {
    var map = new LinkedHashMap<String, Page>();
    for (var page : pages) {
      map.put(page.path, page);
    }
    return Map.copyOf(map);
  }

  private static List<Page> pages() {
    var pages = new ArrayList<Page>();
    pages.add(page(HOME, "Redux", "Redux", "Home", "Home"));
    addDocs(pages);
    pages.add(page("/toolkit", "Redux Toolkit", "Redux Toolkit", "Redux Toolkit", "Libraries"));
    pages.add(
        page(
            "/toolkit/introduction/getting-started",
            "Getting Started with Redux Toolkit",
            "Getting Started with Redux Toolkit",
            "Redux Toolkit",
            "Libraries"));
    pages.add(page("/react-redux", "React Redux", "React Redux", "React Redux", "Libraries"));
    pages.add(
        page(
            "/react-redux/introduction/getting-started",
            "Getting Started with React Redux",
            "Getting Started with React Redux",
            "React Redux",
            "Libraries"));
    pages.add(page("/reselect", "Reselect", "Reselect", "Reselect", "Libraries"));
    pages.add(
        page(
            "/reselect/introduction/getting-started",
            "Getting Started with Reselect",
            "Getting Started with Reselect",
            "Reselect",
            "Libraries"));
    return List.copyOf(pages);
  }

  private static void addDocs(List<Page> pages) {
    pages.add(
        page(
            GETTING_STARTED,
            "Getting Started with Redux",
            "Getting Started with Redux",
            "Getting Started with Redux",
            "Docs"));
    doc(pages, "/introduction/installation", "Installation", "Installation");
    doc(
        pages,
        "/introduction/why-rtk-is-redux-today",
        "Why Redux Toolkit is How To Use Redux Today",
        "Why Redux Toolkit is How To Use Redux Today");
    doc(pages, "/introduction/core-concepts", "Core Concepts", "Core Concepts");
    doc(pages, "/introduction/learning-resources", "Learning Resources", "Learning Resources");
    doc(pages, "/introduction/ecosystem", "Ecosystem", "Ecosystem");
    doc(pages, "/introduction/examples", "Examples", "Examples");
    doc(pages, "/tutorials/index", "Redux Tutorials Index", "Tutorials Index");
    doc(pages, "/tutorials/quick-start", "Redux Quick Start", "Quick Start");
    doc(
        pages,
        "/tutorials/essentials/part-1-overview-concepts",
        "Redux Essentials, Part 1: Redux Overview and Concepts",
        "Redux Overview and Concepts");
    doc(
        pages,
        "/tutorials/essentials/part-2-app-structure",
        "Redux Essentials, Part 2: Redux Toolkit App Structure",
        "Redux Toolkit App Structure");
    doc(
        pages,
        "/tutorials/essentials/part-3-data-flow",
        "Redux Essentials, Part 3: Basic Redux Data Flow",
        "Basic Redux Data Flow");
    doc(
        pages,
        "/tutorials/essentials/part-4-using-data",
        "Redux Essentials, Part 4: Using Redux Data",
        "Using Redux Data");
    doc(
        pages,
        "/tutorials/essentials/part-5-async-logic",
        "Redux Essentials, Part 5: Async Logic and Data Fetching",
        "Async Logic and Data Fetching");
    doc(
        pages,
        "/tutorials/essentials/part-6-performance-normalization",
        "Redux Essentials, Part 6: Performance, Normalizing Data, and Reactive Logic",
        "Performance, Normalizing Data, and Reactive Logic");
    doc(
        pages,
        "/tutorials/essentials/part-7-rtk-query-basics",
        "Redux Essentials, Part 7: RTK Query Basics",
        "RTK Query Basics");
    doc(
        pages,
        "/tutorials/essentials/part-8-rtk-query-advanced",
        "Redux Essentials, Part 8: RTK Query Advanced Patterns",
        "RTK Query Advanced Patterns");
    doc(
        pages,
        "/tutorials/fundamentals/part-1-overview",
        "Redux Fundamentals, Part 1: Redux Overview",
        "Redux Overview");
    doc(
        pages,
        "/tutorials/fundamentals/part-2-concepts-data-flow",
        "Redux Fundamentals, Part 2: Concepts and Data Flow",
        "Redux Concepts and Data Flow");
    doc(
        pages,
        "/tutorials/fundamentals/part-3-state-actions-reducers",
        "Redux Fundamentals, Part 3: State, Actions, and Reducers",
        "State, Actions, and Reducers");
    doc(pages, "/tutorials/fundamentals/part-4-store", "Redux Fundamentals, Part 4: Store", "Store");
    doc(
        pages,
        "/tutorials/fundamentals/part-5-ui-react",
        "Redux Fundamentals, Part 5: UI and React",
        "UI and React");
    doc(
        pages,
        "/tutorials/fundamentals/part-6-async-logic",
        "Redux Fundamentals, Part 6: Async Logic and Data Fetching",
        "Async Logic and Data Fetching");
    doc(
        pages,
        "/tutorials/fundamentals/part-7-standard-patterns",
        "Redux Fundamentals, Part 7: Standard Redux Patterns",
        "Standard Redux Patterns");
    doc(
        pages,
        "/tutorials/fundamentals/part-8-modern-redux",
        "Redux Fundamentals, Part 8: Modern Redux with Redux Toolkit",
        "Modern Redux with Redux Toolkit");
    doc(pages, "/tutorials/videos", "Recommended Videos", "Videos");
    doc(pages, "/usage", "Usage Guides", "Usage Guides Index");
    doc(pages, "/usage/configuring-your-store", "Configuring Your Store", "Configuring Your Store");
    doc(pages, "/usage/nextjs", "Redux Toolkit Setup with Next.js", "Setup with Next.js");
    doc(pages, "/usage/code-splitting", "Code Splitting", "Code Splitting");
    doc(pages, "/usage/server-rendering", "Server Rendering", "Server Rendering");
    doc(
        pages,
        "/usage/isolating-redux-sub-apps",
        "Isolating Redux Sub-Apps",
        "Isolating Redux Sub-Apps");
    doc(pages, "/usage/migrating-to-modern-redux", "Migrating to Modern Redux", "Migrating to Modern Redux");
    doc(
        pages,
        "/usage/migrations/migrating-rtk-2",
        "Migrating to RTK 2.0 and Redux 5.0",
        "Migrating to RTK 2.0 and Redux 5.0");
    doc(pages, "/usage/usage-with-typescript", "Usage with TypeScript", "Usage With TypeScript");
    doc(pages, "/usage/writing-tests", "Writing Tests", "Writing Tests");
    doc(pages, "/usage/troubleshooting", "Troubleshooting", "Troubleshooting");
    doc(pages, "/usage/debugging", "Debugging Redux", "Debugging Redux");
    doc(
        pages,
        "/usage/structuring-reducers/structuring-reducers",
        "Structuring Reducers",
        "Structuring Reducers");
    doc(
        pages,
        "/usage/structuring-reducers/prerequisite-concepts",
        "Prerequisite Reducer Concepts",
        "Prerequisite Concepts");
    doc(
        pages,
        "/usage/structuring-reducers/basic-reducer-structure",
        "Basic Reducer Structure and State Shape",
        "Basic Reducer Structure");
    doc(
        pages,
        "/usage/structuring-reducers/splitting-reducer-logic",
        "Splitting Up Reducer Logic",
        "Splitting Reducer Logic");
    doc(
        pages,
        "/usage/structuring-reducers/refactoring-reducer-example",
        "Refactoring Reducer Logic Using Functional Decomposition and Reducer Composition",
        "Refactoring Reducers Example");
    doc(
        pages,
        "/usage/structuring-reducers/using-combinereducers",
        "Using combineReducers",
        "Using combineReducers");
    doc(
        pages,
        "/usage/structuring-reducers/beyond-combinereducers",
        "Beyond combineReducers",
        "Beyond combineReducers");
    doc(
        pages,
        "/usage/structuring-reducers/normalizing-state-shape",
        "Normalizing State Shape",
        "Normalizing State Shape");
    doc(
        pages,
        "/usage/structuring-reducers/updating-normalized-data",
        "Managing Normalized Data",
        "Updating Normalized Data");
    doc(
        pages,
        "/usage/structuring-reducers/reusing-reducer-logic",
        "Reusing Reducer Logic",
        "Reusing Reducer Logic");
    doc(
        pages,
        "/usage/structuring-reducers/immutable-update-patterns",
        "Immutable Update Patterns",
        "Immutable Update Patterns");
    doc(
        pages,
        "/usage/structuring-reducers/initializing-state",
        "Initializing State",
        "Initializing State");
    doc(pages, "/usage/reducing-boilerplate", "Reducing Boilerplate", "Reducing Boilerplate");
    doc(pages, "/usage/deriving-data-selectors", "Deriving Data with Selectors", "Deriving Data with Selectors");
    doc(pages, "/usage/writing-logic-thunks", "Writing Logic with Thunks", "Writing Logic with Thunks");
    doc(pages, "/usage/side-effects-approaches", "Side Effects Approaches", "Side Effects Approaches");
    doc(pages, "/usage/writing-custom-middleware", "Writing Custom Middleware", "Writing Custom Middleware");
    doc(pages, "/usage/implementing-undo-history", "Implementing Undo History", "Implementing Undo History");
    doc(pages, "/understanding/thinking-in-redux/motivation", "Motivation", "Motivation");
    doc(pages, "/understanding/thinking-in-redux/three-principles", "Three Principles", "Three Principles");
    doc(pages, "/understanding/thinking-in-redux/glossary", "Glossary", "Glossary");
    doc(
        pages,
        "/understanding/history-and-design/history-of-redux",
        "A (Brief) History of Redux",
        "The History of Redux");
    doc(pages, "/understanding/history-and-design/prior-art", "Prior Art", "Prior Art");
    doc(pages, "/understanding/history-and-design/middleware", "Middleware", "Middleware");
    doc(pages, "/faq", "Redux FAQ", "FAQ Index");
    doc(pages, "/faq/general", "Redux FAQ: General", "General");
    doc(pages, "/faq/reducers", "Reducers", "Reducers");
    doc(pages, "/faq/organizing-state", "Organizing State", "Organizing State");
    doc(pages, "/faq/store-setup", "Store Setup", "Store Setup");
    doc(pages, "/faq/actions", "Actions", "Actions");
    doc(pages, "/faq/immutable-data", "Immutable Data", "Immutable Data");
    doc(pages, "/faq/code-structure", "Code Structure", "Code Structure");
    doc(pages, "/faq/performance", "Performance", "Performance");
    doc(pages, "/faq/design-decisions", "Design Decisions", "Design Decisions");
    doc(pages, "/faq/react-redux", "React Redux", "React Redux");
    doc(pages, "/faq/miscellaneous", "Miscellaneous", "Miscellaneous");
    doc(pages, "/style-guide", "Redux Style Guide", "Style Guide: Best Practices");
    doc(pages, "/api/api-reference", "API Reference", "API Reference");
    doc(pages, "/api/createstore", "createStore(reducer, preloadedState?, enhancer?)", "createStore");
    doc(pages, "/api/store", "Store", "Store");
    doc(pages, "/api/combinereducers", "combineReducers(reducers)", "combineReducers");
    doc(pages, "/api/applymiddleware", "applyMiddleware(...middleware)", "applyMiddleware");
    doc(
        pages,
        "/api/bindactioncreators",
        "bindActionCreators(actionCreators, dispatch)",
        "bindActionCreators");
    doc(pages, "/api/compose", "compose(...functions)", "compose");
    doc(pages, "/api/utils", "Utility Functions", "Additional Utilities");
    doc(pages, "/errors", "Production Error Codes", "Error Messages");
  }

  private static List<Node> sidebar() {
    return List.of(
        category(
            "Introduction",
            GETTING_STARTED,
            link(GETTING_STARTED, "Getting Started with Redux"),
            link("/introduction/installation", "Installation"),
            link("/introduction/why-rtk-is-redux-today", "Why Redux Toolkit is How To Use Redux Today"),
            link("/introduction/core-concepts", "Core Concepts"),
            link("/introduction/learning-resources", "Learning Resources"),
            link("/introduction/ecosystem", "Ecosystem"),
            link("/introduction/examples", "Examples")),
        category(
            "Tutorials",
            "/tutorials/index",
            link("/tutorials/index", "Tutorials Index"),
            link("/tutorials/quick-start", "Quick Start"),
            category(
                "Redux Essentials",
                "/tutorials/essentials/part-1-overview-concepts",
                link("/tutorials/essentials/part-1-overview-concepts", "Redux Overview and Concepts"),
                link("/tutorials/essentials/part-2-app-structure", "Redux Toolkit App Structure"),
                link("/tutorials/essentials/part-3-data-flow", "Basic Redux Data Flow"),
                link("/tutorials/essentials/part-4-using-data", "Using Redux Data"),
                link("/tutorials/essentials/part-5-async-logic", "Async Logic and Data Fetching"),
                link(
                    "/tutorials/essentials/part-6-performance-normalization",
                    "Performance, Normalizing Data, and Reactive Logic"),
                link("/tutorials/essentials/part-7-rtk-query-basics", "RTK Query Basics"),
                link("/tutorials/essentials/part-8-rtk-query-advanced", "RTK Query Advanced Patterns")),
            category(
                "Redux Fundamentals",
                "/tutorials/fundamentals/part-1-overview",
                link("/tutorials/fundamentals/part-1-overview", "Redux Overview"),
                link("/tutorials/fundamentals/part-2-concepts-data-flow", "Redux Concepts and Data Flow"),
                link("/tutorials/fundamentals/part-3-state-actions-reducers", "State, Actions, and Reducers"),
                link("/tutorials/fundamentals/part-4-store", "Store"),
                link("/tutorials/fundamentals/part-5-ui-react", "UI and React"),
                link("/tutorials/fundamentals/part-6-async-logic", "Async Logic and Data Fetching"),
                link("/tutorials/fundamentals/part-7-standard-patterns", "Standard Redux Patterns"),
                link("/tutorials/fundamentals/part-8-modern-redux", "Modern Redux with Redux Toolkit")),
            link("/tutorials/videos", "Videos")),
        category(
            "Using Redux",
            "/usage",
            link("/usage", "Usage Guides Index"),
            category(
                "Setup and Organization",
                "/usage/configuring-your-store",
                link("/usage/configuring-your-store", "Configuring Your Store"),
                link("/usage/nextjs", "Setup with Next.js"),
                link("/usage/code-splitting", "Code Splitting"),
                link("/usage/server-rendering", "Server Rendering"),
                link("/usage/isolating-redux-sub-apps", "Isolating Redux Sub-Apps")),
            category(
                "Migrations",
                "/usage/migrating-to-modern-redux",
                link("/usage/migrating-to-modern-redux", "Migrating to Modern Redux"),
                link("/usage/migrations/migrating-rtk-2", "Migrating to RTK 2.0 and Redux 5.0")),
            category(
                "Code Quality",
                "/usage/usage-with-typescript",
                link("/usage/usage-with-typescript", "Usage With TypeScript"),
                link("/usage/writing-tests", "Writing Tests"),
                link("/usage/troubleshooting", "Troubleshooting"),
                link("/usage/debugging", "Debugging Redux")),
            category(
                "Redux Logic and Patterns",
                "/usage/structuring-reducers/structuring-reducers",
                category(
                    "Structuring Reducers",
                    "/usage/structuring-reducers/structuring-reducers",
                    link("/usage/structuring-reducers/structuring-reducers", "Structuring Reducers"),
                    link("/usage/structuring-reducers/prerequisite-concepts", "Prerequisite Concepts"),
                    link("/usage/structuring-reducers/basic-reducer-structure", "Basic Reducer Structure"),
                    link("/usage/structuring-reducers/splitting-reducer-logic", "Splitting Reducer Logic"),
                    link(
                        "/usage/structuring-reducers/refactoring-reducer-example",
                        "Refactoring Reducers Example"),
                    link("/usage/structuring-reducers/using-combinereducers", "Using combineReducers"),
                    link("/usage/structuring-reducers/beyond-combinereducers", "Beyond combineReducers"),
                    link("/usage/structuring-reducers/normalizing-state-shape", "Normalizing State Shape"),
                    link("/usage/structuring-reducers/updating-normalized-data", "Updating Normalized Data"),
                    link("/usage/structuring-reducers/reusing-reducer-logic", "Reusing Reducer Logic"),
                    link(
                        "/usage/structuring-reducers/immutable-update-patterns",
                        "Immutable Update Patterns"),
                    link("/usage/structuring-reducers/initializing-state", "Initializing State")),
                link("/usage/reducing-boilerplate", "Reducing Boilerplate"),
                link("/usage/deriving-data-selectors", "Deriving Data with Selectors"),
                link("/usage/writing-logic-thunks", "Writing Logic with Thunks"),
                link("/usage/side-effects-approaches", "Side Effects Approaches"),
                link("/usage/writing-custom-middleware", "Writing Custom Middleware"),
                link("/usage/implementing-undo-history", "Implementing Undo History"))),
        category(
            "Understanding Redux",
            "/understanding/thinking-in-redux/motivation",
            category(
                "Thinking in Redux",
                "/understanding/thinking-in-redux/motivation",
                link("/understanding/thinking-in-redux/motivation", "Motivation"),
                link("/understanding/thinking-in-redux/three-principles", "Three Principles"),
                link("/understanding/thinking-in-redux/glossary", "Glossary")),
            category(
                "History and Design",
                "/understanding/history-and-design/history-of-redux",
                link("/understanding/history-and-design/history-of-redux", "The History of Redux"),
                link("/understanding/history-and-design/prior-art", "Prior Art"),
                link("/understanding/history-and-design/middleware", "Middleware"))),
        category(
            "FAQ",
            "/faq",
            link("/faq", "FAQ Index"),
            link("/faq/general", "General"),
            link("/faq/reducers", "Reducers"),
            link("/faq/organizing-state", "Organizing State"),
            link("/faq/store-setup", "Store Setup"),
            link("/faq/actions", "Actions"),
            link("/faq/immutable-data", "Immutable Data"),
            link("/faq/code-structure", "Code Structure"),
            link("/faq/performance", "Performance"),
            link("/faq/design-decisions", "Design Decisions"),
            link("/faq/react-redux", "React Redux"),
            link("/faq/miscellaneous", "Miscellaneous")),
        category("Style Guide", "/style-guide", link("/style-guide", "Style Guide: Best Practices")),
        category(
            "API Reference",
            "/api/api-reference",
            link("/api/api-reference", "API Reference"),
            link("/api/createstore", "createStore"),
            link("/api/store", "Store"),
            link("/api/combinereducers", "combineReducers"),
            link("/api/applymiddleware", "applyMiddleware"),
            link("/api/bindactioncreators", "bindActionCreators"),
            link("/api/compose", "compose"),
            link("/api/utils", "Additional Utilities"),
            link("/errors", "Error Messages")));
  }

  private static List<Page> docOrder() {
    var order = new ArrayList<Page>();
    collect(SIDEBAR, order);
    return List.copyOf(order);
  }

  private static void collect(List<Node> nodes, List<Page> order) {
    for (var node : nodes) {
      switch (node) {
        case Node.Link link -> {
          var page = BY_PATH.get(link.href);
          if (page != null && order.stream().noneMatch(existing -> existing.path.equals(page.path))) {
            order.add(page);
          }
        }
        case Node.Category category -> collect(category.items, order);
      }
    }
  }

  private static Page page(
      String path, String title, String heading, String navLabel, String category) {
    return new Page(path, title, heading, navLabel, category);
  }

  private static void doc(List<Page> pages, String path, String heading, String navLabel) {
    pages.add(page(path, heading, heading, navLabel, "Docs"));
  }

  private static Node.Link link(String href, String label) {
    return new Node.Link(href, label);
  }

  private static Node.Category category(String label, String href, Node... items) {
    return new Node.Category(label, href, List.of(items));
  }
}
