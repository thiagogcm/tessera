package dev.nthings.tessera.starlight;

import java.util.List;

/// Sidebar groups and stub routes that keep Starlight navigation links local.
final class StarlightNav {

  record Item(String href, String label, boolean external) {}

  record Group(String label, List<Item> items) {}

  static final List<Group> GROUPS =
      List.of(
          new Group(
              "Start Here",
              List.of(
                  item("/getting-started/", "Getting Started"),
                  item("/manual-setup/", "Manual Setup"),
                  item("/environmental-impact/", "Environmental Impact"))),
          new Group(
              "Guides",
              List.of(
                  item("/guides/pages/", "Pages"),
                  item("/guides/authoring-content/", "Authoring Content in Markdown"),
                  item("/guides/css-and-tailwind/", "CSS & Styling"),
                  item("/guides/customization/", "Customizing Starlight"),
                  item("/guides/i18n/", "Internationalization (i18n)"),
                  item("/guides/overriding-components/", "Overriding Components"),
                  item("/guides/project-structure/", "Project Structure"),
                  item("/guides/route-data/", "Route Data"),
                  item("/guides/sidebar/", "Sidebar Navigation"),
                  item("/guides/site-search/", "Site Search"))),
          new Group(
              "Components",
              List.of(
                  item("/components/using-components/", "Using Components"),
                  item("/components/cards/", "Cards"),
                  item("/components/link-cards/", "Link Cards"),
                  item("/components/card-grids/", "Card Grids"),
                  item("/components/asides/", "Asides"),
                  item("/components/badges/", "Badges"),
                  item("/components/code/", "Code"),
                  item("/components/file-tree/", "File Tree"),
                  item("/components/icons/", "Icons"),
                  item("/components/link-buttons/", "Link Buttons"),
                  item("/components/steps/", "Steps"),
                  item("/components/tabs/", "Tabs"))),
          new Group(
              "Reference",
              List.of(
                  item("/reference/configuration/", "Configuration Reference"),
                  item("/reference/frontmatter/", "Frontmatter Reference"),
                  item("/reference/icons/", "Icons Reference"),
                  item("/reference/overrides/", "Overrides Reference"),
                  item("/reference/plugins/", "Plugins Reference"),
                  item("/reference/route-data/", "Route Data Reference"))),
          new Group(
              "Resources",
              List.of(
                  item("/resources/plugins/", "Plugins and Integrations"),
                  item("/resources/themes/", "Themes"),
                  item("/resources/community-content/", "Community Content"),
                  item("/resources/showcase/", "Site Showcase"),
                  new Item("https://github.com/withastro/starlight", "GitHub", true),
                  new Item("https://astro.build/chat", "Discord", true))));

  private StarlightNav() {}

  static List<Item> localPages() {
    return GROUPS.stream()
        .flatMap(group -> group.items().stream())
        .filter(item -> !item.external())
        .toList();
  }

  static String liveUrl(String href) {
    return "https://starlight.astro.build" + href;
  }

  private static Item item(String href, String label) {
    return new Item(href, label, false);
  }
}
