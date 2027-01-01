# Tessera component lab

Open **index.html** in a modern browser. This is an offline visual experiment with fictional invoice data. Neither control submits data or makes a payment. Choose **Deny** or **Allow once**, then use browser Back to return to the request. A new load with no fragment restarts the nine-minute clock.

## Rebuild

Use JDK 25 and Tessera at commit `7bb86a14`. Place this folder directly inside the repository and run from the repository root on Linux or macOS.

```sh
./mvnw -Pcli -pl tessera-cli -am package -DskipTests
cd component-lab
examples=../tessera-cli/target/tessera/examples
java --module-path "$examples/common:$examples/static" --add-modules dev.nthings.tessera.compiler ComponentLab.java
```

## What to compare

* [affectUI Thinking Loader](https://www.affectui.com/components/thinking-loader), Clean preview. The question, eight animated rays, rolling captions, shifting pill width, shimmer and check are rendered with Tessera elements and keyframes. The timing is approximate. The shimmer uses per-letter opacity, the prompt uses uniform corner radii and the completion label is sample copy.
* [UI Stacks Approval request](https://uistacks.dev/components/approval-request), dark Standard preview. The timer uses three animated digit strips. Fragment links and ancestor groups select one of two local results. The browser URL and history change, so Back can restore the pending state. This mechanism provides no authorization or durable state. The result badge animates in place while the card height changes immediately. The narrow layout wraps the risk pill.

Inter is preferred when installed. The offline file uses the platform sans-serif fallback elsewhere. Tessera's FontFace publishes separate assets through SiteDefinition. The standalone PageDocument uses no remote assets. With reduced motion enabled, the loader stays on Thinking, the timer becomes a static demo label and both choices remain usable without a visual timeout. The clock is purely visual and its digits are hidden from screen readers.

## Authoring notes

The Java source uses Tessera's public APIs throughout. There are no raw CSS declarations or selectors, HTML strings, scripts, third-party UI components or image substitutes. The reference screenshots are for comparison only. The useful primitives were Icon, Group, State.TARGET and immutable keyframes. A stepped easing or discrete timeline helper would simplify the digit strips. Animation automatically respects reduced motion, which also disables timing-based state changes. The background shorthand bg replaces an earlier backgroundImage, so the gradient is applied alone.

## Checks

Chromium checks covered the six loader states, 320/390/860 px layouts, both keyboard choices, browser Back, reduced motion, and sampled animation times through 540 seconds. The comparison PNG places the sites' public previews on the left and the Tessera renderings on the right.
