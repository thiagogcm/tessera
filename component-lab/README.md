# Tessera component lab

Open **index.html** in a modern browser. This is an offline visual experiment with fictional invoice data. Neither control submits data or makes a payment. Choose **Deny** or **Allow once**, then use browser Back to return to the request. A new load with no fragment restarts the nine-minute clock.

## Rebuild

Use JDK 25 and the Tessera CLI built from this checkout. Run from the repository root on Linux or macOS.

```sh
./mvnw -Pcli -pl tessera-cli -am package -DskipTests
cd component-lab
examples=../tessera-cli/target/tessera/examples
java --module-path "$examples/common:$examples/static" --add-modules dev.nthings.tessera.compiler ComponentLab.java
```

## What to compare

* [affectUI Thinking Loader](https://www.affectui.com/components/thinking-loader), Clean preview. The question, eight animated rays, rolling captions, shifting pill width, shimmer and check are rendered with Tessera elements and keyframes. The timing is approximate. The shimmer uses per-letter opacity, the prompt uses uniform corner radii and the completion label is sample copy.
* [UI Stacks Approval request](https://uistacks.dev/components/approval-request), dark Standard preview. The timer uses three animated digit strips. Fragment links and ancestor groups select one of two local results. The browser URL and history change, so Back can restore the pending state. This mechanism provides no authorization or durable state. The result badge animates in place while the card height changes immediately. The narrow layout wraps the risk pill.

The standalone compiler embeds the Latin variable face of [Inter](https://github.com/rsms/inter) from the Fontsource package `@fontsource-variable/inter` 5.2.8. The SIL Open Font License is in [OFL.txt](OFL.txt). The page needs no external assets or JavaScript.

## Authoring and verification

Tessera elements and typed CSS cover both components. `Easing.steps(1)` holds a digit until the next keyframe. At expiry CSS visibility removes both links from keyboard navigation. Under reduced motion the loader stays on Thinking, the clock becomes a fixed label and both choices stay usable. This clock is visual only. A real deadline belongs to application and server state.

Chromium and Firefox checks covered the embedded face, widths of 320, 390 and 860 CSS pixels, keyboard choices, Back, reduced motion, sampled countdown digits and expiry. The [current preview](preview.png) shows the rebuilt page in Chromium. The [original comparison](comparison.png) records the first pass before embedding Inter.
