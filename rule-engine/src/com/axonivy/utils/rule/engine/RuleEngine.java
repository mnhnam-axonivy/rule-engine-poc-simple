package com.axonivy.utils.rule.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.evaluation.Evaluator;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateRequest;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateResponse;
import com.axonivy.utils.rule.engine.version.ModelDeployer;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;
import com.axonivy.utils.rule.engine.version.entity.RegisterVersionRequest;
import com.axonivy.utils.rule.engine.version.entity.VersionSource;

import ch.ivyteam.ivy.application.project.Project;

/**
 * Java API of the Axon Ivy Rules Engine: evaluates decisions and manages the versions of DMN models.
 * <p>The methods serve a Rules UI. Versions are stored in the application's file area ({@link VersionStore}).
 * Decisions are evaluated by the DMN engine container, the Apache KIE JIT runner, configured by the variables
 * <code>RuleEngine.*</code> ({@link RuleEngineClient}). A change is live as soon as the call returns.</p>
 *
 * <pre><code>
 * // a rule was changed in the Portal editor
 * ModelVersion draft = RuleEngine.register("discount", dmnXml, "rule.editor", "Gold discount raised");
 * RuleEngine.approve("discount", draft.version());
 * RuleEngine.activate("discount", draft.version(), "rule.approver");
 * // back to the previously active version
 * RuleEngine.rollback("discount", "rule.approver");
 * </code></pre>
 */
public final class RuleEngine {

  private interface Errors {
    String UNWRITABLE = "Cannot write %s";
    String NOT_CONFIGURED = "The URL of the DMN engine is not configured. Set the variable %s.";
  }

  private RuleEngine() {}

  /** Returns a client of the DMN engine container, configured by the variables <code>RuleEngine.*</code>. */
  public static RuleEngineClient client() {
    return client(RuleEngineConfig.fromVariables());
  }

  public static RuleEngineClient client(RuleEngineConfig config) {
    if (config.url().isBlank()) {
      throw new IllegalStateException(Errors.NOT_CONFIGURED.formatted(RuleEngineConfig.Var.URL));
    }
    return RuleEngineClient.builder()
        .baseUrl(config.url())
        .connectTimeout(config.connectTimeout())
        .readTimeout(config.timeout())
        .logRequests(config.logRequests())
        .build();
  }

  /**
   * Evaluates a decision with the active version of a model.
   *
   * @param model the .dmn file name without extension
   * @param decision null evaluates all decisions of the model
   * @param input values by DMN input name
   */
  public static EvaluateResponse evaluate(String model, String decision, Map<String, Object> input) {
    var store = VersionStore.current();
    return Evaluator.evaluate(client(), store, store.active(model),
        EvaluateRequest.builder().decision(decision).input(input).build());
  }

  /** Evaluates a decision with a given version, active or not, e.g. to test a draft before it goes live. */
  public static EvaluateResponse evaluate(String model, int version, String decision, Map<String, Object> input) {
    var store = VersionStore.current();
    return Evaluator.evaluate(client(), store, store.version(model, version),
        EvaluateRequest.builder().decision(decision).input(input).build());
  }

  /** Returns all versions of a model, newest first. */
  public static List<ModelVersion> versions(String model) {
    return VersionStore.current().versions(model);
  }

  /**
   * Stores a changed DMN file as a new draft, e.g. from a Rules UI. The DMN engine checks it first.
   * It goes live only once activated.
   */
  public static ModelVersion register(String model, String dmn, String author, String description) {
    return ModelDeployer.register(client(), VersionStore.current(), model, RegisterVersionRequest.builder()
        .content(dmn)
        .author(author)
        .description(description)
        .source(VersionSource.PORTAL)
        .activate(false)
        .build());
  }

  /** Releases a draft for activation. */
  public static ModelVersion approve(String model, int version) {
    return VersionStore.current().approve(model, version);
  }

  /** Makes a version live now and retires the previously active one. */
  public static ModelVersion activate(String model, int version, String user) {
    return VersionStore.current().activate(model, version, user, null);
  }

  /** Makes a version live at the effective date. Until then the current version stays active. */
  public static ModelVersion activate(String model, int version, String user, OffsetDateTime effectiveDate) {
    return VersionStore.current().activate(model, version, user, effectiveDate);
  }

  /** Reactivates the previously active version. */
  public static ModelVersion rollback(String model, String user) {
    return VersionStore.current().rollback(model, user);
  }

  /** Withdraws a version that is not active. */
  public static ModelVersion retire(String model, int version) {
    return VersionStore.current().retire(model, version);
  }

  /**
   * Stores the .dmn files of a project as versions, as a deployment does. A project version goes live, unless the
   * active version was activated in the Portal.
   *
   * @return one version per .dmn file
   */
  public static List<ModelVersion> deploy(Project project) {
    return ModelDeployer.deployAll(project, client(), VersionStore.current());
  }

  /**
   * Writes the DMN file of a version back into the project's dmn folder, so the project holds the live rules.
   *
   * @return the written file
   */
  public static Path export(String model, int version, Project project) {
    String dmn = VersionStore.current().content(model, version);
    Path file = ProjectDmnFiles.find(project, model)
        .map(ProjectDmnFiles.DmnFile::path)
        .orElseGet(() -> project.directory().resolve(ProjectDmnFiles.DMN_FOLDER)
            .resolve(model + ProjectDmnFiles.DMN_EXTENSION));
    try {
      Files.createDirectories(file.getParent());
      Files.writeString(file, dmn, StandardCharsets.UTF_8);
    } catch (IOException ex) {
      throw new IllegalStateException(Errors.UNWRITABLE.formatted(file), ex);
    }
    ProjectDmnFiles.refresh();
    return file;
  }
}
