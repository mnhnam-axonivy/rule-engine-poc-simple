package com.axonivy.utils.rule.engine.decision.internal;

import java.util.List;

import org.apache.commons.lang3.StringUtils;

import com.axonivy.utils.rule.engine.decision.RuleErrors;
import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;

/**
 * What a call evaluates: a decision of a model, or all decisions of the model.
 *
 * @param decision null for all decisions of the model
 */
record RuleSelection(String model, String decision) {

  private interface Errors {
    String NO_DECISION = "Version %d of model '%s' has no decision '%s'. Its decisions are: %s";
    String NOTHING_GIVEN = "No decision given: '%s'. Name it like model#decision, e.g. invoice-discount#discount, "
        + "or name the model for all of its decisions.";
  }

  /** Between the model and the decision: <code>invoice-discount#discount</code>. */
  private static final String SEPARATOR = "#";

  /**
   * @param value the parameter <code>decision</code> of <code>RuleEngine/Decide</code>: <code>model#decision</code>,
   *        or <code>model</code> for all decisions of the model
   */
  static RuleSelection of(String value) {
    String trimmed = StringUtils.trimToEmpty(value);
    if (trimmed.isEmpty() || trimmed.startsWith(SEPARATOR)) {
      throw RuleErrors.mapping(Errors.NOTHING_GIVEN.formatted(value));
    }
    int separatorIndex = trimmed.indexOf(SEPARATOR);
    String model = separatorIndex < 0 ? trimmed : trimmed.substring(0, separatorIndex);
    String decision = separatorIndex < 0 ? null : StringUtils.trimToNull(trimmed.substring(separatorIndex + 1));
    return new RuleSelection(model.trim(), decision);
  }

  /** @return what is evaluated, for a message */
  String described() {
    return decision == null ? "the model '" + model + "'" : "the decision '" + decision + "' in model '" + model + "'";
  }

  /** @return the selected decisions of the model: the one, or all of them */
  List<DmnModelInfo.Decision> decisions(DmnModelInfo info) {
    return decision == null ? info.decisions() : info.decision(decision).map(List::of).orElse(List.of());
  }

  /**
   * @return the inputs the selected decisions need in the version. The version may not be the file of the project: a
   *         version that a rule owner activated in the Portal stays active, and may need other inputs.
   */
  List<String> inputNames(ModelVersion version, DmnModelInfo info) {
    if (decision == null) {
      return info.inputNames();
    }
    return info.decision(decision)
        .map(DmnModelInfo.Decision::requiredInputs)
        .orElseThrow(() -> new IllegalArgumentException(
            Errors.NO_DECISION.formatted(version.version(), model, decision, info.decisionNames())));
  }
}
