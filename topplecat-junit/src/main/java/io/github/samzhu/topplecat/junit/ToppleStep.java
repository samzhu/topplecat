package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.ToppleCatException;
import java.util.Map;
import java.util.Objects;

/** Narrow, framework-provided capability for the currently active compiled Step. */
public final class ToppleStep {
  private AttachmentSink attachments;

  ToppleStep() {}

  /** Adds an allowlisted attachment to the active compiled Step. */
  public void attach(ToppleAttachment attachment) {
    if (attachments == null) {
      throw new ToppleCatException("ToppleStep.attach(...) requires an active compiled Step.");
    }
    attachments.attach(Objects.requireNonNull(attachment, "attachment"));
  }

  /** Records the selected JSON projection produced by a declared operation in this Step. */
  public void observe(String operationId, Map<String, ?> projection) {
    if (observations == null) {
      throw new ToppleCatException("ToppleStep.observe(...) requires an active compiled Step.");
    }
    observations.observe(
        Objects.requireNonNull(operationId, "operationId"),
        Objects.requireNonNull(projection, "projection"));
  }

  void bind(AttachmentSink sink, ObservationSink observationSink) {
    attachments = Objects.requireNonNull(sink, "sink");
    observations = Objects.requireNonNull(observationSink, "observationSink");
  }

  void clear() {
    attachments = null;
    observations = null;
  }

  private ObservationSink observations;

  interface AttachmentSink {
    void attach(ToppleAttachment attachment);
  }

  interface ObservationSink {
    void observe(String operationId, Map<String, ?> projection);
  }
}
