package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.RuleEngineConfig.Var;
import com.axonivy.utils.rule.engine.decision.RuleErrors;
import com.axonivy.utils.rule.engine.test.Address;
import com.axonivy.utils.rule.engine.test.Customer;
import com.axonivy.utils.rule.engine.test.Segment;
import com.axonivy.utils.rule.engine.test.TestData;
import com.axonivy.utils.rule.engine.test.mock.MockDmnEngine;
import com.axonivy.utils.rule.engine.test.mock.TestStore;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.VersionSource;
import com.axonivy.utils.rule.engine.version.entity.VersionStatus;

import ch.ivyteam.ivy.bpm.engine.client.BpmClient;
import ch.ivyteam.ivy.bpm.engine.client.ExecutionResult;
import ch.ivyteam.ivy.bpm.engine.client.element.BpmProcess;
import ch.ivyteam.ivy.bpm.exec.client.IvyProcessTest;
import ch.ivyteam.ivy.environment.AppFixture;
import ch.ivyteam.ivy.scripting.objects.Date;
import ch.ivyteam.ivy.scripting.objects.DateTime;

import tools.jackson.databind.JsonNode;

/**
 * The callable <code>RuleEngine/Decide</code>, called by a Call Sub element of the process RuleTest, as a process
 * calls it: the test data is the input object. The versions are stored in the file area of the test application, the
 * DMN engine is replaced by {@link MockDmnEngine}.
 */
@IvyProcessTest(enableWebServer = true)
class TestDecide {

  private static final BpmProcess RULE_TEST = BpmProcess.name("RuleTest");
  /** The start whose Call Sub element writes the results into the test data, the input object. */
  private static final String INTO_THE_DATA = "decide";
  /** The start whose Call Sub element writes the results into a new Recommendation, in.recommendation. */
  private static final String INTO_A_RECOMMENDATION = "decideRecommendation";

  @BeforeEach
  public void setup(AppFixture fixture) {
    MockDmnEngine.reset();
    TestStore.clear();
    fixture.var(Var.URL, MockDmnEngine.url());
    fixture.var(Var.AUTO_DEPLOY, "true");
    fixture.var(Var.TIMEOUT_SECONDS, "10");
  }

  /** Each input reads the field of the input object with its name, the result fills the field with its name. */
  @Test
  void inputsAndResults_areTheFieldsWithTheirNames(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number", "type", "approved:boolean");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":12.5}"));
    var data = sampleData();
    data.setApproved(true);

    var execution = execute(client, INTO_THE_DATA, "mock-discount#discount", data);
    TestData result = data(execution);

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount()).as("the result discount fills in.discount").isEqualTo(12.5);
    assertThat(decidedBy(execution, "mock-discount")).as("the model version is stored on the case").isEqualTo(1);

    var call = MockDmnEngine.calls("evaluate").get(0);
    assertThat(call.dmn()).as("the file of the active version")
        .isEqualTo(VersionStore.current().content("mock-discount", 1));
    JsonNode input = call.input();
    assertThat(input.propertyNames()).as("only the inputs, not the other fields")
        .containsExactlyInAnyOrder("amount", "type", "approved");
    assertThat(input.get("amount").asInt()).as("a number").isEqualTo(1500);
    assertThat(input.get("type").asString()).as("a text").isEqualTo("Silver");
    assertThat(input.get("approved").asBoolean()).as("a truth value").isTrue();
  }

  @Test
  void fieldsThatAreNotSet_areSentAsNull(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number", "type");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":null}"));
    var data = new TestData();
    data.setDiscount(99);

    TestData result = run(client, "mock-discount#discount", data);

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.propertyNames()).containsExactlyInAnyOrder("amount", "type");
    assertThat(input.get("amount").isNull()).isTrue();
    assertThat(input.get("type").isNull()).isTrue();
    assertThat(result.getDiscount()).as("a null result clears the field").isNull();
  }

  /** All decisions of the model: every result fills the field with its name; a result without a field is skipped. */
  @Test
  void wholeModel_everyResultFillsItsField(BpmClient client) {
    TestStore.store("mock-all", "any", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results(
        "{\"approved\":true,\"nextStep\":\"Route to CFO\",\"points\":3,\"discount\":10,\"type\":\"Gold\",\"rating\":\"A\"}"));

    TestData result = run(client, "mock-all", sampleData());

    assertThat(result.getErrorMessage()).as("rating has no field: not written, no error").isNull();
    assertThat(result.getApproved()).as("truth value").isTrue();
    assertThat(result.getNextStep()).as("text").isEqualTo("Route to CFO");
    assertThat(result.getPoints()).as("number as Integer").isEqualTo(3);
    assertThat(result.getDiscount().intValue()).as("number").isEqualTo(10);
    assertThat(result.getType()).as("the field of its name").isEqualTo("Gold");
  }

  /** With a result type, a new object of it gets the results; the Call Sub element assigns it. */
  @Test
  void resultType_givesANewObject(BpmClient client) {
    TestStore.store("mock-objects", TestStore.dmn("mock-objects", "offer", List.of("product", "score:number"),
        "amount:number", "type"), VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"offer\":{\"product\":\"Lamp\",\"score\":0.5}}"));

    TestData result = data(execute(client, INTO_A_RECOMMENDATION, "mock-objects#offer", sampleData()));

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.propertyNames()).as("the fields of in named like the inputs").containsExactlyInAnyOrder("amount", "type");
    assertThat(input.get("type").asString()).isEqualTo("Silver");
    assertThat(result.getRecommendation().getProduct()).isEqualTo("Lamp");
    assertThat(result.getRecommendation().getScore()).isEqualTo(0.5);
  }

  /** Without a result type, each column of the one row fills the field of the input object with its name. */
  @Test
  void withoutResultType_theColumnsFillTheInputObject(BpmClient client) {
    storeInPlace("amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":{\"discount\":5,\"nextStep\":\"Gold customer\"}}"));

    TestData result = run(client, "mock-in-place#discount", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount().intValue()).isEqualTo(5);
    assertThat(result.getNextStep()).isEqualTo("Gold customer");
  }

  /** An input without a field of its name in the object is a mapping error that names it; nothing is evaluated. */
  @Test
  void inputWithoutField_isAMappingError(BpmClient client) {
    storeInPlace("amount:number", "loyaltyLevel");

    TestData result = run(client, "mock-in-place#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("RuleEngine.decide", "TestData", "[loyaltyLevel]");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  /** The model says one row, the DMN engine gives a list: no column is written, the call fails. */
  @Test
  void resultThatIsNotOneRow_raisesMappingError(BpmClient client) {
    storeInPlace("amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results(
        "{\"discount\":[{\"discount\":5,\"nextStep\":\"a\"},{\"discount\":7,\"nextStep\":\"b\"}]}"));
    TestData data = sampleData();
    data.setDiscount(99);

    TestData result = run(client, "mock-in-place#discount", data);

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The decision 'discount' has the output columns [discount, nextStep]")
        .contains("not one row");
    assertThat(result.getDiscount().intValue()).as("the field keeps its value").isEqualTo(99);
  }

  /**
   * A decision with a type that is not supported is not evaluated: an input that is a date, or a table that gives
   * every matching rule, e.g. with the hit policy COLLECT, whose result is a list.
   */
  @Test
  void decisionWithATypeThatIsNotSupported_isNotEvaluated(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:date");
    String table = TestStore.dmn("mock-collect", "offices", List.of("city", "country"), "amount:number");
    TestStore.store("mock-collect", TestStore.withHitPolicy(table, "COLLECT"), VersionSource.API, null);

    TestData date = run(client, "mock-discount#discount", sampleData());
    TestData list = run(client, "mock-collect#offices", sampleData());

    assertThat(date.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(date.getErrorMessage())
        .contains("The decision 'discount' in model 'mock-discount' uses types that are not supported")
        .contains("the input 'amount' has the type date").contains("Supported are string, number and boolean");
    assertThat(list.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(list.getErrorMessage()).contains("the output 'offices' of the decision 'offices' has the type list of structure");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  /** The model declares a text, the field is a number: nothing is sent. */
  @Test
  void inputOfAnotherTypeThanItsField_raisesMappingError(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:string");

    TestData result = run(client, "mock-discount#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage())
        .contains("The input 'amount' has the type string, but the field 'amount' of TestData is a number");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  /** A field of another type is no input, here a date: the message names its field and what is supported. */
  @Test
  void fieldOfATypeThatIsNotSupported_isNoInput(BpmClient client) {
    TestStore.store("mock-types", "check:boolean", "amount:number", "orderDate");
    var data = sampleData();
    data.setOrderDate(new Date(2026, 11, 15));

    TestData result = run(client, "mock-types#check", data);

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The field 'orderDate' of TestData cannot be an input")
        .contains("its value has the type Date").contains("Supported are String, Boolean and Number");
    assertThat(MockDmnEngine.calls("evaluate")).as("nothing is sent").isEmpty();
  }

  /** A field that is neither a text, a number nor a truth value takes no result, here the list in.positions. */
  @Test
  void fieldOfATypeThatIsNotSupported_takesNoResult(BpmClient client) {
    TestStore.store("mock-positions", "positions", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"positions\":\"Zug\"}"));

    TestData result = run(client, "mock-positions#positions", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The result 'positions' cannot fill the field 'positions' of TestData")
        .contains("the field has the type").contains("Supported are String, Boolean and Number");
  }

  @Test
  void resultThatDoesNotFitTheField_raisesMappingError(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":\"a lot\"}"));

    TestData result = run(client, "mock-discount#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("'discount'").contains("a lot");
  }

  @Test
  void decimalAndWholeNumbers_areSentAsJson(BpmClient client) {
    TestStore.store("mock-types", "check:boolean", "amount:number", "quantity:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"check\":true}"));
    var data = sampleData();
    data.setAmount(99.95);
    data.setQuantity(3);

    TestData result = run(client, "mock-types#check", data);

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.get("amount").asDouble()).as("the Number field in.amount").isEqualTo(99.95);
    assertThat(input.get("quantity").asInt()).as("the Integer field in.quantity").isEqualTo(3);
  }

  /** An error of the decision is a BPMN error that reaches the Error Boundary Event on the Call Sub element. */
  @Test
  void dmnError_reachesTheCaller(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.failed("discount", "the value is not allowed"));

    TestData result = run(client, "mock-discount#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.DMN);
    assertThat(result.getErrorMessage()).contains("the value is not allowed");
    assertThat(result.getDiscount()).isNull();
  }

  @Test
  void unknownModel_raisesBpmnError(BpmClient client) {
    TestData result = run(client, "mock-discount#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.DMN);
    assertThat(result.getErrorMessage()).contains("mock-discount");
    assertThat(MockDmnEngine.calls()).as("nothing to evaluate").isEmpty();
  }

  /** An unreachable DMN engine is a BPMN error that reaches the Error Boundary Event on the Call Sub element. */
  @Test
  void dmnEngineNotReachable_reachesTheCaller(BpmClient client, AppFixture fixture) {
    TestStore.store("mock-discount", "discount:number", "amount:number");
    fixture.var(Var.URL, "http://localhost:9");
    fixture.var(Var.CONNECT_TIMEOUT_SECONDS, "2");

    TestData result = run(client, "mock-discount#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.UNREACHABLE);
    assertThat(result.getErrorMessage()).contains("http://localhost:9").contains(Var.URL);
  }

  @Test
  void timeout_raisesBpmnError(BpmClient client, AppFixture fixture) {
    fixture.var(Var.TIMEOUT_SECONDS, "1");
    TestStore.store("mock-slow", "slow:number");
    MockDmnEngine.onEvaluate(call -> {
      sleep(4000);
      return MockDmnEngine.results("{\"slow\":1}");
    });

    long start = System.currentTimeMillis();
    TestData result = run(client, "mock-slow#slow", sampleData());
    long duration = System.currentTimeMillis() - start;

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.TIMEOUT);
    assertThat(duration).as("RuleEngine.TimeoutSeconds is 1 second").isLessThan(3500);
  }

  @Test
  void noDecision_raisesMappingError(BpmClient client) {
    TestData result = run(client, " ", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("No decision given");
  }

  /** The .dmn file of the project that calls is stored as a version with its first evaluation, once. */
  @Test
  void dmnFileOfTheProject_isStoredAsVersion_once(BpmClient client) {
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":15}"));
    var data = sampleData();
    data.setType("Gold");

    TestData first = run(client, "discount#discount", data);
    TestData second = run(client, "discount#discount", data);

    assertThat(first.getErrorMessage()).isNull();
    assertThat(first.getDiscount().intValue()).isEqualTo(15);
    assertThat(second.getDiscount().intValue()).isEqualTo(15);
    var versions = VersionStore.current().versions("discount");
    assertThat(versions).as("unchanged content is stored once").hasSize(1);
    assertThat(versions.get(0).source()).isEqualTo(VersionSource.PROJECT);
    assertThat(versions.get(0).author()).as("the application and its version").matches(".+ v\\d+");
    assertThat(versions.get(0).description()).startsWith("Deployed with project rule-engine-test");
    assertThat(versions.get(0).status()).as("the first version goes live").isEqualTo(VersionStatus.ACTIVE);
    assertThat(MockDmnEngine.calls("validate")).as("the DMN engine checks the file before it is stored").hasSize(1);
    var evaluations = MockDmnEngine.calls("evaluate");
    assertThat(evaluations).as("every evaluation sends the file").hasSize(2);
    assertThat(evaluations.get(0).dmn()).isEqualTo(VersionStore.current().content("discount", 1));
    JsonNode input = evaluations.get(0).input();
    assertThat(input.propertyNames()).as("the inputs of dmn/discount.dmn")
        .containsExactlyInAnyOrder("purchaseAmount", "type", "country");
    assertThat(input.get("type").asString()).isEqualTo("Gold");
  }

  @Test
  void dmnFileWithErrors_isNotStored(BpmClient client) {
    MockDmnEngine.onValidate(call -> MockDmnEngine.findings("no such column"));

    TestData result = run(client, "discount#discount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.DMN);
    assertThat(result.getErrorMessage()).contains("no such column");
    assertThat(VersionStore.current().exists("discount")).isFalse();
  }

  /**
   * A rule owner added an input in the Portal: the file does not know it, the version that answers needs it. The
   * input object has a field of its name already.
   */
  @Test
  void versionFromThePortal_answers_withTheInputsItNeeds(BpmClient client) {
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":20}"));
    run(client, "discount#discount", sampleData()); // stores the file as version 1
    TestStore.store("discount", TestStore.dmn("discount", "discount:number", "purchaseAmount:number", "type", "country",
        "quantity:number"), VersionSource.PORTAL, true);
    var data = sampleData();
    data.setQuantity(3);

    var execution = execute(client, INTO_THE_DATA, "discount#discount", data);
    TestData result = data(execution);

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount().intValue()).isEqualTo(20);
    assertThat(decidedBy(execution, "discount")).isEqualTo(2);
    var evaluation = MockDmnEngine.calls("evaluate").get(1);
    assertThat(evaluation.dmn()).isEqualTo(VersionStore.current().content("discount", 2));
    assertThat(evaluation.input().propertyNames()).as("the inputs of the version from the Portal")
        .containsExactlyInAnyOrder("purchaseAmount", "type", "country", "quantity");
    assertThat(evaluation.input().get("quantity").asInt()).as("the field in.quantity").isEqualTo(3);
    assertThat(VersionStore.current().versions("discount")).as("the unchanged file is not stored again").hasSize(2);
  }

  /** A version from the project is replaced by the file: the file says what is needed. */
  @Test
  void versionFromTheProject_isReplacedByTheFile(BpmClient client) {
    TestStore.store("discount", TestStore.dmn("discount", "discount:number", "purchaseAmount:number", "type", "country", "segment"),
        VersionSource.PROJECT, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":15}"));

    run(client, "discount#discount", sampleData());

    var evaluation = MockDmnEngine.calls("evaluate").get(0);
    assertThat(evaluation.dmn()).as("the file, stored as version 2")
        .isEqualTo(VersionStore.current().content("discount", 2));
    assertThat(evaluation.input().propertyNames()).containsExactlyInAnyOrder("purchaseAmount", "type", "country");
    assertThat(VersionStore.current().version("discount", 1).status()).isEqualTo(VersionStatus.RETIRED);
  }

  @Test
  void autoDeployOff_evaluatesTheStoredVersion(BpmClient client, AppFixture fixture) {
    fixture.var(Var.AUTO_DEPLOY, "false");
    TestStore.store("discount", "discount:number", "purchaseAmount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":15}"));

    TestData result = run(client, "discount#discount", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(MockDmnEngine.calls("validate")).as("the file of the project is not stored").isEmpty();
    assertThat(MockDmnEngine.calls("evaluate").get(0).input().propertyNames()).containsExactly("purchaseAmount");
  }

  private static void storeInPlace(String... inputs) {
    TestStore.store("mock-in-place", TestStore.dmn("mock-in-place", "discount", List.of("discount:number", "nextStep"),
        inputs), VersionSource.API, null);
  }

  /** Calls <code>RuleEngine/Decide</code> with the test data as input object, the results go into it. */
  static TestData run(BpmClient client, String decision, TestData data) {
    return data(execute(client, INTO_THE_DATA, decision, data));
  }

  static ExecutionResult execute(BpmClient client, String start, String decision, TestData data) {
    return client.start()
        .subProcess(RULE_TEST.elementName(start + "(String,TestData)"))
        .withParam("decision", decision)
        .withParam("data", data)
        .execute();
  }

  private static TestData data(ExecutionResult execution) {
    return execution.subResult().param("data", TestData.class);
  }

  /** @return the version that decided, as <code>RuleEngine/Decide</code> stores it on the case */
  static Integer decidedBy(ExecutionResult execution, String model) {
    String version = execution.workflow().activeCase().customFields()
        .stringField(RuleEngine.VERSION_FIELD_PREFIX + model).getOrNull();
    return version == null ? null : Integer.valueOf(version);
  }

  static TestData sampleData() {
    var address = new Address();
    address.setCity("Zug");
    address.setCountry("CH");
    var customer = new Customer();
    customer.setName("Jane Doe");
    customer.setSegment(Segment.GOLD);
    customer.setAge(41);
    customer.setVip(true);
    customer.setBirthday(new Date(1985, 3, 7));
    customer.setLastContact(new DateTime(2026, 11, 14, 8, 15, 30));
    customer.setTags(ch.ivyteam.ivy.scripting.objects.List.create(String.class, List.of("vip", "newsletter")));
    customer.setAddress(address);
    var data = new TestData();
    data.setCustomer(customer);
    data.setAmount(1500);
    data.setPurchaseAmount(1500);
    data.setType("Silver");
    data.setCountry("CH");
    return data;
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }
}
