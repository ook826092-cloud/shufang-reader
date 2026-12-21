# Hyphen (DenserMeerkat/hyphen) — Apache-2.0 attribution

The pure-Kotlin Markdown syntax span scanner (`HyphenMarkdown.kt`) and the
undo/redo history core (`HyphenHistory.kt`) in this package are adapted from:

- Project: **Hyphen** — `DenserMeerkat/hyphen`
- Source: <https://github.com/DenserMeerkat/hyphen>
- Version used as reference: `v0.7.1-alpha03` (published 2026-11-20 on Maven Central as
  `io.github.densermeerkat:hyphen`, artifact `hyphen-android`)
- License: **Apache License 2.0** (see `LICENSE-APACHE-2.0.txt`)
- Files adapted:
  - `hyphen/src/commonMain/kotlin/com/denser/hyphen/markdown/MarkdownConstants.kt`
  - `hyphen/src/commonMain/kotlin/com/denser/hyphen/markdown/MarkdownProcessor.kt` (span rules)
  - `hyphen/src/commonMain/kotlin/com/denser/hyphen/state/HistoryManager.kt`

## Why only the pure logic layer is vendored

Hyphen's published artifact is a **Compose Multiplatform WYSIWYG editor** whose UI layer
(`HyphenBasicTextEditor`, `HyphenTextField`) is built on Material 3 and whose
`HyphenTextState` is bound to Compose runtime / `TextFieldValue` / `AnnotatedString`.
It is published only as alpha releases and pulls JetBrains Compose Multiplatform plus
`androidx.appcompat` / Material Components.

随身书房 requires:

1. **Raw-Markdown editing** (the Markdown source is the single source of truth and must
   round-trip losslessly), with a separate read-only `md-engine` WebView preview; and
2. an outer shell built **100 % with `mochi-compose`** (no Material 3 controls).

Therefore only Hyphen's pure-Kotlin logic (syntax span rules + snapshot history) was adapted
into plain Kotlin with no Compose/UI dependencies. Modifications from upstream:

- `HyphenMarkdown.kt`: non-mutating syntax token scanner over raw Markdown source instead of
  the WYSIWYG processor that hides syntax markers.
- `HyphenHistory.kt`: removed Compose `mutableStateListOf` / `TextRange` dependencies,
  records pre-change snapshots, injectable clock for deterministic tests, and a hard cap on
  the undo stack.
- The Markdown serializer / WYSIWYG state machine / trigger/mention framework are not used
  because raw source text already serializes losslessly.
