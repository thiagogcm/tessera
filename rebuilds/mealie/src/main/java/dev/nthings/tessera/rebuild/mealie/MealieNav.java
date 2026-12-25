package dev.nthings.tessera.rebuild.mealie;

import java.util.List;

/// Header tabs and docs sidebar entries. Pages outside this rebuild link to the live Mealie site.
final class MealieNav {
  static final String HOME = "/";
  static final String INTRO = "/documentation/getting-started/introduction/";
  static final String LIVE = "https://mealie.io";

  record Item(String href, String label) {}

  record Group(String title, List<Item> items) {}

  private MealieNav() {}

  static List<Item> tabs() {
    return List.of(
        new Item(HOME, "Home"),
        new Item(INTRO, "Getting Started"),
        new Item("https://demo.mealie.io/docs", "API Reference"),
        new Item(LIVE + "/contributors/non-coders/", "Contributors Guide"),
        new Item(LIVE + "/news/surveys/2024-october/overview/", "News"));
  }

  static List<Item> gettingStarted() {
    return List.of(
        new Item(INTRO, "Introduction"),
        live("/documentation/getting-started/features/", "Features"),
        live("/documentation/getting-started/updating/", "Updating"),
        live("/documentation/getting-started/migrating-to-mealie-v1/", "Version 1 Migration"),
        live("/documentation/getting-started/faq/", "FAQ"),
        live("/documentation/getting-started/api-usage/", "API"),
        live("/documentation/getting-started/roadmap/", "Road Map"));
  }

  static List<Group> sidebarGroups() {
    return List.of(
        new Group(
            "Installation",
            List.of(
                live(
                    "/documentation/getting-started/installation/installation-checklist/",
                    "Installation Checklist"),
                live("/documentation/getting-started/installation/sqlite/", "SQLite (Recommended)"),
                live("/documentation/getting-started/installation/postgres/", "PostgreSQL"),
                live(
                    "/documentation/getting-started/installation/backend-config/",
                    "Backend Configuration"),
                live("/documentation/getting-started/installation/security/", "Security"),
                live("/documentation/getting-started/installation/logs/", "Logs"),
                live("/documentation/getting-started/installation/ai-providers/", "AI Providers"))),
        new Group(
            "Usage",
            List.of(
                live(
                    "/documentation/getting-started/usage/backups-and-restoring/",
                    "Backup and Restoring"),
                live(
                    "/documentation/getting-started/usage/permissions-and-public-access/",
                    "Permissions and Public Access"))),
        new Group(
            "Authentication",
            List.of(
                live("/documentation/getting-started/authentication/ldap/", "LDAP"),
                live("/documentation/getting-started/authentication/oidc-v2/", "OpenID Connect"))),
        new Group(
            "Community Guides",
            List.of(
                live(
                    "/documentation/community-guide/bring-api/",
                    "Bring API without internet exposure"),
                live(
                    "/documentation/community-guide/n8n-backup-automation/",
                    "Automating Backups with n8n"),
                live("/documentation/community-guide/bulk-url-import/", "Bulk Url Import"),
                live("/documentation/community-guide/home-assistant/", "Home Assistant"),
                live(
                    "/documentation/community-guide/import-recipe-bookmarklet/",
                    "Import Bookmarklet"),
                live("/documentation/community-guide/ios-shortcut/", "iOS Shortcut"),
                live("/documentation/community-guide/swag/", "Reverse Proxy (SWAG)"))));
  }

  static Item live(String path, String label) {
    return new Item(LIVE + path, label);
  }

  static boolean current(String href, String route) {
    if (href.equals(HOME)) {
      return route.equals("/") || route.equals(HOME);
    }
    var normalizedHref = href.endsWith("/") && href.length() > 1 ? href.substring(0, href.length() - 1) : href;
    var normalizedRoute =
        route.endsWith("/") && route.length() > 1 ? route.substring(0, route.length() - 1) : route;
    return normalizedHref.equals(normalizedRoute);
  }
}
