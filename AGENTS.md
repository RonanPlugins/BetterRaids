# BetterRaids repository instructions

## Documentation is part of every change

- Every new or changed feature, gameplay rule, command, permission, configuration option/default, integration, and user-visible behavior must update **both** `README.md` and the relevant Markdown page(s) in `wiki/` in the same PR as the implementation.
- Keep config examples, defaults, valid ranges, command syntax, permission defaults, migration notes, and limitations consistent with the shipped code and resources. Distinguish declared support from live-server compatibility that has actually been tested.
- `wiki/` is the source of truth for the managed GitHub Wiki pages. Do not make documentation changes only in the remote Wiki; update the files in the repository so the wiki-sync workflow can publish them.
- When adding pages, link them from `wiki/Home.md` and, where useful, from the README. Document new internal architecture/contracts in developer documentation as appropriate.
- Review all affected documentation before submitting a PR; do not defer documentation to a separate follow-up.

## Implementation

- Keep raid gameplay independent from optional BetterRTP integration and native claim providers. Retain API boundaries, validate provider/role failures conservatively, and observe Bukkit/Paper/Folia thread ownership.
- Add focused tests for changed gameplay/contract behavior, and run `mvn clean verify` where the pinned dependencies are available. A passing unit build alone is not proof of full live-server compatibility.
