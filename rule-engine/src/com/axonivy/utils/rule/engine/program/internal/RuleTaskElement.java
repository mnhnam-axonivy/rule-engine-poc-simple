package com.axonivy.utils.rule.engine.program.internal;

import java.util.List;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;

import ch.ivyteam.ivy.process.program.exec.ProgramContext;

/** The Business Rule Task in its process: its name and what its mask says. */
final class RuleTaskElement {

  /** The variable that holds a new object of the results while it is assigned. */
  private static final String RESULT = "result";

  private interface Errors {
    String UNREADABLE = "The Business Rule Task '%s' cannot evaluate '%s': %s";
    String UNASSIGNABLE = "The Business Rule Task '%s' cannot assign its result to '%s': %s";
  }

  private final ProgramContext context;

  RuleTaskElement(ProgramContext context) {
    this.context = context;
  }

  /** @return the name of the element, for a message */
  String name() {
    return StringUtils.normalizeSpace(context.element().name());
  }

  /** @return what the mapping of the element says for the key, or null if it is left empty */
  String mapping(String key) {
    return StringUtils.trimToNull(context.config().get(key));
  }

  /** @return the entries selected in the decision dropdown */
  List<String> selectedDecisions() {
    return context.config().getList(Conf.DECISION);
  }

  /** @return whether the mask maps objects: one of its fields Read inputs from, Expect result of type, Map result to is set */
  boolean mapsObjects() {
    return Stream.of(Conf.INPUT, Conf.RESULT_TYPE, Conf.RESULT_MAPPING).anyMatch(key -> mapping(key) != null);
  }

  /**
   * @param fallback the expression for a field that is left empty, null for none
   * @return the value of the IvyScript expression of a field of the mask; null if it is empty or gives null
   */
  <T> T evaluate(String key, String fallback, Class<T> type) {
    String expression = mapping(key) == null ? fallback : mapping(key);
    if (expression == null) {
      return null;
    }
    try {
      return context.script().executeExpression(expression, type).orElse(null);
    } catch (RuntimeException ex) {
      throw RuleErrors.mapping(Errors.UNREADABLE.formatted(name(), expression, ex.getMessage()), ex);
    }
  }

  /** Assigns the value to what the field of the mask names, e.g. <code>in.discount = result</code>. */
  void assign(String key, Object value) {
    String target = mapping(key);
    try {
      context.script().variable(RESULT, value).executeScript(target + " = " + RESULT + ";");
    } catch (RuntimeException ex) {
      throw RuleErrors.mapping(Errors.UNASSIGNABLE.formatted(name(), target, ex.getMessage()), ex);
    }
  }
}
