package com.axonivy.utils.rule.engine.program.internal;

import java.util.List;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.process.program.ui.ProgramUiBuilder;

/**
 * The inscription mask of the Business Rule Task: the decision, the object its inputs read and where its results go,
 * as the agent of Smart Workflow has it.
 * <p>The inscription API builds the mask without the configuration of the element, so the mask is the same for every
 * decision: the inputs and results are found by their names in the fields of objects. The released Designer shows it
 * as it is.</p>
 * <p>The types are a text, a number and a truth value, see {@link com.axonivy.utils.rule.engine.mapping.DmnType}. A
 * decision with an input or a result of another type says so in the dropdown: the Business Rule Task does not
 * evaluate it.</p>
 */
public class RuleTaskEditor {

  public static final String DECISION_GROUP = "📋 Decision";
  public static final String INPUT_GROUP = "📥 Input";
  public static final String OUTPUT_GROUP = "📤 Output";
  public static final String DECISION_HELP = String.join("\n",
      "A decision of a .dmn file of this project.",
      "Leave Input and Output empty, and each input reads, each result fills the field with its name, anywhere in the "
          + "process data.");
  public static final String INPUT_HELP = String.join("\n",
      "Each input of the decision reads the field of this object with its name, e.g. in.invoice.",
      "Empty: the process data, in.");
  public static final String OUTPUT_HELP = String.join("\n",
      "With a type, e.g. com.acme.Discount.class: a new object of it gets each result in the field with its name, and "
          + "goes to Map result to, e.g. in.discount.",
      "Without a type: each result fills the field with its name of the object Map result to names, e.g. in.invoice; "
          + "empty, of the input object.");
  public static final String NOT_SUPPORTED = EditorTexts.NOT_SUPPORTED;
  private static final String DECISION_LABEL = "DMN decision:";
  private static final String INPUT_LABEL = "Read inputs from:";
  private static final String RESULT_TYPE_LABEL = "Expect result of type:";
  private static final String RESULT_MAPPING_LABEL = "Map result to:";

  public void editor(ProgramUiBuilder ui) {
    List<ProjectModel> models = ProjectModel.of(currentProject());
    ui.group(DECISION_GROUP)
        .add(ui.multiSelect(Conf.DECISION)
            .label(DECISION_LABEL)
            .items(DecisionItems.of(models))
            .create())
        .add(ui.label(DECISION_HELP).multiline().create())
        .create();
    ui.group(INPUT_GROUP)
        .add(ui.scriptField(Conf.INPUT).label(INPUT_LABEL).requireType(Object.class).create())
        .add(ui.label(INPUT_HELP).multiline().create())
        .create();
    ui.group(OUTPUT_GROUP)
        .add(ui.scriptField(Conf.RESULT_TYPE).label(RESULT_TYPE_LABEL).requireType(Class.class).create())
        .add(ui.scriptField(Conf.RESULT_MAPPING).label(RESULT_MAPPING_LABEL).requireType(Object.class).create())
        .add(ui.label(OUTPUT_HELP).multiline().create())
        .create();
  }

  private static Project currentProject() {
    try {
      return Project.current();
    } catch (RuntimeException ex) {
      return null;
    }
  }
}
