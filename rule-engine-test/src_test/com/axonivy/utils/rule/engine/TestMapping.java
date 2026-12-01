package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.mapping.DmnType;
import com.axonivy.utils.rule.engine.mapping.ObjectMapping;
import com.axonivy.utils.rule.engine.mapping.ValueConverter;
import com.axonivy.utils.rule.engine.mapping.internal.BeanProperties;
import com.axonivy.utils.rule.engine.test.Customer;
import com.axonivy.utils.rule.engine.test.Segment;
import com.axonivy.utils.rule.engine.test.TestData;

import ch.ivyteam.ivy.environment.IvyTest;
import ch.ivyteam.ivy.scripting.objects.Date;

/**
 * Mapping between Ivy data classes and DMN: the types, their values, and the fields of an object by their names.
 */
@IvyTest
class TestMapping {

  @Test
  void dataClassProperties_areFoundInDeclarationOrder() {
    assertThat(BeanProperties.of(Customer.class)).extracting(BeanProperties.Property::name)
        .containsExactly("name", "segment", "age", "vip", "birthday", "lastContact", "tags", "address");
  }

  /** The type mapping of this version: a text, a number and a truth value. */
  @Test
  void typesOfProcessData_andTheirDmnTypes() throws Exception {
    assertThat(DmnType.ofJava(String.class)).contains(DmnType.STRING);
    assertThat(List.of(Boolean.class, boolean.class)).allMatch(type -> DmnType.ofJava(type).orElseThrow() == DmnType.BOOLEAN);
    assertThat(List.of(Number.class, Integer.class, Long.class, Double.class, Float.class, BigDecimal.class, int.class,
        double.class)).allMatch(type -> DmnType.ofJava(type).orElseThrow() == DmnType.NUMBER);
    assertThat(List.of(Date.class, Segment.class, Customer.class, Object.class,
        TestData.class.getMethod("getLabels").getGenericReturnType())).as("a date, an enum, a data class, a list")
        .allMatch(type -> DmnType.ofJava(type).isEmpty());

    assertThat(DmnType.ofDmn("number")).contains(DmnType.NUMBER);
    assertThat(List.of("date", "structure", "list of number", "Any")).allMatch(type -> DmnType.ofDmn(type).isEmpty());
    assertThat(DmnType.ofDmn(null)).as("no type is not supported either").isEmpty();
  }

  @Test
  void valuesOfProcessData_goToTheDmnEngineAsTheyAre() {
    assertThat(ValueConverter.toJson("Gold")).isEqualTo("Gold");
    assertThat(ValueConverter.toJson(new BigDecimal("1.50"))).isEqualTo(new BigDecimal("1.50"));
    assertThat(ValueConverter.toJson(true)).isEqualTo(true);
    assertThat(ValueConverter.toJson(null)).isNull();

    for (Object other : List.of(new Date(2026, 1, 5), Segment.SILVER, new Customer(), List.of("a"))) {
      assertThatThrownBy(() -> ValueConverter.toJson(other)).as(other.getClass().getSimpleName())
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("its value has the type " + other.getClass().getSimpleName())
          .hasMessageContaining("Supported are String, Boolean and Number");
    }
  }

  @Test
  void resultsOfADecision_becomeValuesOfTheField() {
    assertThat(ValueConverter.fromJson("Gold", String.class)).isEqualTo("Gold");
    assertThat(ValueConverter.fromJson(true, Boolean.class)).isEqualTo(true);
    assertThat(ValueConverter.fromJson(new BigDecimal("3"), Integer.class)).isEqualTo(3);
    assertThat(ValueConverter.fromJson(new BigDecimal("3.5"), Double.class)).isEqualTo(3.5);
    assertThat(ValueConverter.fromJson(7, BigDecimal.class)).isEqualTo(new BigDecimal("7"));
    assertThat(ValueConverter.fromJson(new BigDecimal("3.0"), Number.class)).as("Ivy Number").isEqualTo(3);
    assertThat(ValueConverter.fromJson(new BigDecimal("3.25"), Number.class)).isEqualTo(3.25);
    assertThat(ValueConverter.fromJson(null, Integer.class)).isNull();
  }

  @Test
  void resultThatDoesNotFitTheField_isRejectedWithReadableMessage() {
    assertThatThrownBy(() -> ValueConverter.fromJson("a lot", Integer.class))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("a lot").hasMessageContaining("Integer");
    assertThatThrownBy(() -> ValueConverter.fromJson(new BigDecimal("3.5"), Integer.class)).as("no whole number")
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ValueConverter.fromJson(7, String.class)).as("a number is no text")
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cannot be converted to String");
    assertThatThrownBy(() -> ValueConverter.fromJson(List.of(1, 2), Integer.class)).as("a list is no number")
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ValueConverter.fromJson(null, Date.class)).as("a field of another type takes no result")
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("the field has the type Date").hasMessageContaining("Supported are String, Boolean and Number");
  }

  /** The fields of an object, found by their names: exactly, or apart from case, blanks and separators. */
  @Test
  void fieldsOfAnObject_areFoundByName() {
    var data = new TestData();
    data.setAmount(5);
    data.setNextStep("Route to CFO");
    assertThat(ObjectMapping.read(data, List.of("amount", "Next Step"), Map.of("amount", "number", "Next Step", "string")))
        .containsEntry("amount", 5).containsEntry("Next Step", "Route to CFO");
    assertThatThrownBy(() -> ObjectMapping.read(data, List.of("city"), Map.of("city", "string")))
        .as("only the fields of the object itself, not those of an object in it")
        .hasMessageContaining("TestData has no field for the input(s) [city]");

    var target = new TestData();
    assertThat(ObjectMapping.write(target, Map.of("Next Step", "Done", "rating", "A"), decision -> List.of()))
        .as("a result without a field is not written").containsExactly("nextStep");
    assertThat(target.getNextStep()).isEqualTo("Done");
  }
}
