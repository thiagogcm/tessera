package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.em;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;

/// Long text written in Markdown, set like a datasheet: a heavy rule opens each section.
public record Article(DocumentContent text) implements DocumentScope {
  @Override
  public String scopeName() {
    return "article";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.minInlineSize(px(0)).maxInlineSize(rem(46)))
        .select(":scope :is(p,ul,ol,blockquote)", s -> s.mb(rem(1.125)).textWrap(TextWrap.PRETTY))
        .select(":scope :is(p,li,h2,h3,h4)", s -> s.overflowWrapAnywhere())
        .select(":scope :is(ul,ol)", s -> s.ps(rem(1.375)))
        .select(":scope li", s -> s.mb(rem(0.375)))
        .select(":scope li::marker", s -> s.textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope h2",
            s ->
                s.mt(rem(3))
                    .mb(rem(1))
                    .pt(rem(0.75))
                    .borderBlockStart(Border.solid(px(3), Look.RULE))
                    .fontSize(rem(1.625)))
        .select(":scope > :first-child", s -> s.mt(px(0)))
        .select(":scope h3", s -> s.mt(rem(2)).mb(rem(0.625)).fontSize(rem(1.25)))
        .select(":scope h4", s -> s.mt(rem(1.5)).mb(rem(0.5)).fontSize(rem(1.0625)))
        .select(
            ":scope a",
            s ->
                s.underline(UnderlineStyle.SOLID, Look.TRACE)
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        .select(
            ":scope :not(pre) > code",
            s ->
                s.fontFamily(Tokens.FONT_MONO)
                    .fontSize(em(0.8))
                    .fontStretch(80)
                    .bg(Tokens.SURFACE_SUBTLE)
                    .px(em(0.35))
                    .py(em(0.15))
                    .rounded(Tokens.RADIUS_SM))
        .select(
            ":scope blockquote",
            s ->
                s.fontSize(rem(1.375))
                    .fontWeight(620)
                    .fontStretch(108)
                    .lineHeight(1.35)
                    .py(rem(0.25))
                    .ps(rem(1.25))
                    .borderInlineStart(Border.solid(px(4), Look.TRACE)))
        .select(":scope blockquote > p", s -> s.mb(px(0)))
        .select(":scope div:has(> table)", s -> s.my(rem(1.5)).styles(Look.sideways()))
        .select(
            ":scope table",
            s ->
                s.inlineSize(CssLength.pct(100))
                    .borderSeparateZero()
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.45)
                    .borderBlockEnd(Border.solid(px(2), Look.RULE)))
        .select(
            ":scope thead > tr > :is(th,td)",
            s ->
                s.textAlign(TextAlign.START)
                    .fontStretch(92)
                    .fontWeight(680)
                    .whiteSpace(WhiteSpace.NOWRAP)
                    .borderBlockStart(Border.solid(px(2), Look.RULE))
                    .borderBlockEnd(Border.solid(px(1), Look.RULE)))
        .select(
            ":scope tbody td",
            s ->
                s.verticalAlign(VerticalAlign.TOP)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(":scope td code", s -> s.whiteSpace(WhiteSpace.NOWRAP))
        .select(":scope :is(th,td)", s -> s.px(rem(0.75)).py(rem(0.5)))
        .select(":scope :is(th,td):first-child", s -> s.ps(px(0)));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    return DocumentElement.of(div()).child(text);
  }
}
