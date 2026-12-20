package org.integratedmodelling.klab.ide.components;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.integratedmodelling.klab.api.services.runtime.DataflowExport;
import org.junit.jupiter.api.Test;

class DataflowPreviewTest {
  @Test void onlyLoadsSelectedRevisionsAndDiscardsOverlappingResults() {
    var worker = new ArrayDeque<Runnable>();
    var ui = new ArrayDeque<Runnable>();
    var calls = new AtomicInteger();
    var updates = new AtomicInteger();
    var view = new DataflowPreview(
        () -> new DataflowExport("snapshot" + calls.incrementAndGet(), null, Map.of()),
        worker::add, ui::add, updates::incrementAndGet);
    view.invalidate();
    view.invalidate();
    assertTrue(worker.isEmpty());
    view.select(true);
    assertEquals(1, worker.size());
    worker.remove().run();
    view.invalidate();
    view.invalidate();
    assertTrue(worker.isEmpty());
    ui.remove().run();
    assertNull(view.snapshot());
    assertEquals(1, worker.size());
    worker.remove().run();
    ui.remove().run();
    assertEquals("snapshot2", view.snapshot().source());
    view.select(false);
    view.select(true);
    assertTrue(worker.isEmpty());
    view.select(false);
    view.invalidate();
    assertNull(view.snapshot());
    assertTrue(worker.isEmpty());
    view.select(true);
    worker.remove().run();
    int before = updates.get();
    view.close();
    ui.remove().run();
    assertNull(view.snapshot());
    assertEquals(before, updates.get());
    assertEquals(3, calls.get());
  }

  @Test void failedRefreshCannotPublishAStaleSnapshotAndCanRetry() {
    var count = new AtomicInteger();
    var view = new DataflowPreview(() -> count.incrementAndGet() == 2 ? null
        : new DataflowExport("current", null, Map.of()), Runnable::run, Runnable::run, () -> {});
    view.select(true);
    assertNotNull(view.snapshot());
    view.invalidate();
    assertNull(view.snapshot());
    assertNotNull(view.failure());
    view.invalidate();
    assertNull(view.failure());
    assertEquals("current", view.snapshot().source());
    view.close();
  }
}
