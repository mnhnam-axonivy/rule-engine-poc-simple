package com.axonivy.utils.rule.engine.program.internal;

import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.mapping.ObjectMapping;

import ch.ivyteam.ivy.bpm.error.BpmError;
import ch.ivyteam.ivy.environment.Ivy;

/**
 * A decision evaluated with the fields of objects, without a Business Rule Task: <code>RuleEngine.decide</code> and the
 * callable <code>RuleEngine/Decide</code>, the way the callable of Smart Workflow serves the Portal.
 */
public final class ObjectDecision {

  private interface Errors {
    String NO_OBJECT = "No object for the results: give a result type, or an input object that takes them.";
  }

  private interface Logs {
    String NOTHING_WRITTEN = "Rule engine: no result of %s was written: %s has no field named like one of them.";
  }

  private static final String EVALUATOR = "RuleEngine.decide";

  private ObjectDecision() {}

  /**
   * @see com.axonivy.utils.rule.engine.RuleEngine#decide(String, Object, Class)
   * @throws BpmError rule:engine:mapping, rule:engine:dmn, rule:engine:timeout or rule:engine:unreachable, as the
   *         Business Rule Task throws them
   */
  public static Object decide(String decision, Object input, Class<?> resultType) {
    try {
      RuleSelection selection = RuleSelection.of(decision);
      try {
        return decide(selection, input, resultType);
      } catch (RuleEngineException ex) {
        throw RuleErrors.of(ex, selection.model());
      }
    } catch (BpmError error) {
      throw error;
    } catch (RuleEngineException ex) {
      throw RuleErrors.of(ex, null);
    } catch (IllegalArgumentException | IllegalStateException ex) {
      throw RuleErrors.mapping(EVALUATOR + ": " + ex.getMessage(), ex);
    }
  }

  private static Object decide(RuleSelection selection, Object input, Class<?> resultType) {
    var call = DecisionCall.prepare(selection, EVALUATOR);
    if (resultType == null && input == null) {
      throw new IllegalArgumentException(Errors.NO_OBJECT);
    }
    var results = call.evaluate(ObjectMapping.read(input, call.inputs(), call.info().inputTypes()));
    Object target = resultType != null ? ObjectMapping.newInstance(resultType) : input;
    if (ObjectMapping.write(target, results, call::columns).isEmpty()) {
      Ivy.log().warn(Logs.NOTHING_WRITTEN.formatted(selection.described(), target.getClass().getSimpleName()));
    }
    return target;
  }
}
