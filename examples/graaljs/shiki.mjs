import { createHighlighterCoreSync } from "shiki/core";
import { createJavaScriptRegexEngine } from "shiki/engine/javascript";
import java from "shiki/langs/java.mjs";
import json from "shiki/langs/json.mjs";
import shell from "shiki/langs/shellscript.mjs";
import xml from "shiki/langs/xml.mjs";
import light from "shiki/themes/github-light.mjs";
import dark from "shiki/themes/github-dark.mjs";

const highlighter = createHighlighterCoreSync({
  langs: [java, json, shell, xml],
  themes: [light, dark],
  engine: createJavaScriptRegexEngine(),
});

export function highlight(code, lang) {
  if (!highlighter.getLoadedLanguages().includes(lang)) return null;
  return highlighter.codeToTokensWithThemes(code, {
    lang,
    // Cold grammar compilation can exhaust the default 500 ms and truncate colors.
    tokenizeTimeLimit: 0,
    themes: { light: "github-light", dark: "github-dark" },
  });
}
