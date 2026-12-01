package com.axonivy.utils.rule.engine.mapping;

import java.util.Set;

/**
 * Maps the name of a DMN input or result back to the field it was named after. The names are equal, except that a
 * field named like a FEEL keyword gets a suffix in the model.
 */
public final class FeelNames {

  /** FEEL keywords. An expression cannot reference a variable with one of these names. */
  private static final Set<String> KEYWORDS = Set.of(
      "and", "between", "else", "every", "external", "false", "for", "function", "if", "in", "instance",
      "not", "null", "of", "or", "return", "satisfies", "some", "then", "true");

  /** Makes a keyword a usable name, e.g. <code>function</code> becomes <code>function_</code>. */
  public static final String RESERVED_SUFFIX = "_";

  private FeelNames() {}

  public static boolean isReserved(String name) {
    return name != null && KEYWORDS.contains(name);
  }

  /** Returns the field name a FEEL name was derived from, e.g. <code>function</code> for <code>function_</code>. */
  public static String toFieldName(String feelName) {
    if (feelName != null && feelName.endsWith(RESERVED_SUFFIX)) {
      var stripped = feelName.substring(0, feelName.length() - RESERVED_SUFFIX.length());
      if (isReserved(stripped)) {
        return stripped;
      }
    }
    return feelName;
  }
}
