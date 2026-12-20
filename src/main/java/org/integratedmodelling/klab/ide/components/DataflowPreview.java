package org.integratedmodelling.klab.ide.components;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.integratedmodelling.klab.api.services.runtime.DataflowExport;

/** Single-flight extraction. All state belongs to the UI thread, including completion delivery. */
final class DataflowPreview implements AutoCloseable {
  private final Supplier<DataflowExport> extract;
  private final Executor worker;
  private final Executor ui;
  private final Runnable changed;
  private long revision;
  private boolean selected;
  private boolean closed;
  private CompletableFuture<DataflowExport> pending;
  private DataflowExport snapshot;
  private Throwable failure;

  DataflowPreview(Supplier<DataflowExport> extract, Executor worker, Executor ui, Runnable changed) {
    this.extract = extract;
    this.worker = worker;
    this.ui = ui;
    this.changed = changed;
  }

  DataflowExport snapshot() { return snapshot; }
  Throwable failure() { return failure; }

  void select(boolean visible) {
    if (closed) return;
    selected = visible;
    if (visible) refresh();
  }

  void invalidate() {
    if (closed) return;
    revision++;
    snapshot = null;
    failure = null;
    if (selected) refresh();
  }

  private void refresh() {
    if (snapshot == null && pending == null) {
      long requested = revision;
      failure = null;
      pending = CompletableFuture.supplyAsync(extract, worker);
      pending.whenCompleteAsync((result, error) -> {
        pending = null;
        if (closed) return;
        if (requested != revision) {
          if (selected) refresh();
          return;
        }
        snapshot = result;
        failure = error != null ? error : result == null
            ? new IllegalStateException("Runtime returned no dataflow. Check the context and Runtime log.") : null;
        if (selected) changed.run();
      }, ui);
    }
    changed.run();
  }

  @Override public void close() {
    closed = true;
    if (pending != null) pending.cancel(true);
    snapshot = null;
  }
}
