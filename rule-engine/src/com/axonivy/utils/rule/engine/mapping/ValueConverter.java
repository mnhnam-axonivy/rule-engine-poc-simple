package com.axonivy.utils.rule.engine.mapping;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Converts between process data and the DMN engine's JSON values: text, number and boolean. {@link DmnType} lists the
 * mapped process data types. Other types are refused in both directions.
 */
public final class ValueConverter {

  private interface Errors {
    String UNSUPPORTED_VALUE = "its value has the type %s. Supported are " + DmnType.JAVA_NAMES + ".";
    String UNSUPPORTED_FIELD = "the field has the type %s. Supported are " + DmnType.JAVA_NAMES + ".";
    String MISMATCH = "The value '%s' (%s) cannot be converted to %s";
  }

  private ValueConverter() {}

  /**
   * @param value a field value of the input object
   * @return the JSON value for the DMN engine: a String, Number, Boolean or null
   * @throws IllegalArgumentException if the value's type is not supported
   */
  public static Object toJson(Object value) {
    if (value == null || DmnType.ofValue(value).isPresent()) {
      return value;
    }
    throw new IllegalArgumentException(Errors.UNSUPPORTED_VALUE.formatted(value.getClass().getSimpleName()));
  }

  /**
   * @param json a decision result value
   * @param target the type of the field that receives the value
   * @return the value converted to the target type; null if json is null
   * @throws IllegalArgumentException if the field type is not supported, or the value does not fit it
   */
  public static Object fromJson(Object json, Type target) {
    DmnType type = DmnType.ofJava(target)
        .orElseThrow(() -> new IllegalArgumentException(Errors.UNSUPPORTED_FIELD.formatted(simpleName(target))));
    if (json == null) {
      return null;
    }
    if (DmnType.ofValue(json).orElse(null) != type) {
      throw mismatch(json, target, null);
    }
    try {
      return type == DmnType.NUMBER ? toNumber((Number) json, (Class<?>) target) : json;
    } catch (ArithmeticException ex) {
      throw mismatch(json, target, ex);
    }
  }

  /** @throws ArithmeticException if the number has decimals or is too large for a whole number type */
  private static Object toNumber(Number json, Class<?> type) {
    BigDecimal number = json instanceof BigDecimal decimal ? decimal : new BigDecimal(json.toString());
    if (type == Integer.class || type == int.class) {
      return number.intValueExact();
    }
    if (type == Long.class || type == long.class) {
      return number.longValueExact();
    }
    if (type == Double.class || type == double.class) {
      return number.doubleValue();
    }
    if (type == Float.class || type == float.class) {
      return number.floatValue();
    }
    if (type == Short.class || type == short.class) {
      return number.shortValueExact();
    }
    if (type == Byte.class || type == byte.class) {
      return number.byteValueExact();
    }
    if (type == BigInteger.class) {
      return number.toBigIntegerExact();
    }
    if (type == BigDecimal.class) {
      return number;
    }
    return wholeOrDecimal(number);
  }

  /** For an Ivy 'Number' field, whose type is java.lang.Number. Whole numbers stay whole. */
  private static Number wholeOrDecimal(BigDecimal number) {
    if (number.stripTrailingZeros().scale() > 0) {
      return number.doubleValue();
    }
    try {
      return number.intValueExact();
    } catch (ArithmeticException tooLarge) {
      try {
        return number.longValueExact();
      } catch (ArithmeticException evenLarger) {
        return number;
      }
    }
  }

  private static String simpleName(Type type) {
    return type instanceof Class<?> raw ? raw.getSimpleName() : type.getTypeName();
  }

  private static IllegalArgumentException mismatch(Object json, Type type, Exception cause) {
    return new IllegalArgumentException(
        Errors.MISMATCH.formatted(json, json.getClass().getSimpleName(), simpleName(type)), cause);
  }
}
