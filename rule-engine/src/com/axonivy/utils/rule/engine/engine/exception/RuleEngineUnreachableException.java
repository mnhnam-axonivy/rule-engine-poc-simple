package com.axonivy.utils.rule.engine.engine.exception;

/**
 * The DMN engine cannot be reached, e.g. because of a wrong URL, a stopped container or a network problem.
 */
public class RuleEngineUnreachableException extends RuleEngineException {

  private static final long serialVersionUID = 1L;

  public RuleEngineUnreachableException(String message, Throwable cause) {
    super(message, cause);
  }
}
