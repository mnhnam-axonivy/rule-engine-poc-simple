package com.axonivy.utils.rule.engine;

import java.time.Duration;

import com.axonivy.utils.rule.engine.utils.IvyVar;

/**
 * The settings of the rule engine connector, read from the variables <code>RuleEngine.*</code>.
 *
 * @param url of the DMN engine container, e.g. <code>http://localhost:8090</code>; empty if it is not configured
 * @param timeout how long a call waits for the answer of the DMN engine
 * @param connectTimeout how long a call waits for the connection to the DMN engine
 * @param logRequests whether every call and its answer are logged
 */
public record RuleEngineConfig(
    String url,
    Duration timeout,
    Duration connectTimeout,
    boolean autoDeploy,
    boolean logRequests) {

  public interface Var {
    String URL = "RuleEngine.Url";
    String TIMEOUT_SECONDS = "RuleEngine.TimeoutSeconds";
    String CONNECT_TIMEOUT_SECONDS = "RuleEngine.ConnectTimeoutSeconds";
    String AUTO_DEPLOY = "RuleEngine.AutoDeploy";
    String LOG_REQUESTS = "RuleEngine.LogRequests";
  }

  private static final double DEFAULT_TIMEOUT_SECONDS = 10;
  private static final double DEFAULT_CONNECT_TIMEOUT_SECONDS = 5;
  private static final boolean DEFAULT_AUTO_DEPLOY = true;
  private static final boolean DEFAULT_LOG_REQUESTS = false;

  public static RuleEngineConfig fromVariables() {
    return new RuleEngineConfig(
        IvyVar.text(Var.URL),
        seconds(Var.TIMEOUT_SECONDS, DEFAULT_TIMEOUT_SECONDS),
        seconds(Var.CONNECT_TIMEOUT_SECONDS, DEFAULT_CONNECT_TIMEOUT_SECONDS),
        IvyVar.bool(Var.AUTO_DEPLOY, DEFAULT_AUTO_DEPLOY),
        IvyVar.bool(Var.LOG_REQUESTS, DEFAULT_LOG_REQUESTS));
  }

  public static Duration seconds(Number seconds) {
    return Duration.ofMillis(Math.max(1, Math.round(seconds.doubleValue() * 1000)));
  }

  /** @return the seconds of the variable; its default if it is not set, not a number or not above zero */
  private static Duration seconds(String variable, double defaultSeconds) {
    double seconds = IvyVar.decimal(variable, defaultSeconds);
    return seconds(seconds <= 0 ? defaultSeconds : seconds);
  }
}
