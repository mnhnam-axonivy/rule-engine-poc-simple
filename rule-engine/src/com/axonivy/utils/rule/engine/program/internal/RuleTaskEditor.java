package com.axonivy.utils.rule.engine.program.internal;

import java.util.List;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.process.program.ui.ProgramGroupBuilder;
import ch.ivyteam.ivy.process.program.ui.ProgramUiBuilder;
import ch.ivyteam.ivy.process.program.ui.ProgramWidget;

/**
 * The inscription mask of the Business Rule Task: the decision, then a mapping group for every choice of the dropdown
 * with the process data its inputs read and the fields its results fill.
 * <p>The inscription API builds the mask without the configuration of the element, so it cannot show the fields of
 * the selected decision only. Each choice of the dropdown therefore has a group of its own, named like its entry
 * ({@link #mappingGroup(String, String)}), and the element reads the group of its selected choice; the others are not
 * used. The released Designer shows this mask as it is. The keys of the fields name their choice, see {@link Conf}.</p>
 * <p>An element that maps nothing of its choice finds the fields by name: each input reads the process data field with
 * its name, each result fills it.</p>
 * <p>The types are a text, a number and a truth value, see {@link com.axonivy.utils.rule.engine.mapping.DmnType}. An
 * input or a result of another type says so in its tooltip, and its decision in the dropdown: the Business Rule Task
 * does not evaluate it.</p>
 */
public class RuleTaskEditor {

  public static final String DECISION_GROUP = "📋 Decision";
  public static final String DECISION_HELP = String.join("\n",
      "A decision of a .dmn file of this project.",
      "Map it in the group of the same name below; the other groups are not used.",
      "Map nothing, and each input reads the field with its name, each result fills it.");
  public static final String INPUT_HELP = String.join("\n",
      "📥 Inputs: the process data each one reads, e.g. in.order.amount.",
      "Every input needs one, unless nothing is mapped.");
  public static final String OUTPUT_HELP = String.join("\n",
      "📤 Results: the field each one fills, e.g. in.order.discount: a field, not a calculation.",
      "Empty: the result is not written.");
  public static final String NOT_SUPPORTED = EditorTexts.NOT_SUPPORTED;
  private static final String MAPPING_GROUP = "🔀 ";
  private static final String DECISION_LABEL = "DMN decision:";

  /**
   * @param decision null for all decisions of the model
   * @return the name of the mapping group of a choice, its label in the dropdown behind an icon, e.g.
   *         <code>🔀 invoice-discount › discount</code>
   */
  public static String mappingGroup(String model, String decision) {
    return MAPPING_GROUP + DecisionItems.label(model, decision);
  }

  public void editor(ProgramUiBuilder ui) {
    List<ProjectModel> models = ProjectModel.of(currentProject());
    ui.group(DECISION_GROUP)
        .add(ui.multiSelect(Conf.DECISION)
            .label(DECISION_LABEL)
            .items(DecisionItems.of(models))
            .create())
        .add(ui.label(DECISION_HELP).multiline().create())
        .create();
    MappingFields.of(models).forEach(choice -> mappingGroup(ui, choice));
  }

  /** The inputs of a choice under their help, then its results under theirs. */
  private static void mappingGroup(ProgramUiBuilder ui, MappingFields.Choice choice) {
    ProgramGroupBuilder group = ui.group(MAPPING_GROUP + choice.label());
    if (!choice.inputs().isEmpty()) {
      group.add(ui.label(INPUT_HELP).multiline().create());
      choice.inputs().forEach(field -> group.add(scriptField(ui, field)));
    }
    if (!choice.outputs().isEmpty()) {
      group.add(ui.label(OUTPUT_HELP).multiline().create());
      choice.outputs().forEach(field -> group.add(scriptField(ui, field)));
    }
    group.create();
  }

  /** A field named like the input or result; its type is the help, the tooltip of the field. */
  private static ProgramWidget scriptField(ProgramUiBuilder ui, MappingFields.Field field) {
    var scriptField = ui.scriptField(field.key()).label(field.name());
    if (field.help() != null) {
      scriptField.help(field.help());
    }
    if (field.ivyType() != null) {
      scriptField.requireType(field.ivyType());
    }
    return scriptField.create();
  }

  private static Project currentProject() {
    try {
      return Project.current();
    } catch (RuntimeException ex) {
      return null;
    }
  }
}
