# internal

Local tools around the Axon Ivy Rules Engine, kept out of the product: nothing in the repository refers to this
folder. The repository builds, tests and ships without it.

## The editor dialog check

`editor-smoke` uses the editor dialog of `rule-engine-editor` on a running Axon Ivy Engine, whose DMN engine comes
with `rule-engine`, like a person would. It opens the process start `RuleEditor/editRule.ivp` for a model (default:
`discount` of `rule-engine-test`), changes a rule in the KIE editor, lets the DMN engine check it, saves it as a draft
(never live) and checks a model the DMN engine rejects. Then it opens the dialog in an iframe, as the Portal does,
and closes it: the parent page must hear of it. Every request that leaves the engine is blocked and counts as a
failure.

```
cd internal/editor-smoke
npm install                          # once
npm run smoke -- --url=http://localhost:8080/~Developer-<workspace>/Developer-<workspace>/ [--model=discount]
```

Screenshots land in `.preview/`. Needs Node.js 22 or newer and Chrome or Edge (set `CHROME_PATH` if neither is
found).
