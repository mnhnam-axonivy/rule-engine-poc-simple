package com.axonivy.utils.rule.engine.program.internal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.commons.lang3.StringUtils;

import com.axonivy.utils.rule.engine.RuleEngine;
import com.axonivy.utils.rule.engine.RuleEngineConfig;
import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.dmn.UnsupportedTypes;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.evaluation.Evaluator;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateRequest;
import com.axonivy.utils.rule.engine.version.ModelDeployer;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.environment.Ivy;

/**
 * One evaluation of a selected decision, for the Business Rule Task and for <code>RuleEngine.decide</code>: the active
 * version of the model, the inputs it needs, the evaluation, and the results of the selected decisions. A changed .dmn
 * file is stored as a new version first.
 *
 * @param inputs the inputs the selected decisions need in the active version
 */
record DecisionCall(RuleSelection selection, RuleEngineClient client, VersionStore store, ModelVersion active,
    DmnModelInfo info, List<String> inputs) {

  private interface Errors {
    String UNREADABLE = "Version %d of model '%s' cannot be read as DMN.";
    String UNSUPPORTED = "%s %s cannot evaluate it.";
  }

  private interface Logs {
    String VERSION_NOT_REMEMBERED = "Rule engine: version %d of model '%s' not stored on the case: %s";
  }

  /**
   * @param evaluator who evaluates, for a message, e.g. <code>The Business Rule Task 'price'</code>
   * @throws IllegalArgumentException if the model cannot be read or the decision is not in it
   */
  static DecisionCall prepare(RuleSelection selection, String evaluator) {
    RuleEngineConfig config = RuleEngineConfig.fromVariables();
    RuleEngineClient client = RuleEngine.client(config);
    VersionStore store = VersionStore.current();
    if (config.autoDeploy()) {
      registerProjectFile(client, store, selection.model());
    }
    ModelVersion active = store.active(selection.model());
    DmnModelInfo info = store.describe(active);
    if (info == null) {
      throw new IllegalArgumentException(Errors.UNREADABLE.formatted(active.version(), active.model()));
    }
    List<String> inputs = selection.inputNames(active, info);
    List<String> findings = UnsupportedTypes.of(info, inputs, selection.decisions(info));
    if (!findings.isEmpty()) {
      String summary = UnsupportedTypes.summary(StringUtils.capitalize(selection.described()), findings);
      throw RuleErrors.mapping(Errors.UNSUPPORTED.formatted(summary, evaluator));
    }
    return new DecisionCall(selection, client, store, active, info, inputs);
  }

  /**
   * Evaluates the active version with the inputs; the case remembers the version that decided.
   *
   * @return the results of the selected decisions by their names: the one, or all of the model
   */
  Map<String, Object> evaluate(Map<String, Object> input) {
    var request = EvaluateRequest.builder().decision(selection.decision()).input(input).build();
    var response = Evaluator.evaluate(client, store, active, request);
    rememberVersion(selection.model(), response.version());
    if (selection.decision() == null) {
      return response.results();
    }
    var results = new LinkedHashMap<String, Object>();
    results.put(selection.decision(), response.results().get(selection.decision()));
    return results;
  }

  /** @return the output columns of a decision that has several, empty if it gives a single result */
  List<String> columns(String decision) {
    var outputs = info.decision(decision).map(DmnModelInfo.Decision::outputs).orElse(List.of());
    return outputs.size() > 1 ? outputs.stream().map(DmnModelInfo.Output::name).toList() : List.of();
  }

  /**
   * A changed .dmn file is stored as a new version before it is evaluated. The file is searched in the current project
   * and the projects it requires, then in the projects that require it: the callable <code>RuleEngine/Decide</code>
   * runs in the rule engine, the file is in the project that calls it.
   */
  private static void registerProjectFile(RuleEngineClient client, VersionStore store, String model) {
    projectFile(Project.current(), model).map(ProjectDmnFiles::load)
        .ifPresent(dmn -> ModelDeployer.ensureRegistered(client, store, model, dmn));
  }

  private static Optional<ProjectDmnFiles.DmnFile> projectFile(Project current, String model) {
    if (current == null) {
      return Optional.empty();
    }
    return ProjectDmnFiles.find(current, model).or(() -> current.allDependentProjects()
        .flatMap(project -> ProjectDmnFiles.filesOf(project).stream())
        .filter(file -> file.model().equals(model))
        .findFirst());
  }

  /** Traceability: the case remembers which version of the model made the decision. */
  private static void rememberVersion(String model, int version) {
    try {
      var wfCase = Ivy.wfCase();
      if (wfCase != null) {
        wfCase.customFields().stringField(RuleTaskExecutor.VERSION_FIELD_PREFIX + model).set(String.valueOf(version));
      }
    } catch (RuntimeException ex) {
      Ivy.log().debug(Logs.VERSION_NOT_REMEMBERED.formatted(version, model, ex.getMessage()));
    }
  }
}
