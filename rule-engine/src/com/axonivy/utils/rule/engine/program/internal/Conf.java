package com.axonivy.utils.rule.engine.program.internal;

/**
 * Keys of the element configuration, as stored in the process.
 * <p>The mask maps objects, with the keys of Smart Workflow: {@link #INPUT}, {@link #RESULT_TYPE} and
 * {@link #RESULT_MAPPING}. A process of rule-engine-poc may still have a key per input and result, which names the
 * choice of {@link #DECISION} it belongs to: <code>decision[&lt;choice&gt;].&lt;name&gt;</code>. The element reads
 * them as long as none of the object keys is set.</p>
 */
public interface Conf {
  /** Selected decision: <code>model#decision</code>, or <code>model</code> for all decisions of the model. */
  String DECISION = "decision";
  /** The object the inputs read their fields from, e.g. <code>in.invoice</code>; empty: the process data. */
  String INPUT = "input";
  /** The class of a new object for the results, e.g. <code>com.acme.Discount.class</code>; empty: none. */
  String RESULT_TYPE = "resultType";
  /**
   * Where the results go, e.g. <code>in.discount</code>: the new object of {@link #RESULT_TYPE} is assigned to it, or,
   * without a result type, the results fill its fields. Empty: into the object of {@link #INPUT}.
   */
  String RESULT_MAPPING = "resultMapping";
  /** Separates model and decision in the value of {@link #DECISION}. */
  String SEPARATOR = "#";

  /** @return the value of {@link #DECISION} that selects a decision of the model, or all of them if it is null */
  static String choice(String model, String decision) {
    return decision == null ? model : model + SEPARATOR + decision;
  }

  /**
   * @return the key of the process data an input reads, e.g.
   *         <code>decision[invoice-discount#discount].input.orderAmount</code> for <code>in.invoice.amount</code>
   */
  static String inputKey(String choice, String input) {
    return DECISION + "[" + choice + "].input." + input;
  }

  /**
   * @return the key of the field a result fills, e.g. <code>decision[invoice-discount#discount].output.discountPercent</code>
   *         for <code>in.invoice.discountPercent</code>. With all decisions of a model selected, the key names the
   *         decision of the result too: <code>decision[invoice-approval].output.approval.nextStep</code>
   */
  static String outputKey(String choice, String decision, String output) {
    String result = choice.contains(SEPARATOR) ? output : decision + "." + output;
    return DECISION + "[" + choice + "].output." + result;
  }
}
