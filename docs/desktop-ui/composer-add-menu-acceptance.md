# Composer Add Menu Acceptance

Kaneo: `HARNESS-78`. Scope: the Home composer `+` button and its suggestion popup only. The thread/pane composer retains its existing `HarnessPopover`; attachment, model, send and other menu-item actions are out of scope and were not invoked.

## Source Behavior

The measured Codex page is the light theme at 2554 x 1317 CSS px, DPR 1. The add button is 28 x 28 px and opens a 736 x 320 px `.composer-home-top-menu`. It is a suggestion panel, not a `role=menu`. The default first row is highlighted; pointer hover on `AttachClaude` moves the highlight without activating it. Arrow keys move selection, Escape closes and returns focus to the editor, and Tab reaches the add button; Enter/Space open with `AddFiles` selected.

The measured row computed style is `transition-property: all`, `transition-duration: 0s`, `transition-timing-function: ease`, `animation-name: none`, `animation-duration: 0s`, `animation-timing-function: ease`. The button and outer panel have no transition/animation. The bottom fade is scroll-linked (`animation-timeline: scroll(self y)`, `animation-duration: auto`, 16 px); it is not a timed open/close animation.

The measured selector recipe is [composer-add.selectors.json](../../scripts/replica/composer-add.selectors.json). Original references and raw observations are retained under `build/replica/composer-add-h78-rVGQrQ/` and are local build artifacts.

## Component Verification

Final strict reports:

- Button: [report](../../build/replica/composer-add-h78-rVGQrQ/report-button-r6/report.json), 12 geometry checks and 2 pixel checks passed; default/hover pixel difference 0%/0%.
- Menu: [report](../../build/replica/composer-add-h78-rVGQrQ/report-menu-r6/report.json), 84 geometry checks and 2 pixel checks passed; maximum geometry error 0.5625 px and default/hover pixel difference 1.623%/1.631% at the 8% strict threshold.
- Compose outputs and interaction events: [button](../../build/replica/composer-add-h78-rVGQrQ/actual-button-r6/) and [menu](../../build/replica/composer-add-h78-rVGQrQ/actual-menu-r6/).
- Both exports and strict comparisons exited 0; focused JVM test exports passed 3/3. Logs and exit codes are under `build/replica/composer-add-h78-rVGQrQ/`.
- The pane-without-active-session regression test confirms the non-Home composer retains its legacy menu. Home routing is explicit, not inferred from session state.

## Limits

The host compiled and started the full JVM app, but refused final window/display capture (`screencapture: could not create image`). Therefore this is component-level pixel and interaction acceptance, not final full-window visual acceptance. Thread-menu and Shift+Tab behavior were not manually re-tested in a full window. No menu item business action was executed. Build screenshots, manifests and reports may be removed when `build/` is cleaned.