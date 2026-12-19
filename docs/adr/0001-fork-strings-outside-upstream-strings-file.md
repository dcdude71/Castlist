---
status: accepted (2026-12-19). The existing fork strings move out with the strings ticket; new fork strings go in strings_castlist.xml from now on.
---

# Fork strings live outside upstream's strings.xml

Castlist's own strings go in `ui/i18n/src/main/res/values/strings_castlist.xml`, and the "AntennaPod" → "Castlist" rebrand is done as string overrides in the `app` module, so `ui/i18n/src/main/res/values/strings.xml` stays identical to upstream. Upstream's AGENTS.md says to add strings only to `strings.xml`, but that file is rewritten regularly by Weblate and was the fork's largest source of merge conflicts (about 340 added strings and 86 edited lines in 25 hunks). Keeping the fork file in the same `:ui:i18n` module keeps to the spirit of upstream's rule: one place for translatable strings, still picked up by the same translation setup.

## Consequences

- Never add or edit fork strings in upstream's `strings.xml`. New fork strings go in `strings_castlist.xml`.
- To rebrand an upstream string, override it by name in the `app` module. Don't edit it in `strings.xml`.
