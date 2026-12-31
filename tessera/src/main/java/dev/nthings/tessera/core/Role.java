package dev.nthings.tessera.core;

import dev.nthings.tessera.internal.foundation.Identifiers;

/// WAI-ARIA roles an element can declare. The compiler checks each declared role against its
/// requirements: accessible name, owned descendants, required states and supported `aria-*`.
public enum Role {
  // Landmarks
  BANNER,
  COMPLEMENTARY,
  CONTENTINFO,
  FORM,
  MAIN,
  NAVIGATION,
  REGION,
  SEARCH,

  // Widgets
  BUTTON,
  CHECKBOX,
  COMBOBOX,
  LINK,
  LISTBOX,
  MENU,
  MENUBAR,
  MENUITEM,
  MENUITEMCHECKBOX,
  MENUITEMRADIO,
  OPTION,
  PROGRESSBAR,
  RADIO,
  SEARCHBOX,
  SLIDER,
  SPINBUTTON,
  SWITCH,
  TAB,
  TABLIST,
  TABPANEL,
  TEXTBOX,
  TREE,
  TREEITEM,

  // Document structure
  ARTICLE,
  GROUP,
  HEADING,
  IMG,
  LIST,
  LISTITEM,
  NONE,
  NOTE,
  PRESENTATION,
  RADIOGROUP,
  SEPARATOR,
  TABLE,
  TOOLTIP,

  // Live regions
  ALERT,
  STATUS,

  // Windows
  ALERTDIALOG,
  DIALOG,

  // Digital Publishing roles
  DOC_BACKLINK,
  DOC_ENDNOTES,
  DOC_FOOTNOTE,
  DOC_NOTEREF;

  private final String wireValue = Identifiers.fromConstant(name());

  /// The `role` attribute value, such as `doc-noteref`.
  public String wireValue() {
    return wireValue;
  }
}
