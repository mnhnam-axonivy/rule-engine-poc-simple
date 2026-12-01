package com.axonivy.utils.rule.engine.utils;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import ch.ivyteam.ivy.environment.Ivy;

/** Reads the application's variables. A value that is not set or not readable gives the default. */
public final class IvyVar {

  private IvyVar() {}

  /** Accepts "true" and "false" in any case. Any other value gives the default. */
  public static boolean bool(String name, boolean defaultValue) {
    String value = StringUtils.trimToEmpty(Ivy.var().get(name));
    if (Boolean.TRUE.toString().equalsIgnoreCase(value)) {
      return true;
    }
    if (Boolean.FALSE.toString().equalsIgnoreCase(value)) {
      return false;
    }
    return defaultValue;
  }

  /** @return the trimmed value, empty if it is not set */
  public static String text(String name) {
    return StringUtils.trimToEmpty(Ivy.var().get(name));
  }

  public static double decimal(String name, double defaultValue) {
    return NumberUtils.toDouble(StringUtils.trimToEmpty(Ivy.var().get(name)), defaultValue);
  }
}
