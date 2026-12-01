# Axon Ivy Rules Engine

Replacement of the built-in Drools engine of Axon Ivy: DMN rules are evaluated by the DMN engine of Apache KIE, in a
container next to the Ivy Engine, and are used in processes through the callable **`RuleEngine/Decide`**.

The simple variant of [rule-engine-poc](https://github.com/mnhnam-axonivy/rule-engine-poc): no VS Code extension, no
changed process editor and no program element. A process calls `RuleEngine/Decide` with a Call Sub element, as the
Portal calls the agent of Smart Workflow: the decision, the object its inputs are read from, and the type of the
object that takes the results. It works in the released Designer. The
DMN engine is the JIT runner of Apache KIE in a container, called over REST.

```
 Axon Ivy                                        DMN engine (container of Apache KIE, no data)
 ┌───────────────────────────────┐              ┌──────────────────────────────────────┐
 │ Ivy project                   │              │ Apache KIE JIT runner                │
 │   dmn/*.dmn                   │  validate    │   POST /jitdmn/validate              │
 │   process with a Call Sub     │ ───────────► │   POST /jitdmn/dmnresult             │
 │   of RuleEngine/Decide        │  evaluate    │ DMN engine (Drools DMN, interpreted) │
 │ rule-engine connector         │ ◄─────────── │ Every call carries the DMN file,     │
 │   versions: files of the app  │   JSON       │ nothing is kept                      │
 │   client, mapping of objects  │              │                                      │
 │   DMN editor (KIE, bundled)   │              │                                      │
 └───────────────────────────────┘              └──────────────────────────────────────┘
```

## Modules

| Module | Content |
| --- | --- |
| [rule-engine](rule-engine) | Ivy connector: the callable `RuleEngine/Decide`, the versions of the models in the file area of the application (`VersionStore`), client of the DMN engine container, mapping and the Java API `RuleEngine`. |
| [rule-engine-test](rule-engine-test) | Tests of the connector: with a mocked DMN engine and against the real container. |
| [portal](portal), [portal-components](portal-components) | Axon Ivy Portal 14.0.1.2, built from source. Build it with `mvn install -f portal-components` and `mvn verify -f portal`. |

## Build and test

Java 25 and Maven. The Ivy modules are built with the project-build-plugin, which runs the tests in an Ivy engine.

| Command | What runs |
| --- | --- |
| `mvn verify` | The tests of the connector with a mocked DMN engine. No Docker. |

A Maven build rewrites the `target` folders of the projects that a running Designer uses: stop the engine of the
Designer first, or it redeploys the application.
