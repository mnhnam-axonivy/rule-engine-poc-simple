package com.axonivy.utils.rule.engine.program.internal;

import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.mapping.ObjectMapping;

import ch.ivyteam.ivy.bpm.error.BpmError;
import ch.ivyteam.ivy.environment.Ivy;
import ch.ivyteam.ivy.process.program.exec.ProgramContext;

/**
 * Runs a Business Rule Task: reads the inputs of the decision, lets the DMN engine evaluate the active version of the
 * model and writes the results, as its mask says, the way Smart Workflow maps the result of an agent:
 * <ul>
 * <li>each input reads the field with its name of the object of <i>Read inputs from</i>, the process data if it is
 * empty;</li>
 * <li>with <i>Expect result of type</i>, a new object of that class gets each result in the field with its name and is
 * assigned to <i>Map result to</i>; without it, each result fills the field with its name of the object of <i>Map
 * result to</i>, or of the input object.</li>
 * </ul>
 * An element with none of these fields set reads the mapping of a process of rule-engine-poc, a key per input and
 * result, or, if it has none either, finds the fields by name anywhere in the process data (see {@link NameMapping}).
 * <p>Inputs and results are texts, numbers and truth values, see {@link com.axonivy.utils.rule.engine.mapping.DmnType}. A
 * decision with another type is not evaluated, and a field of another type is not mapped: both are a mapping
 * error.</p>
 */
public class RuleTaskExecutor {

  /** Prefix of the case custom field that stores the model version that produced the result. */
  public static final String VERSION_FIELD_PREFIX = "ruleVersion_";

  private interface Errors {
    String NO_TARGET = "The Business Rule Task '%s' expects a result of type %s, but 'Map result to' is empty: name "
        + "where the result goes, e.g. in.discount.";
    String NO_OBJECT = "The Business Rule Task '%s' has no object for its results: '%s' gives null.";
    String MAPPING = "The Business Rule Task '%s': %s";
  }

  private interface Logs {
    String BY_NAME = "Rule engine: the Business Rule Task '%s' maps nothing of %s: it finds the inputs and results by "
        + "name in the process data.";
    String NOTHING_WRITTEN = "Rule engine: the Business Rule Task '%s' wrote no result of %s: %s has no field named "
        + "like one of them.";
  }

  private final ProgramContext context;
  private final RuleTaskElement element;

  public RuleTaskExecutor(ProgramContext context) {
    this.context = context;
    this.element = new RuleTaskElement(context);
  }

  public void execute() {
    try {
      RuleSelection selection = RuleSelection.of(element);
      try {
        var call = DecisionCall.prepare(selection, "The Business Rule Task '" + element.name() + "'");
        if (element.mapsObjects()) {
          evaluateWithObjects(call);
        } else {
          evaluateWithProcessData(call, new ProcessData(context));
        }
      } catch (RuleEngineException ex) {
        throw RuleErrors.of(ex, selection.model());
      }
    } catch (BpmError error) {
      throw error;
    } catch (RuleEngineException ex) {
      throw RuleErrors.of(ex, null);
    } catch (IllegalArgumentException | IllegalStateException ex) {
      throw RuleErrors.mapping(ex.getMessage(), ex);
    }
  }

  /** The mask of this version: the fields of objects, found by their names. */
  private void evaluateWithObjects(DecisionCall call) {
    Object source = element.evaluate(Conf.INPUT, ProcessData.VARIABLE, Object.class);
    Class<?> resultType = element.evaluate(Conf.RESULT_TYPE, null, Class.class);
    if (resultType != null && element.mapping(Conf.RESULT_MAPPING) == null) {
      throw RuleErrors.mapping(Errors.NO_TARGET.formatted(element.name(), resultType.getName()));
    }
    try {
      var results = call.evaluate(ObjectMapping.read(source, call.inputs(), call.info().inputTypes()));
      Object target = resultType != null ? ObjectMapping.newInstance(resultType) : resultObject(source);
      var written = ObjectMapping.write(target, results, call::columns);
      if (written.isEmpty()) {
        Ivy.log().warn(Logs.NOTHING_WRITTEN.formatted(element.name(), call.selection().described(),
            target.getClass().getSimpleName()));
      }
      if (resultType != null) {
        element.assign(Conf.RESULT_MAPPING, target);
      }
    } catch (IllegalArgumentException ex) {
      throw RuleErrors.mapping(Errors.MAPPING.formatted(element.name(), ex.getMessage()), ex);
    }
  }

  /** @return the object whose fields the results fill: the one of Map result to, or the input object */
  private Object resultObject(Object source) {
    if (element.mapping(Conf.RESULT_MAPPING) == null) {
      return source;
    }
    Object target = element.evaluate(Conf.RESULT_MAPPING, null, Object.class);
    if (target == null) {
      throw RuleErrors.mapping(Errors.NO_OBJECT.formatted(element.name(), element.mapping(Conf.RESULT_MAPPING)));
    }
    return target;
  }

  /** A process of rule-engine-poc: a key per input and result, or the fields found by name in the process data. */
  private void evaluateWithProcessData(DecisionCall call, ProcessData data) {
    var selection = call.selection();
    var inputMapping = new InputMapping(element, selection);
    var resultMapping = new ResultMapping(element, selection, call.info());
    boolean byName = !inputMapping.mapsAny(call.inputs()) && !resultMapping.mapsAny();
    if (byName) {
      Ivy.log().debug(Logs.BY_NAME.formatted(element.name(), selection.described()));
    }
    var input = byName ? NameMapping.input(call.inputs(), data, selection.described(), element.name())
        : inputMapping.read(call.inputs(), call.info().inputTypes(), data);
    var results = call.evaluate(input);
    if (data.type() == null) {
      return;
    }
    if (byName) {
      NameMapping.results(results, data);
    } else {
      resultMapping.write(results, data);
    }
  }
}
