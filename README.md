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

## Run it

The DMN engine is the image `apache/incubator-kie-kogito-jit-runner` of Apache KIE, the same release as the DMN
editor of the connector:

```bash
docker run -d --name axonivy-rule-engine -p 127.0.0.1:8090:8080 --restart unless-stopped \
       apache/incubator-kie-kogito-jit-runner:10.2.0
```

| Part | What it does |
| --- | --- |
| `-p 127.0.0.1:8090:8080` | The engine on `http://localhost:8090`, the default of `RuleEngine.Url`, reachable from this host only. It has no authentication: run it where only the Ivy Engine reaches it. Another port: `-p 127.0.0.1:8091:8080`, and set `RuleEngine.Url` to it. |
| `--restart unless-stopped` | Starts the engine again with Docker, unless you stopped it. |

| To | Run |
| --- | --- |
| Stop it, start it again | `docker stop axonivy-rule-engine`, `docker start axonivy-rule-engine` |
| See why it does not start | `docker logs axonivy-rule-engine` |
| Use a new image | `docker rm -f axonivy-rule-engine`, then `docker run` as above. Nothing is lost: the container keeps nothing. |

## Build and test

Java 25 and Maven. The Ivy modules are built with the project-build-plugin, which runs the tests in an Ivy engine.

| Command | What runs |
| --- | --- |
| `mvn verify` | The tests of the connector with a mocked DMN engine. No Docker. |

A Maven build rewrites the `target` folders of the projects that a running Designer uses: stop the engine of the
Designer first, or it redeploys the application.

## Packages of the connector

Like Smart Workflow: a package per feature with its API, the details in `internal`, the data types in `entity`.
Everything is under `com.axonivy.utils.rule.engine`.

| Package | Content |
| --- | --- |
| (root) | `RuleEngine`, the Java API; `RuleEngineConfig` |
| `engine` | The DMN engine container: `RuleEngineClient` over REST, its result (`DmnResult`), findings and exceptions; in `internal` the JSON of the JIT runner and the parts of the REST client |
| `dmn` | What a `.dmn` file declares, the files of the projects, field changes and types that are not supported |
| `mapping` | DMN values and the fields of objects: types (`DmnType`), conversion (`ValueConverter`), the fields found by name (`ObjectMapping`) |
| `utils` | `JsonUtils`, `IvyVar` |

## How the REST client is built

The connector calls the DMN engine in Java, with JAX-RS on the REST client of Axon Ivy:

- `engine.RuleEngineClient`, built by `RuleEngine.client()` from the variables (`baseUrl`, timeouts,
  `logRequests`): `validate(dmn)`, `evaluate(dmn, input)` and `isReady()`. Each method is one JAX-RS call on the REST
  client `ruleEngine` of rest-clients.yaml (`Ivy.rest().client`), so the calls appear in the tracing of the engine,
  and rest-clients.yaml is the place for TLS settings. Failures become exceptions for unreachable, timeout and error
  answers (`engine.internal.ExceptionMapper`); a model the engine cannot read is `INVALID_MODEL`.
- `engine.internal.JitDmn` holds the JSON of the JIT runner; `engine.DmnResult` is what the connector reads from it:
  every decision with its result, status and findings.
- `engine.internal.RuntimeUrlFeature`, registered on `ruleEngine`: sends each call to the base URL of the client
  (the variable `RuleEngine.Url`) and keeps the path of the call. `RequestLogFilter` logs the calls when
  `RuleEngine.LogRequests` is on.
- Tests replace the DMN engine by `MockDmnEngine`, a REST service of the test project with the endpoints of the JIT
  runner.

## Decisions taken in this implementation

- **One Ivy connector, the DMN engine of Apache KIE.** `rule-engine` holds everything of ours: the versions, the
  client, the mapping and the editor. The container is the JIT runner of Apache KIE as it is published; there is
  no image to build and no code of ours in it.
- **A `.dmn` file is written with the DMN editor**, e.g. the Apache KIE DMN editor for VS Code, and put into the
  folder `dmn` of the project. `RuleEngine/Decide` evaluates decisions of existing files.
- **Mapping by name**: an input reads the field with its name of the input object, a result fills the field with
  its name; a field of another type is a mapping error. A process whose fields have other names, or are spread over
  several objects, hands over an object made for the decision, e.g. of a data class with the names of the inputs.
- **Model names**: the name of a model is the file name of the `.dmn` file.
- **Packed projects**: an engine keeps a deployed project as its `.iar`; `Project.directory()` is then that file.
  `ProjectDmnFiles` reads the `.dmn` files from it as a zip (under `META-INF/ivy`), so `RuleEngine/Decide` and the
  Portal find them on an engine as in the Designer. Writing a file (`RuleEngine.export`) needs the project
  folder of the Designer.
