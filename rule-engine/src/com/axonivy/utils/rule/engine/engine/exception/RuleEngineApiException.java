package com.axonivy.utils.rule.engine.engine.exception;

import java.util.List;

import com.axonivy.utils.rule.engine.engine.entity.Message;

import jakarta.ws.rs.core.Response.Status;

/**
 * A refused call, e.g. for an unknown model or version, a version change the life cycle does not allow, an invalid
 * DMN file or a failed evaluation.
 */
public class RuleEngineApiException extends RuleEngineException {

  private static final long serialVersionUID = 1L;

  public static final String MODEL_NOT_FOUND = "MODEL_NOT_FOUND";
  public static final String VERSION_NOT_FOUND = "VERSION_NOT_FOUND";
  public static final String DECISION_NOT_FOUND = "DECISION_NOT_FOUND";
  public static final String NO_ACTIVE_VERSION = "NO_ACTIVE_VERSION";
  public static final String INVALID_MODEL = "INVALID_MODEL";
  public static final String INVALID_STATE = "INVALID_STATE";
  public static final String INVALID_REQUEST = "INVALID_REQUEST";
  public static final String EVALUATION_FAILED = "EVALUATION_FAILED";
  /** A version changes fields that processes map, so it cannot go live. */
  public static final String FIELDS_CHANGED = "FIELDS_CHANGED";
  /** An input or result has a type that is not supported, so the model is not stored. */
  public static final String UNSUPPORTED_TYPE = "UNSUPPORTED_TYPE";
  /** The DMN engine container answered HTTP 401 or 403. */
  public static final String UNAUTHORIZED = "UNAUTHORIZED";
  public static final String UNKNOWN = "UNKNOWN";

  /** The request was understood, but its evaluation failed. {@link Status} has no constant for it. */
  private static final int UNPROCESSABLE_CONTENT = 422;

  private final int statusCode;
  private final String code;
  private final transient List<Message> details;

  public RuleEngineApiException(int statusCode, String code, String message, List<Message> details, Throwable cause) {
    super(message, cause);
    this.statusCode = statusCode;
    this.code = code == null ? UNKNOWN : code;
    this.details = details == null ? List.of() : List.copyOf(details);
  }

  public static RuleEngineApiException badRequest(String code, String message) {
    return badRequest(code, message, null, null);
  }

  public static RuleEngineApiException badRequest(String code, String message, List<Message> details, Throwable cause) {
    return new RuleEngineApiException(Status.BAD_REQUEST.getStatusCode(), code, message, details, cause);
  }

  public static RuleEngineApiException notFound(String code, String message) {
    return new RuleEngineApiException(Status.NOT_FOUND.getStatusCode(), code, message, null, null);
  }

  public static RuleEngineApiException conflict(String code, String message) {
    return conflict(code, message, null);
  }

  public static RuleEngineApiException conflict(String code, String message, List<Message> details) {
    return new RuleEngineApiException(Status.CONFLICT.getStatusCode(), code, message, details, null);
  }

  public static RuleEngineApiException unprocessable(String code, String message, List<Message> details) {
    return new RuleEngineApiException(UNPROCESSABLE_CONTENT, code, message, details, null);
  }

  /** @return the HTTP status of the answer, or the one a REST API would use */
  public int statusCode() {
    return statusCode;
  }

  public String code() {
    return code;
  }

  /** @return the DMN engine's findings, the changed fields or the unsupported types */
  public List<Message> details() {
    return details == null ? List.of() : details;
  }

  /** @return true if no version of the model can be evaluated */
  public boolean isModelMissing() {
    return MODEL_NOT_FOUND.equals(code) || NO_ACTIVE_VERSION.equals(code);
  }
}
