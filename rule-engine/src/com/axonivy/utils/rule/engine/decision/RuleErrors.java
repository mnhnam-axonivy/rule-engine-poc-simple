package com.axonivy.utils.rule.engine.decision;

import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineTimeoutException;

import ch.ivyteam.ivy.bpm.error.BpmError;

/**
 * The BPMN errors of a decision, raised by the callable <code>RuleEngine/Decide</code> and by
 * <code>RuleEngine.decide</code>. Catch them with an Error Boundary Event on the Call Sub element or an Error Start
 * Event; <code>rule:engine</code> catches all of them.
 */
public final class RuleErrors {

  /** The DMN engine cannot be reached: container down, wrong URL or network problem. */
  public static final String UNREACHABLE = "rule:engine:unreachable";
  /** The DMN engine did not answer within the timeout. */
  public static final String TIMEOUT = "rule:engine:timeout";
  /** The call was refused: unknown model or decision, invalid DMN file or a failed evaluation. */
  public static final String DMN = "rule:engine:dmn";
  /** No decision is given, or the objects cannot be mapped to the decision. */
  public static final String MAPPING = "rule:engine:mapping";

  /** Attribute of the BPMN error: error code, e.g. MODEL_NOT_FOUND or EVALUATION_FAILED. */
  public static final String ATTRIBUTE_CODE = "ruleEngineCode";
  /** Attribute of the BPMN error: findings of the DMN engine as text. */
  public static final String ATTRIBUTE_DETAILS = "ruleEngineDetails";
  /** Attribute of the BPMN error: name of the model. */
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

  /** A call that got no answer, e.g. a container that is down or a failed connection, is unreachable. */
  private static String code(RuleEngineException ex) {
    if (ex instanceof RuleEngineTimeoutException) {
      return TIMEOUT;
    }
    return ex instanceof RuleEngineApiException ? DMN : UNREACHABLE;
  }
}
