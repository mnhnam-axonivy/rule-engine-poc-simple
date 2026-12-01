package com.axonivy.utils.rule.engine;

import com.axonivy.utils.rule.engine.engine.RuleEngineClient;

/**
 * Java API of the Axon Ivy Rules Engine.
 * <p>Decisions are evaluated by the DMN engine container, the Apache KIE JIT runner, configured by the variables
 * <code>RuleEngine.*</code> ({@link RuleEngineClient}).</p>
 */
public final class RuleEngine {

  private interface Errors {
    String NOT_CONFIGURED = "The URL of the DMN engine is not configured. Set the variable %s.";
  }

  private RuleEngine() {}

  /** Returns a client of the DMN engine container, configured by the variables <code>RuleEngine.*</code>. */
  public static RuleEngineClient client() {
    return client(RuleEngineConfig.fromVariables());
  }

  public static RuleEngineClient client(RuleEngineConfig config) {
    if (config.url().isBlank()) {
      throw new IllegalStateException(Errors.NOT_CONFIGURED.formatted(RuleEngineConfig.Var.URL));
    }
    return RuleEngineClient.builder()
        .baseUrl(config.url())
        .connectTimeout(config.connectTimeout())
        .readTimeout(config.timeout())
        .logRequests(config.logRequests())
        .build();
  }
}
