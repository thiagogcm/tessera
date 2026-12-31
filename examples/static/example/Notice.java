package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public record Notice(String title, String message, ComponentStyle.Block<Notice> styles)
    implements Scope {
  public static final ComponentPart<Notice> TITLE = ComponentPart.of(Notice.class, ":scope > h2");

  @Override
  public TagElement expand(ViewContext context) {
    return div(h2(title), p(message));
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    ComponentStyle.of(Notice.class, scope).part(TITLE, s -> s.fontWeight(600)).styles(styles);
  }

  public static void main(String[] args) {
    var notice =
        new Notice("Tip", "Save your changes.", s -> s.part(Notice.TITLE, t -> t.fontWeight(800)));
    var page = PageDocument.of("Tips", Elements.main(h1("Tips"), notice));
    var result = Compiler.forPage().compile(page);
    assert result.html().contains("Save your changes.");
    assert result.css().contains("font-weight:800");
  }
}
