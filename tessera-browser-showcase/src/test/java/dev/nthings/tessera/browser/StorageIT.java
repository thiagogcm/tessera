package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.GraalWebImage;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Local and session storage")
class StorageIT {
  private static final String TITLE = "Panel title";
  private static final String NOTE = "Tab note";

  @BothEngines
  @DisplayName("empty strings survive remount, and removing a key restores its default")
  void emptyAndMissing(Session session) {
    session.open("/lifecycle/");
    session.button("Open settings").click();
    var title = new Editor(session.page(), TITLE);
    var note = new Editor(session.page(), NOTE);
    title.check("Panel", "Using default");
    note.check("", "Using default");
    title.save("");
    note.save("temporary");
    note.save("");
    remount(session);
    for (var editor : List.of(title, note)) {
      editor.check("", "Restored");
      editor.click("Forget");
    }
    remount(session);
    title.check("Panel", "Using default");
    note.check("", "Using default");
  }

  @BothEngines
  @DisplayName("a new tab shares the title but keeps a separate note")
  void separateTabs(Session session) {
    var page = session.open("/lifecycle/");
    session.button("Open settings").click();
    new Editor(page, TITLE).save("Café");
    new Editor(page, NOTE).save("First tab");
    var other = page.context().newPage();
    other.navigate(session.url("/lifecycle/"));
    other.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Open settings")).click();
    new Editor(other, TITLE).check("Café", "Restored");
    var otherNote = new Editor(other, NOTE);
    otherNote.check("", "Using default");
    otherNote.save("Second tab");
    other.close();
    page.reload();
    session.button("Open settings").click();
    new Editor(page, NOTE).check("First tab", "Restored");
  }

  @BothEngines
  @DisplayName("when both stores are full, a rejected replacement preserves the old value")
  void quota(Session session) {
    var page = session.open("/lifecycle/");
    session.button("Open settings").click();
    var editors = List.of(new Editor(page, TITLE), new Editor(page, NOTE));
    editors.forEach(editor -> editor.save("keep"));
    // Fill each real store in progressively smaller chunks, leaving less than one edit free.
    page.evaluate(
        """
        () => {
          for (const store of [localStorage, sessionStorage]) {
            let count = 0;
            for (let size = 1024 * 1024; size >= 32; size /= 2) {
              try {
                while (count < 64) store.setItem('padding-' + count++, 'x'.repeat(size));
              } catch (error) {
                if (error.name !== 'QuotaExceededError') throw error;
              }
            }
          }
        }
        """);
    for (var editor : editors) {
      var replacement = "More space ".repeat(20);
      editor.replace(replacement);
      editor.check(replacement, "Save failed. Storage full.");
    }
    remount(session);
    editors.forEach(editor -> editor.check("keep", "Restored"));
  }

  @BothEngines
  @DisplayName("opaque origins report denied access and let the reader edit in memory")
  void denied(Session session) {
    var build = session.fixture().build();
    var image =
        GraalWebImage.read(build.resolve("tessera-demo.js"), build.resolve("tessera-demo.js.wasm"));
    var panel = Documents.wasmMount("lifetime", "lifetime", image, Elements.p("Loading."));
    session.openSandboxed(
        Compiler.forPage()
            .withSources(Boolean.getBoolean("tessera.sources"))
            .compile(PageDocument.of("Panel", panel)));
    Assertions.assertThat(session.page().evaluate("window.origin")).isEqualTo("null");
    session.button("Open settings").click();
    for (var name : List.of(TITLE, NOTE)) {
      var editor = new Editor(session.page(), name);
      editor.status("Read failed. Access denied.");
      editor.replace("My " + name);
      editor.check("My " + name, "Save failed. Access denied.");
      editor.click("Forget");
      editor.check("My " + name, "Removal failed. Access denied.");
    }
    session.button("Done").click();
    assertThat(session.text("My " + TITLE)).isVisible();
    assertThat(session.text("My " + NOTE)).isVisible();
  }

  @BothEngines
  @DisplayName("errors from individual storage methods remain visible")
  void methodFailures(Session session) {
    var page = session.open("/lifecycle/");
    session.button("Open settings").click();
    page.evaluate(
        """
        () => {
          for (const method of ['getItem', 'setItem', 'removeItem'])
            Storage.prototype[method] = () => { throw new Error(method + ' failed'); };
        }
        """);
    remount(session);
    for (var label : List.of(TITLE, NOTE)) {
      var editor = new Editor(page, label);
      editor.status("Read failed. getItem failed");
      editor.replace("Draft");
      editor.status("Save failed. setItem failed");
      editor.click("Forget");
      editor.status("Removal failed. removeItem failed");
    }
  }

  private static void remount(Session session) {
    session.button("Close panel").click();
    session.button("Reopen panel").click();
    session.button("Open settings").click();
  }

  private record Editor(Locator group) {
    Editor(Page page, String name) {
      this(page.getByRole(AriaRole.GROUP, new Page.GetByRoleOptions().setName(name)));
    }

    void save(String value) {
      replace(value);
      status("Saved");
    }

    void replace(String value) {
      group.getByRole(AriaRole.TEXTBOX).fill(value);
      click("Save");
    }

    void click(String action) {
      group.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(action)).click();
    }

    void check(String value, String message) {
      assertThat(group.getByRole(AriaRole.TEXTBOX)).hasValue(value);
      status(message);
    }

    void status(String message) {
      assertThat(group.getByRole(AriaRole.STATUS)).hasText(message);
    }
  }
}
