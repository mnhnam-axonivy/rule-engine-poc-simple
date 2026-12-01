package com.axonivy.utils.rule.engine.mapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import com.axonivy.utils.rule.engine.mapping.internal.BeanProperties;

/**
 * Maps the inputs and results of a decision to the fields of the same name, as Smart Workflow maps agent results.
 * Only the object's own fields count, not those of nested objects. Case, blanks and separators are ignored, so
 * <code>Risk Level</code> finds <code>riskLevel</code>.
 */
public final class ObjectMapping {

  private interface Errors {
    String NO_OBJECT = "There is no object to read the input(s) %s from.";
    String NO_FIELD = "%s has no field for the input(s) %s: it needs a field named like each input.";
    String UNSUPPORTED = "The field '%s' of %s cannot be an input: %s";
    String WRONG_TYPE = "The input '%s' has the type %s, but the field '%s' of %s is a %s.";
    String UNWRITABLE = "The result '%s' cannot fill the field '%s' of %s: %s";
    String NOT_ONE_ROW = "The decision '%s' has the output columns %s, but its result is not one row of them: %s.";
    String NOT_CREATED = "No object of %s can be created for the results: it needs a public constructor without "
        + "parameters, as a data class has. %s";
  }

  private ObjectMapping() {}

  /**
   * @param source may be null if there are no inputs
   * @param types the type the model declares for each input, by input name
   * @return each input's JSON value for the DMN engine: a String, Number, Boolean or null
   * @throws IllegalArgumentException if a field is missing, or its value does not match the input type
   */
  public static Map<String, Object> read(Object source, List<String> inputs, Map<String, String> types) {
    var values = new LinkedHashMap<String, Object>();
    if (inputs.isEmpty()) {
      return values;
    }
    if (source == null) {
      throw new IllegalArgumentException(Errors.NO_OBJECT.formatted(inputs));
    }
    var missing = new ArrayList<String>();
    for (String input : inputs) {
      var property = property(source.getClass(), input);
      if (property.isEmpty()) {
        missing.add(input);
        continue;
      }
      Object value = json(source, property.get());
      var declared = DmnType.ofDmn(types.get(input));
      var actual = DmnType.ofValue(value);
      if (actual.isPresent() && !actual.equals(declared)) {
        throw new IllegalArgumentException(Errors.WRONG_TYPE.formatted(input, types.get(input), property.get().name(),
            described(source), actual.get().dmnName()));
      }
      values.put(input, value);
    }
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException(Errors.NO_FIELD.formatted(described(source), missing));
    }
    return values;
  }

  /**
   * Writes the results into the target's fields. A single result goes to the field named like its decision. A
   * decision with several output columns gives one row, and each column goes to the field of the same name. Results
   * without a matching field are skipped.
   *
   * @param results by decision name
   * @param columns the output columns of a decision that has several; empty for any other
   * @return the names of the fields written
   * @throws IllegalArgumentException if a field cannot take its result
   */
  public static List<String> write(Object target, Map<String, Object> results, Function<String, List<String>> columns) {
    var written = new ArrayList<String>();
    for (var result : results.entrySet()) {
      String decision = result.getKey();
      List<String> decisionColumns = columns.apply(decision);
      if (decisionColumns.isEmpty()) {
        write(target, decision, result.getValue()).ifPresent(written::add);
        continue;
      }
      Map<?, ?> row = row(decision, decisionColumns, result.getValue());
      for (String column : decisionColumns) {
        write(target, column, row.get(column)).ifPresent(written::add);
      }
    }
    return written;
  }

  /** @throws IllegalArgumentException if the type has no public no-argument constructor */
  public static Object newInstance(Class<?> type) {
    try {
      return type.getConstructor().newInstance();
    } catch (ReflectiveOperationException | RuntimeException ex) {
      throw new IllegalArgumentException(Errors.NOT_CREATED.formatted(type.getName(), ex.getMessage()), ex);
    }
  }

  private static Optional<String> write(Object target, String name, Object value) {
    var property = property(target.getClass(), name);
    if (property.isEmpty()) {
      return Optional.empty();
    }
    try {
      property.get().write(target, ValueConverter.fromJson(value, property.get().type()));
    } catch (IllegalArgumentException | IllegalStateException ex) {
      throw new IllegalArgumentException(
          Errors.UNWRITABLE.formatted(name, property.get().name(), described(target), ex.getMessage()), ex);
    }
    return Optional.of(property.get().name());
  }

  private static Object json(Object source, BeanProperties.Property property) {
    try {
      return ValueConverter.toJson(property.read(source));
    } catch (IllegalArgumentException | IllegalStateException ex) {
      throw new IllegalArgumentException(
          Errors.UNSUPPORTED.formatted(property.name(), described(source), ex.getMessage()), ex);
    }
  }

  /** Returns the one row of a decision with several output columns; empty if no rule matched. */
  private static Map<?, ?> row(String decision, List<String> columns, Object value) {
    if (value == null) {
      return Map.of();
    }
    if (value instanceof Map<?, ?> entries) {
      return entries;
    }
    throw new IllegalArgumentException(Errors.NOT_ONE_ROW.formatted(decision, columns, value));
  }

  /** Finds the field of the same name: first exactly, then ignoring case, blanks and separators. */
  private static Optional<BeanProperties.Property> property(Class<?> type, String name) {
    String fieldName = FeelNames.toFieldName(name);
    var exact = BeanProperties.find(type, fieldName);
    if (exact.isPresent()) {
      return exact;
    }
    String wanted = normalize(fieldName);
    return BeanProperties.of(type).stream()
        .filter(property -> normalize(property.name()).equals(wanted))
        .findFirst();
  }

  /** Strips case, blanks and separators, so <code>Risk Level</code> matches <code>riskLevel</code>. */
  static String normalize(String name) {
    var normalized = new StringBuilder();
    for (char character : name.toCharArray()) {
      if (Character.isLetterOrDigit(character)) {
        normalized.append(Character.toLowerCase(character));
      }
    }
    return normalized.toString();
  }

  private static String described(Object object) {
    return object.getClass().getSimpleName();
  }
}
