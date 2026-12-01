package com.axonivy.utils.rule.engine.portal;

import static com.axonivy.utils.rule.engine.portal.internal.RuleManagementAnswers.answer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.apache.commons.lang3.StringUtils;

import com.axonivy.utils.rule.engine.RuleEngine;
import com.axonivy.utils.rule.engine.RuleEngineConfig;
import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.dmn.FieldChanges;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles.DmnFile;
import com.axonivy.utils.rule.engine.dmn.UnsupportedTypes;
import com.axonivy.utils.rule.engine.engine.entity.Message;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.portal.internal.RuleManagementAnswers;
import com.axonivy.utils.rule.engine.version.ModelDeployer;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;
import com.axonivy.utils.rule.engine.version.entity.RegisterVersionRequest;
import com.axonivy.utils.rule.engine.version.entity.VersionSource;
import com.axonivy.utils.rule.engine.version.entity.VersionStatus;

import ch.ivyteam.ivy.application.app.Application;
import ch.ivyteam.ivy.environment.Ivy;

/**
 * Backs the "Rule Management" tab of the Axon Ivy Portal. The Portal calls it through the callable sub process
 * <code>Portal/RuleManagement</code> of this project.
 *
 * <p>The Portal does not depend on the rule engine. It finds the callable by its signatures in the security context,
 * as it finds Smart Workflow, and shows the tab only if the callable exists. So only JDK types cross: String,
 * Integer, Boolean, List and Map.</p>
 *
 * <p>Versions are stored in the application's file area ({@link VersionStore}). The DMN engine checks a model before
 * it is saved. Rules are edited in the RuleEditor dialog of the project rule-engine-editor, which uses
 * {@link #content}, {@link #validate} and {@link #save}. The Portal opens it with the editorLink of
 * {@link #info()}.</p>
 *
 * <p>Every call answers with a <code>result</code> and an <code>error</code>. On success the error is null.
 * Otherwise it is a map with <code>code</code>, <code>message</code> and <code>details</code>. The code is
 * UNREACHABLE, TIMEOUT, NOT_CONFIGURED, FAILED, or an error code such as INVALID_MODEL, UNSUPPORTED_TYPE,
 * MODEL_NOT_FOUND, INVALID_STATE or FIELDS_CHANGED. The details are text: the DMN engine's findings, the unsupported
 * types, or the changed fields.</p>
 *
 * <p>Model inputs and results must be text, number or boolean. A model with another type, e.g. a date or a list, is
 * invalid, is not stored and does not go live. See {@link UnsupportedTypes}.</p>
 *
 * <p>A rule owner may change the rules of a model: their conditions and results. A version that also changes the
 * fields (the decisions, their inputs and their results) does not go live. Processes map the fields of the project's
 * .dmn file, so they must be changed first. See {@link FieldChanges}.</p>
 *
 * <p>Model names are the .dmn file names, as in the <code>decision</code> parameter of
 * <code>RuleEngine/Decide</code>.</p>
 */
public final class RuleManagement {

  /** Process start of the DMN editor dialog, in process/RuleEditor.p.json of the project rule-engine-editor. */
  public static final String EDITOR_START = "editRule(String,Number)";

  public static final String UNREACHABLE = "UNREACHABLE";
  public static final String TIMEOUT = "TIMEOUT";
  public static final String NOT_CONFIGURED = "NOT_CONFIGURED";
  public static final String FAILED = "FAILED";

  private interface Errors {
    String NOT_LIVE = "Version %d of '%s' changes fields that the processes map, so it cannot go live: %s. Change the "
        + ".dmn file of the project the same way, add the new fields to the objects its processes pass to "
        + "RuleEngine/Decide and deploy it; then activate the version.";
    String NO_MODEL = "There is no model '%s', neither stored nor in a project.";
    String NO_NAME_OR_DMN = "A model name and its DMN are required.";
    String WHICH_VERSION = "Which version of '%s' is meant?";
    String THE_MODEL = "The model";
  }

  private interface Logs {
    String NO_EDITOR_LINK = "Rule management: no link to the DMN editor";
    String NOT_READY = "Rule management: the DMN engine is not ready";
    String UNLISTABLE_FILES = "Rule management: cannot list the .dmn files of the projects";
  }

  private RuleManagement() {}

  /**
   * @return runtimeUrl (of the DMN engine), reachable, and editorLink, the DMN editor link to append the parameters
   *         model and optional version to; null if the project rule-engine-editor is not deployed
   */
  public static RuleManagementAnswer info() {
    var info = new LinkedHashMap<String, Object>();
    var config = RuleEngineConfig.fromVariables();
    info.put("runtimeUrl", config.url());
    boolean reachable = false;
    try {
      reachable = !config.url().isBlank() && RuleEngine.client(config).isReady();
    } catch (RuntimeException ex) {
      Ivy.log().debug(Logs.NOT_READY, ex);
    }
    info.put("reachable", reachable);
    info.put("editorLink", editorLink());
    return new RuleManagementAnswer(info, null);
  }

  /**
   * Returns the stored models and the not yet stored .dmn files of this application's projects, sorted by name.
   * Each has name, stored, activeVersion, latestVersion, versionCount and decisions (names). It has project and
   * file if a project has a .dmn file of that name. If the application brought a version that is not live (see
   * {@link #pending(List)}), it also has pendingVersion and pendingFrom (the author: application and version).
   */
  public static RuleManagementAnswer models() {
    return answer(() -> {
      var store = VersionStore.current();
      var models = new TreeMap<String, Map<String, Object>>(String.CASE_INSENSITIVE_ORDER);
      for (String name : store.models()) {
        var versions = store.versions(name);
        Integer activeVersion = active(versions).map(ModelVersion::version).orElse(null);
        var shown = activeOrNewest(versions);
        models.put(name, RuleManagementAnswers.storedModel(name, versions, activeVersion, store.describe(shown),
            pending(versions)));
      }
      for (DmnFile file : projectFiles()) {
        var model = models.computeIfAbsent(file.model(),
            name -> RuleManagementAnswers.notStoredModel(name, ProjectDmnFiles.load(file).info()));
        RuleManagementAnswers.addProjectFile(model, file);
      }
      return new ArrayList<>(models.values());
    });
  }

  /**
   * Returns the draft of a new project .dmn file, held back while a version a rule owner activated stays active.
   * @param versions newest first
   */
  static Optional<ModelVersion> pending(List<ModelVersion> versions) {
    var active = active(versions);
    return versions.stream()
        .filter(version -> version.source() == VersionSource.PROJECT)
        .findFirst()
        .filter(version -> version.status() == VersionStatus.DRAFT)
        .filter(version -> active.map(live -> version.version() > live.version()).orElse(false));
  }

  static Optional<ModelVersion> active(List<ModelVersion> versions) {
    return versions.stream().filter(ModelVersion::isActive).findFirst();
  }

  /**
   * Returns the versions of a model, newest first, as in {@link RuleManagementAnswers#version(ModelVersion)}. Each
   * also has fieldChanges: why it cannot go live, empty if it can.
   */
  public static RuleManagementAnswer versions(String model) {
    return answer(() -> {
      var store = VersionStore.current();
      DmnModelInfo project = projectInfo(model);
      return store.versions(model).stream()
          .map(version -> RuleManagementAnswers.version(version, fieldChanges(project, store.describe(version))))
          .toList();
    });
  }

  /**
   * A model that is not stored yet is read from its project's .dmn file.
   *
   * @param version null for the active version, or the newest if none is active. 0 counts as null, because the
   *          parameter mapping of a callable sub process turns a null Integer into 0, and versions start at 1.
   * @return model, version (null for a project file), dmn and project (for a project file)
   */
  public static RuleManagementAnswer content(String model, Integer version) {
    return answer(() -> {
      var store = VersionStore.current();
      boolean versionGiven = version != null && version.intValue() > 0;
      if (!versionGiven && !store.exists(model)) {
        var file = projectFile(model).orElseThrow(() -> RuleEngineApiException.notFound(
            RuleEngineApiException.MODEL_NOT_FOUND, Errors.NO_MODEL.formatted(model)));
        return RuleManagementAnswers.content(model, null, ProjectDmnFiles.load(file).content(), file.project());
      }
      int shown = versionGiven ? version.intValue() : activeOrNewest(store.versions(model)).version();
      return RuleManagementAnswers.content(model, shown, store.content(model, shown), null);
    });
  }

  /** @return valid, and messages with the DMN engine's findings and the unsupported types as text */
  public static RuleManagementAnswer validate(String dmn) {
    return answer(() -> {
      var result = RuleEngine.client().validate(dmn);
      List<String> unsupported = DmnModelInfo.tryParse(dmn).map(UnsupportedTypes::of).orElse(List.of());
      var messages = new ArrayList<String>();
      result.messages().forEach(message -> messages.add(RuleManagementAnswers.text(message)));
      if (!unsupported.isEmpty()) {
        messages.add(RuleManagementAnswers.text(Message.error(UnsupportedTypes.summary(Errors.THE_MODEL, unsupported))));
      }
      return RuleManagementAnswers.validation(result.valid() && unsupported.isEmpty(), messages);
    });
  }

  /**
   * Stores a changed model as a new rule owner version (source PORTAL). Once active, a project deployment never
   * replaces it. The DMN engine checks the model first. A model with errors is refused with code INVALID_MODEL and
   * the findings in the details. A model with an unsupported input or result type is refused with code
   * UNSUPPORTED_TYPE. A version that changes fields is stored as a draft even if activate is true. Its fieldChanges
   * say why.
   *
   * @param activate true to go live now, false to keep a draft
   * @return the version as in {@link RuleManagementAnswers#version(ModelVersion)}, with its fieldChanges. Its
   *         <code>created</code> is false if this exact content was already stored.
   */
  public static RuleManagementAnswer save(String model, String dmn, String author, String description, Boolean activate) {
    return answer(() -> {
      if (StringUtils.isBlank(model) || StringUtils.isBlank(dmn)) {
        throw RuleEngineApiException.badRequest(RuleEngineApiException.INVALID_REQUEST, Errors.NO_NAME_OR_DMN);
      }
      List<String> changes = fieldChanges(projectInfo(model), DmnModelInfo.tryParse(dmn).orElse(null));
      var stored = ModelDeployer.register(RuleEngine.client(), VersionStore.current(), model,
          RegisterVersionRequest.builder()
              .content(dmn)
              .author(author)
              .description(StringUtils.trimToNull(description))
              .source(VersionSource.PORTAL)
              .activate(Boolean.TRUE.equals(activate) && changes.isEmpty())
              .build());
      return RuleManagementAnswers.version(stored, changes);
    });
  }

  /**
   * Makes a version live now and retires the previously active one. Refuses a version that changes fields or has an
   * unsupported type.
   */
  public static RuleManagementAnswer activate(String model, Integer version, String author) {
    return answer(() -> {
      var store = VersionStore.current();
      int number = required(model, version);
      refuseToGoLive(store, store.version(model, number));
      return RuleManagementAnswers.version(store.activate(model, number, author, null));
    });
  }

  public static RuleManagementAnswer retire(String model, Integer version) {
    return answer(() -> RuleManagementAnswers.version(VersionStore.current().retire(model, required(model, version))));
  }

  /** Reactivates the previously active version, unless it changes fields or has an unsupported type. */
  public static RuleManagementAnswer rollback(String model, String author) {
    return answer(() -> {
      var store = VersionStore.current();
      active(store.versions(model))
          .map(ModelVersion::previousVersion)
          .ifPresent(previous -> refuseToGoLive(store, store.version(model, previous)));
      return RuleManagementAnswers.version(store.rollback(model, author));
    });
  }

  private static int required(String model, Integer version) {
    if (version == null || version.intValue() <= 0) {
      throw RuleEngineApiException.badRequest(RuleEngineApiException.INVALID_REQUEST, Errors.WHICH_VERSION.formatted(model));
    }
    return version.intValue();
  }

  private static ModelVersion activeOrNewest(List<ModelVersion> versions) {
    return active(versions).orElse(versions.get(0));
  }

  /** Checks the types too: a version stored before types were checked may have an unsupported one. */
  private static void refuseToGoLive(VersionStore store, ModelVersion version) {
    DmnModelInfo info = store.describe(version);
    UnsupportedTypes.refuse(version.model(), info);
    List<String> changes = fieldChanges(projectInfo(version.model()), info);
    if (!changes.isEmpty()) {
      throw RuleEngineApiException.conflict(RuleEngineApiException.FIELDS_CHANGED,
          Errors.NOT_LIVE.formatted(version.version(), version.model(), String.join("; ", changes)),
          changes.stream().map(change -> new Message(Message.WARN, change, null, null)).toList());
    }
  }

  /**
   * Returns why the version cannot go live: the fields it changes against the project's .dmn file. Empty if there
   * are none, or if no project has a file of the model, so no process maps it.
   */
  private static List<String> fieldChanges(DmnModelInfo project, DmnModelInfo version) {
    return project == null || version == null ? List.of() : FieldChanges.between(project, version);
  }

  /** Returns the fields of the model's .dmn file in a project of the application; null if there is none. */
  private static DmnModelInfo projectInfo(String model) {
    return projectFile(model).map(file -> ProjectDmnFiles.load(file).info()).orElse(null);
  }

  private static Optional<DmnFile> projectFile(String model) {
    return projectFiles().stream().filter(file -> file.model().equals(model)).findFirst();
  }

  /** Returns the server-relative link to the DMN editor's process start; null if not found. */
  static String editorLink() {
    try {
      return Ivy.wf().findProcessStartsBySignature(EDITOR_START).stream()
          .findFirst()
          .map(start -> start.getLink().getRelative())
          .orElse(null);
    } catch (RuntimeException ex) {
      Ivy.log().debug(Logs.NO_EDITOR_LINK, ex);
      return null;
    }
  }

  /** Returns the .dmn files of this application's projects. For a model in several projects, the first one wins. */
  private static List<DmnFile> projectFiles() {
    try {
      var files = new ArrayList<DmnFile>();
      Application.current().projects().all()
          .flatMap(project -> ProjectDmnFiles.filesOf(project).stream())
          .filter(file -> files.stream().noneMatch(known -> known.model().equals(file.model())))
          .forEach(files::add);
      return files;
    } catch (RuntimeException ex) {
      Ivy.log().warn(Logs.UNLISTABLE_FILES, ex);
      return List.of();
    }
  }
}
