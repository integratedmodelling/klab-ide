package org.integratedmodelling.klab.ide.components;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.layout.BorderPane;
import javafx.scene.web.WebView;
import org.integratedmodelling.common.utils.Utils;
import org.integratedmodelling.klab.api.knowledge.Resource;
import org.integratedmodelling.klab.api.services.resources.TableDraft;

/** The same editor as Resources Web. Only text messages cross the embedded document boundary. */
final class TableEditorPane extends BorderPane {
  final WebView browser = new WebView();
  private long generation;

  TableEditorPane() {
    setCenter(browser);
    setMinHeight(340);
    setPrefHeight(600);
    browser.setContextMenuEnabled(false);
    browser.getEngine().setCreatePopupHandler(config -> null);
  }

  static Map<String,String> parameters(Resource resource) {
    var values = new LinkedHashMap<String,String>();
    for (String key : TableDraft.PARAMETERS) {
      Object value = resource.getParameters().get(key);
      if (value != null) values.put(key, value.toString());
    }
    return values;
  }

  private static String script() {
    try (var stream = Utils.class.getResourceAsStream("/klab/table-editor.js")) {
      if (stream == null) throw new IllegalStateException("Install matching k.LAB common editor assets");
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8)
          .replace("export function mountTableEditor", "function mountTableEditor");
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Cannot load table controls", e);
    }
  }

  void show(Resource resource, boolean draft, boolean editable, Consumer<Map<String,String>> change,
            BiFunction<TableDraft,File,TableDraft.Preview> preview, File attachment) {
    var engine = browser.getEngine();
    long current = ++generation;
    String adapter = resource.getAdapterType();
    var initial = new LinkedHashMap<String,Object>();
    initial.put("adapter",adapter);
    initial.put("schema",resource.getMetadata().get("table:schema"));
    initial.put("parameters",parameters(resource));
    initial.put("readOnly",!editable);
    initial.put("autoRead",draft && attachment != null);
    if (!resource.getLocalFiles().isEmpty()) initial.put("filename",resource.getLocalFiles().getFirst().getName());
    String urn = draft ? null : resource.getUrn();
    engine.setOnAlert(event -> {
      if (!editable || isDisabled() || generation != current) return;
      var data = Utils.Json.parseObject(event.getData(), TableDraft.class);
      if (!TableDraft.PARAMETERS.containsAll(data.parameters().keySet())) return;
      if ("edit".equals(data.adapter())) {
        change.accept(data.parameters());
        return;
      }
      var request = new TableDraft(adapter,urn,data.parameters(),data.invocation());
      CompletableFuture.supplyAsync(() -> preview.apply(request,attachment)).whenComplete((result,failure) ->
          Platform.runLater(() -> {
            if (generation != current) return;
            var response = failure == null && result != null ? result :
                TableDraft.Preview.error("Preview failed. Check source, permissions and adapter version.");
            engine.executeScript("window.completePreview(" + Utils.Json.asString(response) + ")");
          }));
    });
    engine.getLoadWorker().stateProperty().addListener(new javafx.beans.value.ChangeListener<Worker.State>() {
      @Override public void changed(javafx.beans.value.ObservableValue<? extends Worker.State> source,
                                    Worker.State before, Worker.State after) {
        if (after != Worker.State.SUCCEEDED) return;
        source.removeListener(this);
        if (generation != current) return;
        engine.executeScript(script() + """
            window.editor = mountTableEditor(document.getElementById('table'), INITIAL_DATA,
              parameters => alert(JSON.stringify({adapter:'edit',parameters})),
              (parameters,invocation) => new Promise(resolve => {
                window.completePreview = resolve
                alert(JSON.stringify({adapter:'preview',parameters,invocation}))
              }))
            """.replace("INITIAL_DATA",Utils.Json.asString(initial)));
      }
    });
    engine.loadContent("""
        <!doctype html><html lang="en"><head><meta charset="utf-8">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
        <style>body{margin:8px}#table{display:block;--klab-primary:#0969da}</style>
        </head><body><main id="table"></main></body></html>
        """);
  }
}
