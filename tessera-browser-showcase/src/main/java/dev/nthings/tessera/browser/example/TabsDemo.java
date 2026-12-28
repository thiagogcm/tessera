package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveTabs;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.ContentTabs.Activation;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/// Browser-owned mailbox tabs that a background sync and the Delete key change, and app-bound
/// settings tabs that switch only when the application accepts the request.
public final class TabsDemo {
  /// The mailboxes before the background sync changes them.
  public static final List<String> MAILBOXES = List.of("Inbox", "Drafts", "Archive", "Sent");

  private final List<String> mailboxes = new ArrayList<>(MAILBOXES);
  private String current = "Drafts";
  private @Nullable String section = "account";
  private String requested = "none";
  private boolean allowSwitching;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new TabsDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var tabs = mailboxes(mailboxes);
    var settings =
        LiveTabs.of(
                ContentTabs.of("Settings")
                    .scopeId("settings")
                    .activation(Activation.MANUAL)
                    .tab("account", "Account", p().text("Account settings"))
                    .tab("billing", "Billing", p().text("Billing settings")))
            .bindSelection(Optional.ofNullable(section))
            .onSelectionRequest(key -> {
              requested = key;
              if (allowSwitching) {
                section = key;
              }
            });
    return LiveElement.of(Elements.section().ariaLabel("Tabs"))
        // A background sync archives the inbox and adds a spam folder a minute after mounting.
        .child(
            Live.effect(
                "sync",
                services ->
                    services.timeout(
                        Duration.ofMinutes(1),
                        () -> {
                          mailboxes.remove("Inbox");
                          mailboxes.add("Spam");
                        })))
        .child(
            LiveElement.of(Elements.div())
                .on(
                    Events.KEYDOWN,
                    event -> {
                      if (event.key().equals("Delete")) {
                        root.update(() -> mailboxes.remove(current)).run();
                      }
                    })
                .child(LiveTabs.of(tabs).onSelectionRequest(key -> current = key)))
        .child(settings)
        .children(
            LiveContent.of(Elements.p().role(Role.STATUS).text("Requested: " + requested)),
            Ui.checkbox("Allow switching", allowSwitching, value -> allowSwitching = value),
            Ui.button("Restore a removed section", root.update(() -> section = "privacy")),
            Ui.button("Reset settings", root.update(() -> section = "account")));
  }

  /// The mailbox tabs, browser-owned with Drafts selected first; the static tabs route compiles
  /// them as the live root renders them.
  public static ContentTabs mailboxes(List<String> mailboxes) {
    var tabs =
        ContentTabs.of("Mailboxes")
            .scopeId("mailboxes")
            .initialSelected("Drafts")
            .unstyled()
            .tabLabel(tab -> Elements.span(tab.label()).attr("data-mailbox", tab.key()))
            .scopeStyles(s ->
                s.part(ContentTabs.TAB_LIST, row -> row.flex().flexWrap().gap(Tokens.SPACE_2))
                    .part(ContentTabs.TAB, button -> button.p(Tokens.SPACE_2))
                    .part(ContentTabs.LABEL, label -> label.fontWeight(400))
                    .part(
                        ContentTabs.LABEL.whenParent(State.SELECTED),
                        selected -> selected.underline().fontWeight(700))
                    .part(ContentTabs.PANEL, panel -> panel.grid().py(Tokens.SPACE_3)));
    for (var mailbox : mailboxes) {
      if (mailbox.equals("Archive")) {
        tabs.disabledTab(mailbox, mailbox, p().text("The archive is read-only"));
      } else {
        tabs.tab(mailbox, mailbox, p().text(mailbox + " messages"));
      }
    }
    return tabs;
  }
}
