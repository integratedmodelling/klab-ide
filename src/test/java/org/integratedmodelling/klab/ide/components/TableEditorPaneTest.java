package org.integratedmodelling.klab.ide.components;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.integratedmodelling.klab.api.services.resources.TableDraft;
import org.integratedmodelling.klab.api.services.resources.impl.ResourceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TableEditorPaneTest {
  private static <T> T fx(Callable<T> action) throws Exception {
    var task = new FutureTask<>(action);
    Platform.runLater(task);
    return task.get(15, TimeUnit.SECONDS);
  }

  @Test void existingResourcesChooseTheirSourceControlsWithoutReadingData() throws Exception {
    try { Platform.startup(() -> Platform.setImplicitExit(false)); }
    catch (IllegalStateException running) { /* shared JavaFX toolkit */ }
    var labels = Map.of("table.csv", "Character set", "table.excel", "Sheet number",
        "table.sql", "Operation", "table.sdmx", "Agency", "table.sparql", "Statement name");
    var calls = new AtomicInteger();
    for (var adapter : TableDraft.ADAPTERS) {
      var resource = new ResourceImpl();
      resource.setAdapterType(adapter + "@1.0.0");
      var pane = fx(() -> {
        var table = new TableEditorPane();
        new Scene(table, 750, 600);
        table.show(resource, false, false, ignored -> fail(), (request, source) -> {
          calls.incrementAndGet();
          return null;
        }, null);
        return table;
      });
      try {
        var engine = fx(() -> pane.browser.getEngine());
        String matches = "!!(window.editor && document.getElementById('table').shadowRoot"
            + ".querySelector('[aria-label=\\\"" + labels.get(adapter) + "\\\"]:disabled'))";
        for (int i = 0; i < 100; i++) {
          if (Boolean.TRUE.equals(fx(() -> engine.executeScript(matches)))) break;
          Thread.sleep(50);
        }
        assertEquals(true, fx(() -> engine.executeScript(matches)), adapter);
      } finally {
        fx(() -> { pane.browser.getEngine().load(null); return null; });
      }
    }
    assertEquals(0, calls.get());
  }

  @Test void draftReadsOnceAndEditsWithoutSendingCellsOrInvocations(@TempDir Path home) throws Exception {
    try { Platform.startup(() -> Platform.setImplicitExit(false)); }
    catch (IllegalStateException running) { /* shared JavaFX toolkit */ }
    var file = Files.writeString(home.resolve("mixed.csv"),"active,score\ntrue,2").toFile();
    var resource = new ResourceImpl();
    resource.setAdapterType("table.csv");
    resource.setLocalFiles(new ArrayList<>(List.of(file)));
    var calls = new AtomicInteger();
    var saved = new AtomicReference<Map<String,String>>();
    var loaded = new CountDownLatch(1);
    var pane = fx(() -> {
      var table = new TableEditorPane();
      new Scene(table, 750, 600);
      table.show(resource, true, true, saved::set, (request, source) -> {
        calls.incrementAndGet();
        assertNull(request.invocation());
        assertEquals(file, source);
        loaded.countDown();
        return new TableDraft.Preview(List.of(new TableDraft.Column(1,"active","boolean",0),
            new TableDraft.Column(2,"score","integer",0)),1,false,null,null,null,null);
      }, file);
      return table;
    });
    try {
      assertTrue(loaded.await(12,TimeUnit.SECONDS));
      String script = "document.getElementById('table').shadowRoot";
      var engine = fx(() -> pane.browser.getEngine());
      for(int i=0;i<80;i++) {
        if (Boolean.TRUE.equals(fx(() -> engine.executeScript(script+".querySelectorAll('tbody tr').length===2")))) break;
        Thread.sleep(50);
      }
      assertEquals(2,fx(() -> engine.executeScript(script+".querySelectorAll('tbody tr').length")));
      fx(() -> engine.executeScript("var root="+script+";"+
          "function click(name){Array.from(root.querySelectorAll('button')).find(b=>b.textContent===name).click()}"+
          "click('Fields');click('Add unmapped columns');click('Mapping');"+
          "var measures=root.querySelector('fieldset input');measures.value='active';measures.dispatchEvent(new Event('input'))"));
      assertEquals("quality",saved.get().get("mode"));
      assertTrue(saved.get().get("mapping").contains("boolean"));
      assertTrue(saved.get().get("mapping").contains("\"measures\":[\"active\"]"));
      assertFalse(saved.get().containsKey("select"));
      assertEquals(1,calls.get());
    } finally { fx(() -> {pane.browser.getEngine().load(null);return null;}); }
  }
}
