package com.axonivy.utils.rule.engine.mapping;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;
import java.util.Set;

/**
 * The supported types: text, number and boolean. Each is a DMN type and the process data types mapped to it.
 *
 * <table>
 * <caption>The supported types</caption>
 * <tr><th>DMN</th><th>Process data</th></tr>
 * <tr><td>string</td><td>String</td></tr>
 * <tr><td>boolean</td><td>Boolean, boolean</td></tr>
 * <tr><td>number</td><td>Number, Integer, Long, Short, Byte, Double, Float, BigDecimal, BigInteger and their
 * primitives</td></tr>
 * </table>
 *
 * <p>Every other type is refused: date, time, duration, enum, data class, list, and a model input or result with no
 * type or <code>Any</code>. {@link ValueConverter} checks the field values, and
 * {@link com.axonivy.utils.rule.engine.dmn.UnsupportedTypes} checks the types a model declares.</p>
 */
public enum DmnType {

  STRING("string"),
  BOOLEAN("boolean"),
  NUMBER("number");

  /** The supported type names in a .dmn file, for messages. */
  public static final String DMN_NAMES = "string, number and boolean";
  /** The supported Java field types, for messages. */
  public static final String JAVA_NAMES = "String, Boolean and Number (Integer, Long, Double, Float, BigDecimal and the like)";

  private static final Set<Class<?>> BOOLEANS = Set.of(Boolean.class, boolean.class);
  private static final Set<Class<?>> NUMBERS = Set.of(
      Number.class, Integer.class, Long.class, Short.class, Byte.class, Double.class, Float.class,
      BigDecimal.class, BigInteger.class,
      int.class, long.class, short.class, byte.class, double.class, float.class);

  private final String dmnName;

  DmnType(String dmnName) {
    this.dmnName = dmnName;
  }

  /** Returns the type name in a .dmn file, e.g. <code>number</code>. */
  public String dmnName() {
    return dmnName;
  }

  /**
   * @param name the type of an input or result as {@link com.axonivy.utils.rule.engine.dmn.DmnModelInfo} reads it
   * @return the supported type of that name; empty for any other, including no type and Any
   */
  public static Optional<DmnType> ofDmn(String name) {
    for (DmnType type : values()) {
      if (type.dmnName.equals(name)) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }

  /** Returns the DMN type for the declared type of a process data field; empty if it is not supported. */
  public static Optional<DmnType> ofJava(Type type) {
    if (type == String.class) {
      return Optional.of(STRING);
    }
    if (BOOLEANS.contains(type)) {
      return Optional.of(BOOLEAN);
    }
    if (NUMBERS.contains(type)) {
      return Optional.of(NUMBER);
    }
    return Optional.empty();
  }

  /** Returns the DMN type of a process data value; empty for null or an unsupported type. */
  public static Optional<DmnType> ofValue(Object value) {
    return value == null ? Optional.empty() : ofJava(value.getClass());
  }
}
