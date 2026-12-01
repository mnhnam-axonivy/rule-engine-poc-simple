package com.axonivy.utils.rule.engine.decision;

import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineTimeoutException;

import ch.ivyteam.ivy.bpm.error.BpmError;

/**
 * BPMN errors of a decision, raised by the callable <code>RuleEngine/Decide</code> and by
 * <code>RuleEngine.decide</code>. Catch them with an Error Boundary Event on the Call Sub element or an Error Start
 * Event. The code <code>rule:engine</code> catches all of them.
 */
public final class RuleErrors {

  /** The DMN engine cannot be reached: wrong URL, stopped container or network problem. */
  public static final String UNREACHABLE = "rule:engine:unreachable";
  /** The DMN engine did not answer within the timeout. */
  public static final String TIMEOUT = "rule:engine:timeout";
  /** Unknown model or decision, invalid DMN file, or failed evaluation. */
  public static final String DMN = "rule:engine:dmn";
  /** No decision given, or the objects do not map to the decision. */
  public static final String MAPPING = "rule:engine:mapping";

  /** Error attribute with the engine's error code, e.g. MODEL_NOT_FOUND or EVALUATION_FAILED. */
  public static final String ATTRIBUTE_CODE = "ruleEngineCode";
  /** Error attribute with the DMN engine's findings as text. */
  public static final String ATTRIBUTE_DETAILS = "ruleEngineDetails";
  /** Error attribute with the model name. */
  public static final String ATTRIBUTE_MODEL = "ruleEngineModel";

  private RuleErrors() {}

  public static BpmError mapping(String message) {
    return BpmError.create(MAPPING).withMessage(message).build();
  }

  public static BpmError mapping(String message, Throwable cause) {
    return BpmError.create(MAPPING).withMessage(message).withCause(cause).build();
  }

  public static BpmError of(RuleEngineException ex, String model) {
    var error = BpmError.create(code(ex))
        .withMessage(ex.getMessage())
        .withCause(ex)
        .withAttribute(ATTRIBUTE_MODEL, model);
    if (ex instanceof RuleEngineApiException api) {
      error.withAttribute(ATTRIBUTE_CODE, api.code());
      if (!api.details().isEmpty()) {
        var details = new StringBuilder();
        api.details().forEach(detail -> details.append(detail.severity()).append(": ")
            .append(detail.message()).append('\n'));
        error.withAttribute(ATTRIBUTE_DETAILS, details.toString().strip());
      }
    }
    return error.build();
  }

  /** A call without an answer, e.g. from a stopped container or a failed connection, is unreachable. */
  private static String code(RuleEngineException ex) {
    if (ex instanceof RuleEngineTimeoutException) {
      return TIMEOUT;
    }
    return ex instanceof RuleEngineApiException ? DMN : UNREACHABLE;
  }
}
