package com.axonivy.utils.rule.engine.dmn;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.engine.entity.Message;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.mapping.DmnType;

/**
 * Finds the inputs and results of a model whose types are not mapped (see {@link DmnType}), e.g. a date, a
 * structure, a list, Any or no type at all. Such a model is neither stored nor evaluated.
 */
public final class UnsupportedTypes {

  private interface Findings {
    String INPUT = "the input '%s' %s";
    String OUTPUT = "the output '%s' of the decision '%s' %s";
    String TYPE = "has the type %s";
    String NO_TYPE = "has no type";
  }

  private interface Summaries {
    String SUMMARY = "%s uses types that are not supported: %s. Supported are " + DmnType.DMN_NAMES + ".";
    String THE_MODEL = "The model '%s'";
  }

  private UnsupportedTypes() {}

  /** Returns every input and result with an unsupported type, in words; empty if there is none. */
  public static List<String> of(DmnModelInfo info) {
    return of(info, info.inputNames(), info.decisions());
  }

  /**
   * @param inputs names of the inputs to check, e.g. those a decision needs
   * @param decisions the decisions whose results are checked
   */
  public static List<String> of(DmnModelInfo info, Collection<String> inputs, Collection<DmnModelInfo.Decision> decisions) {
    var findings = new ArrayList<String>();
    Map<String, String> inputTypes = info.inputTypes();
    for (String input : inputs) {
      String type = inputTypes.get(input);
      if (DmnType.ofDmn(type).isEmpty()) {
        findings.add(Findings.INPUT.formatted(input, described(type)));
      }
    }
    for (var decision : decisions) {
      for (var output : decision.outputs()) {
        if (DmnType.ofDmn(output.type()).isEmpty()) {
          findings.add(Findings.OUTPUT.formatted(output.name(), decision.name(), described(output.type())));
        }
      }
    }
    return findings;
  }

  /**
   * @param info null if the model cannot be read; the DMN engine reports that
   * @throws RuleEngineApiException UNSUPPORTED_TYPE with the findings, if there are any
   */
  public static void refuse(String model, DmnModelInfo info) {
    List<String> findings = info == null ? List.of() : of(info);
    if (!findings.isEmpty()) {
      throw RuleEngineApiException.badRequest(RuleEngineApiException.UNSUPPORTED_TYPE,
          summary(Summaries.THE_MODEL.formatted(model), findings), findings.stream().map(Message::error).toList(), null);
    }
  }

  /**
   * Returns one sentence with all findings and the supported types.
   *
   * @param what the subject of the sentence, e.g. <code>The model 'discount'</code>
   * @param findings the result of {@link #of}
   */
  public static String summary(String what, List<String> findings) {
    return Summaries.SUMMARY.formatted(what, String.join("; ", findings));
  }

  private static String described(String type) {
    return type == null ? Findings.NO_TYPE : Findings.TYPE.formatted(type);
  }
}
