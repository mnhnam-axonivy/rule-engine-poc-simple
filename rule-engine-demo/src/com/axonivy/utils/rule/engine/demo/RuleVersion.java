package com.axonivy.utils.rule.engine.demo;

import com.axonivy.utils.rule.engine.RuleEngine;

import ch.ivyteam.ivy.environment.Ivy;

/**
 * The model version that decided. <code>RuleEngine/Decide</code> stores it in the case custom field
 * <code>ruleVersion_&lt;model&gt;</code>.
 */
public final class RuleVersion {

  private RuleVersion() {}

  /** @return the version that last decided in this case, or null if none did */
  public static Integer ofCase(String model) {
    var wfCase = Ivy.wfCase();
    if (wfCase == null) {
      return null;
    }
    String version = wfCase.customFields().stringField(RuleEngine.VERSION_FIELD_PREFIX + model).getOrNull();
    return version == null ? null : Integer.valueOf(version);
  }
}
