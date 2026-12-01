# Axon Ivy Rules Engine

Use business rules in your processes without writing code. Rules are modelled as
[DMN](https://www.omg.org/dmn/) decision tables, live as `.dmn` files in your Ivy project and are evaluated
by the DMN engine of Apache KIE, which runs in a container next to the Axon Ivy Engine.

The Axon Ivy Rules Engine is based on Kogito and Drools from the open source project Apache KIE.

- **Business Rule Task**: a process element that evaluates a decision with your process data. Its mask reads the
  inputs from the fields of an object and writes the results into the fields of an object, found by their names, the
  way Smart Workflow maps the result of an agent.
- **Rules change without deployment**: a new version of a model is live with the next evaluation.
  Versions can be activated at an effective date and rolled back. They are files of your Ivy application.
- **Call it from any process**: the callable `RuleEngine/Decide` evaluates a decision with objects, for a Call Sub
  element.
- **The DMN engine as Apache KIE publishes it**: you never build an image, and the container keeps no data.
  Every evaluation carries the DMN file of the version.
- **Edit rules in the browser**: the DMN editor of Apache KIE in a dialog, project `rule-engine-editor`, for the
  Portal and any process.

## Demo

Start `InvoicePricingDemo/start.ivp`: an invoice with five lines. Its discount is decided by one decision table,
`dmn/invoice-discount.dmn`, from the customer tier and the order amount. Change the invoice, click **Apply rules**,
and see which rule decided.

| Part | What it shows |
| --- | --- |
| Dialog `InvoicePricingDialog` | The customer, the customer tier and five lines. **Apply rules** shows the order amount, the discount with its reason and the total, and the table of the version that decided, with the rule that matched marked. |
| Callable `InvoicePricing`, `price(Invoice)` | A Script sums the lines into `orderAmount`. The Business Rule Task reads the inputs `customerTier` and `orderAmount` from the fields of `in.invoice`, and writes the results `discountPercent` and `discountReason` into them. A Script applies the discount. An error comes back in `errorCode` and `errorMessage`. |
| `dmn/invoice-discount.dmn` | One decision table, hit policy FIRST: seven rules from Platinum to Standard, for orders below and from 10,000. |

Try this on the page:

1. Tier **Gold** instead of Silver: 5 % instead of 2 %.
2. **5** laptops instead of 4: the order is 10,400, and the rule for orders of 10,000 or more decides.
3. In the Portal (Rule Management), change the discount of "Silver customer" from 2 to 3 %, save and
   activate, then **Apply rules** again: the page shows the new version and its table, without a deployment. Roll back
   and it is as before.

Change a rule in the browser with the DMN editor dialog of `rule-engine-editor` (see
[Edit rules in the browser](#edit-rules-in-the-browser)). Edit the `.dmn` files of a project in VS Code with the
[Apache KIE DMN editor for VS Code](https://marketplace.visualstudio.com/items?itemName=kie-group.vscode-extension-kogito-bundle).

## Setup

### 1. Start the DMN engine

The DMN engine is the JIT runner of Apache KIE, a container that keeps no data: the versions of the models are files
of your Ivy application, which sends the file of a version with every evaluation.

```bash
docker run -d --name axonivy-rule-engine -p 127.0.0.1:8090:8080 \
       --restart unless-stopped apache/incubator-kie-kogito-jit-runner:10.2.0
```

| Part | What it does |
| --- | --- |
| `-p 127.0.0.1:8090:8080` | The engine on port 8090 of the host, reachable from the host only. |
| `--restart unless-stopped` | Starts it again with Docker, unless you stopped it. |

The engine has no authentication. Run it where only the Axon Ivy Engine reaches it: on the same host, or in a private
network of the containers.

`docker stop axonivy-rule-engine` stops it, `docker start axonivy-rule-engine` starts it again. For a new image,
remove the container with `docker rm -f axonivy-rule-engine` and run it again: nothing is lost.

Check it: `http://localhost:8090/q/health/ready`. Its API is described at `http://localhost:8090/q/swagger-ui`.

### 2. Configure the connector

Set the URL of the DMN engine in the variables of your application.

```yaml
@variables.yaml@
```

TLS: terminate it at a reverse proxy in front of the DMN engine. Trust settings of the engine side belong to the
REST client `ruleEngine` in `rest-clients.yaml`.

### 3. Use the Business Rule Task

1. Put your `.dmn` file in the folder `dmn` of your project, or write one, see
   [Write a DMN rule](#4-write-a-dmn-rule).
2. Add the element **BusinessRuleTask** from *Extensions › Program Elements* to your process.
3. Select the decision in the dropdown **DMN decision**. It lists every `.dmn` file of the project and its decisions.
4. Say where its inputs come from and where its results go. The mask is the same for every decision, as the one
   of the agent of Smart Workflow:

| Group | Field | Example | Meaning |
| --- | --- | --- | --- |
| Decision | DMN decision | `invoice-discount › discount` | The decision to evaluate: `model › decision`, or `model › all decisions`. Each entry lists the inputs and results of its decision, with their types. |
| Input | Read inputs from | `in.invoice` | Each input reads the field of this object with its name. Empty: the process data, `in`. |
| Output | Expect result of type | `com.acme.Discount.class` | A new object of this class gets each result in the field with its name. |
| Output | Map result to | `in.discount`, or `in.invoice` | With a result type: the new object is assigned to it. Without: each result fills the field with its name of this object; empty, of the input object. |

A decision with several output columns fills a field per column, each named like its column; a decision with one
output fills the field named like the decision. A result without a field is not written. Only the fields of the object
itself count, not those of an object in it; a name that only differs in case, blanks or separators finds its field
too.

Leave Input and Output empty, and each input reads, each result fills the field with its name anywhere in the process
data, also in a nested data class.

**Types.** This version maps texts, numbers and truth values, in both directions:

| DMN | Process data |
| --- | --- |
| string | String |
| number | Number, Integer, Long, Short, Byte, Double, Float, BigDecimal, BigInteger and their primitives |
| boolean | Boolean |

A field that is not set is sent as `null`. Every other type is refused, where it shows up: a date, a time, a
duration, an enum, a data class, a list. Every input and result of a model declares one of the three types: an input
or a result without a type, or with the type `Any`, is refused too.

| Where | What is checked |
| --- | --- |
| The mask of the Business Rule Task | A decision with an input or a result of another type says *not supported* in the dropdown. |
| A run of the Business Rule Task | A model with an input or a result of another type is not stored (`rule:engine:dmn`, code `UNSUPPORTED_TYPE`). Process data of another type, a field of another type, and process data that is a text where the model declares a number raise `rule:engine:mapping`. |
| The Portal and the editor | **Check** reports the types that are not supported; such a model is not saved and not activated. |

A table that gives every matching rule (hit policy COLLECT without an aggregation, RULE ORDER or OUTPUT ORDER)
gives a list, so it is not supported either. The type mapping is in one class,
`com.axonivy.utils.rule.engine.mapping.DmnType`: other types are added there.

**Traceability.** The Business Rule Task always evaluates the active version of the model. The version that
decided is stored on the case as custom field `ruleVersion_<model>`; read it in a script with
`ivy.case.customFields().stringField("ruleVersion_invoice-discount").getOrNull()`.

**Errors.** Catch them with an Error Boundary Event or an Error Start Event. The error code `rule:engine`
catches all of them.

| BPMN error | Raised when |
| --- | --- |
| `rule:engine:unreachable` | The DMN engine cannot be reached. |
| `rule:engine:timeout` | The DMN engine did not answer within `RuleEngine.TimeoutSeconds`. |
| `rule:engine:dmn` | Unknown model, no active version, unknown decision, invalid DMN file, a DMN file with a type that is not supported, failed evaluation. The error attribute `ruleEngineCode` holds the code, e.g. `NO_ACTIVE_VERSION`. |
| `rule:engine:mapping` | No decision selected, the input object has no field for an input, a result does not fit its field, or a field has a type that is not supported. |

### 4. Write a DMN rule

1. Create `dmn/<name>.dmn` in your project and open it with the [Apache KIE DMN editor for VS Code](https://marketplace.visualstudio.com/items?itemName=kie-group.vscode-extension-kogito-bundle).
   The name of the file is the name of the model; it must not be taken by another `.dmn` file of the project or of
   the projects it requires.
2. Add an input data node per input and a decision with a decision table. Give every input and every output column a
   type: `string`, `number` or `boolean`.
3. Name the inputs and outputs like the fields of the objects they map, e.g. `customerTier` for
   `in.invoice.customerTier`.
4. Write the rules, then select the decision in a Business Rule Task.

### 5. Call a decision from a process

The callable `RuleEngine/Decide` of the rule engine evaluates a decision with objects, for a Call Sub element, as the
callable of Smart Workflow serves the Portal:

| Parameter | Example | Meaning |
| --- | --- | --- |
| `decision` (String) | `"invoice-discount#discount"` | `model#decision`, or the model for all of its decisions. |
| `input` (Object) | `in.invoice` | The object the inputs read their fields from. |
| `resultType` (Class) | `com.acme.Discount.class` | The class of a new object for the results; null: the results go into the input object. |
| result `result` (Object) | `out.discount = result.result as com.acme.Discount` | The new object, or the input object. |

Its errors are those of the Business Rule Task: put an Error Boundary Event with `rule:engine` on the Call Sub
element. In Java: `RuleEngine.decide(decision, input, resultType)`.

## Edit rules in the browser

The project `rule-engine-editor` has a dialog for one rule, `com.axonivy.utils.rule.engine.editor.RuleEditor`, with
the DMN editor of Apache KIE, the one of the KIE extension for VS Code. It is a project of its own beside the
connector, which it requires, because the KIE editor is big (11 MB): the Market installs it with the demo; deploy it
with your application wherever rules are changed in the browser, also for the Portal.

It opens the active version of a model, or a version you name,
or the `.dmn` file of its project if the model is not stored yet. Select the decision in the diagram and click
**Edit** to change its table. **Check** lets the DMN engine look at it; **Save as draft** and **Save and activate**
store a new version, which the DMN engine checks first.

| Open it from | How |
| --- | --- |
| A process of a project that requires `rule-engine-editor` | A Dialog Call of `RuleEditor`, `start(String model, Integer version)`; version null opens the active one |
| A link, or a project without the dependency | The process start `RuleEditor/editRule.ivp` of `rule-engine-editor`, with the parameters `model` and `version` (optional) |
| The Axon Ivy Portal | **Edit** in Rule Management, see below: it shows the dialog in an iframe |

For now anybody may open the process start; a permission comes later. The cases it creates carry the custom field
`HIDE`, so the Portal lists neither them nor their tasks.

## Rule Management in the Axon Ivy Portal

If the Axon Ivy Portal runs in the same security context as the rule engine, its **Admin Settings** have a tab
**Rule Management** for Portal administrators (role `AXONIVY_PORTAL_ADMIN`). Without the rule engine the tab is
not there and the Portal works as before.

- The table lists the stored models with their active version, and the `.dmn` files of the projects that are not
  stored yet.
- **Edit** opens the active version in the editor dialog of `rule-engine-editor`, inside the tab; without that
  project in the application, the tab says so. **Check** lets the DMN
  engine check the model, **Save as draft** and **Save and activate** store a new version with the source
  *portal* and the user as author. A project deployment never replaces it. **Close** brings the list back.
- **Show versions** lists all versions: open any of them in the editor, activate it, or roll back.

A rule owner changes the rules of a model in the Portal: its conditions and their results. A version that also
changes its fields, the decisions with the inputs they need and the results they give, is saved as a draft and cannot
be activated: the processes map the fields of the `.dmn` file of the project. **Show versions** says on its row which
fields it changes. A developer changes the file the same way, maps the fields in the Business Rule Tasks and deploys;
then the version can be activated.

The browser talks only to the Axon Ivy Engine: the editor is a dialog on the engine, and the engine makes every
call to the DMN engine. So the DMN engine does not have to be reachable from the browsers of the users.

The inputs and results of a model are texts, numbers and truth values, see *Types* above. **Check** reports an input
or a result of another type, for example a date, and such a model is neither saved nor activated.

## Rule versions

Every change of a model is a new version. At most one version of a model is active.

The versions are files of the application, in its file area under the data directory of the engine: a folder
`rule-engine/<model>` with the `.dmn` file of every version and `versions.json`, which describes them. Back them up
with the data of the engine. In a cluster, the data directory has to be on shared storage.

| Status | Meaning |
| --- | --- |
| draft | Stored, not released. Can be evaluated explicitly for a test run. |
| approved | Released. With an effective date it becomes active at that time. |
| active | Answers the evaluations of the model. |
| retired | Was replaced or withdrawn. Stays available for a rollback. |

**Source of truth.** The Ivy project provides the initial version, the application holds the live versions.

- When a project starts and whenever a `.dmn` file has changed, the DMN engine checks the file and it is stored as a
  version with the source *project*. Content that is already stored does not create another version.
- A version from the project becomes active if no version is active yet, or if the active version also
  came from a project. So during development a saved file is live with the next evaluation.
- A version that was activated from the Portal or through the API is never replaced by a deployment.
  The version of the project is stored as draft and can be activated on purpose.
- To bring the live rules back into the project, export the version (`RuleEngine.export`).

Set `RuleEngine.AutoDeploy` to `false` if versions should only come from the Portal or the Java API.

**Java API for a Rules UI.**

```java
ModelVersion draft = RuleEngine.register("invoice-discount", dmnXml, "rule.editor", "Silver customers get 3%");
RuleEngine.approve("invoice-discount", draft.version());
RuleEngine.activate("invoice-discount", draft.version(), "rule.approver");            // live at once
RuleEngine.activate("invoice-discount", draft.version(), "rule.approver", effective);  // live at a date
RuleEngine.rollback("invoice-discount", "rule.approver");                              // back to the previous version
List<ModelVersion> versions = RuleEngine.versions("invoice-discount");
```

## Migrate decision tables from XLS

1. Convert the XLS decision table into a `.dmn` file: one column per condition and action,
   one rule per row. An AI assistant does this well; review the result in the DMN editor.
2. Run the same test cases against the old XLS rules and the new model and compare the results.
   A draft can be evaluated before it is active: `RuleEngine.evaluate(model, version, decision, input)`.
3. Only identical results count as migrated.
