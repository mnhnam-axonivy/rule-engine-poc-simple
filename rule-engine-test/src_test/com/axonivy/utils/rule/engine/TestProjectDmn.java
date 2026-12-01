package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.dmn.FieldChanges;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.dmn.UnsupportedTypes;
import com.axonivy.utils.rule.engine.dmn.internal.DmnHash;
import com.axonivy.utils.rule.engine.dmn.internal.ProjectRoot;
import com.axonivy.utils.rule.engine.test.mock.TestStore;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.environment.IvyTest;

/**
 * The .dmn files of a project: what they offer, and what a version changes in them.
 */
@IvyTest
class TestProjectDmn {

  @BeforeEach
  public void refresh() {
    ProjectDmnFiles.refresh();
  }

  @Test
  void dmnFilesOfTheProjectAndItsRequiredProjects_areFound() {
    var files = ProjectDmnFiles.list(Project.current());
    assertThat(files).extracting(ProjectDmnFiles.DmnFile::model).contains("discount", "invoice-approval", "invoice-discount");
    assertThat(ProjectDmnFiles.find(Project.current(), "invoice-discount").orElseThrow().project())
        .as("a file of the required project rule-engine-demo").startsWith("rule-engine-demo");

    var discount = ProjectDmnFiles.load(ProjectDmnFiles.find(Project.current(), "discount").orElseThrow());
    assertThat(discount.parseError()).isNull();
    assertThat(discount.info().name()).isEqualTo("discount");
    assertThat(discount.info().inputNames()).containsExactly("purchaseAmount", "type", "country");
    assertThat(discount.hash()).hasSize(64).isEqualTo(DmnHash.of(discount.content().replace("\n", "\r\n")));
  }

  /** An engine keeps a deployed project packed: its directory is the .iar, a zip with the files under META-INF/ivy. */
  @Test
  void dmnFilesOfAPackedProject_areFound() throws IOException {
    Path iar = Files.createTempFile("packed-project", ".iar");
    try {
      String dmn = Files.readString(ProjectDmnFiles.find(Project.current(), "discount").orElseThrow().path());
      try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(iar))) {
        zip.putNextEntry(new java.util.zip.ZipEntry("META-INF/ivy/dmn/discount.dmn"));
        zip.write(dmn.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        zip.putNextEntry(new java.util.zip.ZipEntry("META-INF/ivy/target/classes/dmn/copy.dmn"));
        zip.write(dmn.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }

      Path root = ProjectRoot.of(iar);

      assertThat(root).isNotNull();
      assertThat(root.toString()).isEqualTo("/META-INF/ivy");
      try (var paths = Files.walk(root)) {
        assertThat(paths.map(Path::toString).filter(path -> path.endsWith(".dmn")))
            .contains("/META-INF/ivy/dmn/discount.dmn");
      }
      var file = new ProjectDmnFiles.DmnFile("discount", root.resolve("dmn/discount.dmn"), "packed", "1", "app v1");
      assertThat(ProjectDmnFiles.load(file).info().inputNames()).containsExactly("purchaseAmount", "type", "country");
      assertThat(ProjectRoot.of(Files.createTempDirectory("unpacked"))).as("a project folder is its own root").isNotNull();
    } finally {
      try {
        Files.deleteIfExists(iar);
      } catch (IOException ex) {
        iar.toFile().deleteOnExit(); // still open: ProjectDmnFiles keeps packed projects open
      }
    }
  }

  @Test
  void decisionKnowsItsInputs_alsoThroughOtherDecisions() {
    var file = ProjectDmnFiles.find(Project.current(), "invoice-approval").orElseThrow();
    DmnModelInfo info = ProjectDmnFiles.load(file).info();

    assertThat(info.decisions()).extracting(DmnModelInfo.Decision::name)
        .containsExactly("riskLevel", "approval", "dueDate");
    assertThat(info.decision("riskLevel").orElseThrow().requiredInputs())
        .containsExactlyInAnyOrder("amount", "supplierRating", "hasPurchaseOrder");
    assertThat(info.decision("approval").orElseThrow().requiredInputs())
        .as("approval needs riskLevel, which needs its own inputs")
        .containsExactlyInAnyOrder("amount", "supplierRating", "hasPurchaseOrder");
    assertThat(info.decision("dueDate").orElseThrow().requiredInputs()).containsExactly("invoiceDate");
    assertThat(info.decision("dueDate").orElseThrow().typeRef()).isEqualTo("date");
  }

  /** The model of the demo: one decision table with two outputs. */
  @Test
  void modelOfTheDemo() {
    var file = ProjectDmnFiles.find(Project.current(), "invoice-discount").orElseThrow();
    DmnModelInfo info = ProjectDmnFiles.load(file).info();

    assertThat(info.decisions()).extracting(DmnModelInfo.Decision::name).containsExactly("discount");
    assertThat(info.inputTypes()).containsEntry("customerTier", "string").containsEntry("orderAmount", "number");
    assertThat(info.decision("discount").orElseThrow().requiredInputs())
        .containsExactlyInAnyOrder("customerTier", "orderAmount");
    assertThat(DmnModelInfo.describeOutputs(info.decision("discount").orElseThrow()))
        .isEqualTo("discountPercent (number), discountReason (string)");
  }

  @Test
  void decisionKnowsItsResults_andTheTypesForAReader() {
    var file = ProjectDmnFiles.find(Project.current(), "invoice-approval").orElseThrow();
    DmnModelInfo info = ProjectDmnFiles.load(file).info();

    assertThat(info.inputTypes()).as("an item definition is resolved to what it stands for")
        .containsEntry("amount", "number")
        .containsEntry("supplierRating", "string")
        .containsEntry("hasPurchaseOrder", "boolean")
        .containsEntry("invoiceDate", "date");
    var riskLevel = info.decision("riskLevel").orElseThrow();
    assertThat(riskLevel.outputs()).containsExactly(new DmnModelInfo.Output("riskLevel", "string"));
    assertThat(info.describeInputs(riskLevel)).isEqualTo("amount (number), supplierRating (string), hasPurchaseOrder (boolean)");
    assertThat(DmnModelInfo.describeOutputs(info.decision("approval").orElseThrow()))
        .as("a table with several output columns gives the entries of a structure")
        .isEqualTo("nextStep (string), fourEyes (boolean)");
    assertThat(DmnModelInfo.describeOutputs(info.decision("dueDate").orElseThrow())).isEqualTo("dueDate (date)");
  }

  /**
   * A table with several output columns gives one row, the entries of a structure, unless its hit policy gives every
   * matching rule: then it gives one result, the list of its rows. A table with one output column gives a list then
   * too, unless it aggregates the values to one, e.g. to their sum.
   */
  @Test
  void tableThatGivesEveryMatchingRule_givesOneResult_aList() {
    String table = TestStore.dmn("offers", "offers", List.of("product", "score"), "amount");

    for (String hitPolicy : List.of("COLLECT", "RULE ORDER", "OUTPUT ORDER")) {
      DmnModelInfo info = DmnModelInfo.parse(TestStore.withHitPolicy(table, hitPolicy));
      assertThat(info.decision("offers").orElseThrow().outputs()).as(hitPolicy)
          .containsExactly(new DmnModelInfo.Output("offers", "list of structure"));
    }

    String oneColumn = TestStore.withHitPolicy(TestStore.dmn("offers", "offers:number", List.of("score"), "amount"), "COLLECT");
    assertThat(DmnModelInfo.parse(oneColumn).decision("offers").orElseThrow().outputs())
        .containsExactly(new DmnModelInfo.Output("offers", "list of number"));
    String sum = oneColumn.replace("hitPolicy=\"COLLECT\"", "hitPolicy=\"COLLECT\" aggregation=\"SUM\"");
    assertThat(DmnModelInfo.parse(sum).decision("offers").orElseThrow().outputs()).as("the sum is one value")
        .containsExactly(new DmnModelInfo.Output("offers", "number"));
  }

  /**
   * The inputs and results of a model are texts, numbers and truth values. A type that the file defines counts as
   * what it stands for. An input or a result without a type, or with the type Any, is not supported either.
   */
  @Test
  void typesThatAreNotSupported_ofAModel() {
    DmnModelInfo approval = ProjectDmnFiles.load(ProjectDmnFiles.find(Project.current(), "invoice-approval").orElseThrow()).info();
    var riskLevel = approval.decision("riskLevel").orElseThrow();

    assertThat(UnsupportedTypes.of(approval)).containsExactly(
        "the input 'invoiceDate' has the type date",
        "the output 'dueDate' of the decision 'dueDate' has the type date");
    assertThat(UnsupportedTypes.of(approval, riskLevel.requiredInputs(), List.of(riskLevel)))
        .as("supplierRating is a tSupplierRating, which is a string").isEmpty();
    String typed = TestStore.dmn("typed", "discount:number", "amount:number", "tier", "vip:boolean");
    assertThat(UnsupportedTypes.of(DmnModelInfo.parse(typed))).isEmpty();
    assertThat(UnsupportedTypes.of(DmnModelInfo.parse(typed.replace(" typeRef=\"number\"", "")))).containsExactly(
        "the input 'amount' has no type", "the output 'discount' of the decision 'discount' has no type");
    assertThat(UnsupportedTypes.of(DmnModelInfo.parse(typed.replace("typeRef=\"string\"", "typeRef=\"Any\""))))
        .containsExactly("the input 'tier' has the type Any");
    String list = TestStore.withHitPolicy(TestStore.dmn("offers", "offers", List.of("product", "score"), "amount"), "COLLECT");
    assertThat(UnsupportedTypes.of(DmnModelInfo.parse(list)))
        .containsExactly("the output 'offers' of the decision 'offers' has the type list of structure");
    assertThat(UnsupportedTypes.summary("The model 'offers'", UnsupportedTypes.of(DmnModelInfo.parse(list))))
        .startsWith("The model 'offers' uses types that are not supported: the output")
        .endsWith("Supported are string, number and boolean.");
  }

  /** The fields that processes map: the decisions, the inputs they need and the results they give, with their types. */
  @Test
  void fieldChanges_ofAVersionAgainstTheFileOfTheProject() {
    String file = ProjectDmnFiles.load(ProjectDmnFiles.find(Project.current(), "discount").orElseThrow()).content();
    DmnModelInfo project = DmnModelInfo.parse(file);

    assertThat(FieldChanges.between(project, DmnModelInfo.parse(file.replace("<text>15</text>", "<text>30</text>"))))
        .as("a rule is no field").isEmpty();
    assertThat(FieldChanges.between(project, DmnModelInfo.parse(TestStore.dmn("discount", "discount", "purchaseAmount", "segment"))))
        .contains("the decision 'discount' has the new input 'segment'")
        .contains("the decision 'discount' no longer has the input 'country'")
        .contains("the input 'purchaseAmount' of the decision 'discount' changes from number to string");
    assertThat(FieldChanges.between(project, DmnModelInfo.parse(TestStore.dmn("discount", "other", "purchaseAmount"))))
        .containsExactly("the decision 'discount' is gone", "the decision 'other' is new");
    String unneeded = "<inputData id=\"_input_region\" name=\"region\"><variable id=\"_input_var_region\" name=\"region\"/></inputData>";
    assertThat(FieldChanges.between(project, DmnModelInfo.parse(file.replace("  <decision ", "  " + unneeded + "\n  <decision "))))
        .as("a call of all decisions of the model reads every input of the model")
        .containsExactly("the model has the new input 'region', which no decision needs");
  }
}
