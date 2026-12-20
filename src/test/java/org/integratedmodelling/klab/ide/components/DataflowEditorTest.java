package org.integratedmodelling.klab.ide.components;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.integratedmodelling.klab.api.data.RuntimeAsset;
import org.integratedmodelling.klab.api.engine.distribution.LocalInstance;
import org.integratedmodelling.klab.api.knowledge.Resource;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.KlabService;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.RuntimeService;
import org.integratedmodelling.klab.api.services.resources.ResourceSet;
import org.integratedmodelling.klab.api.services.runtime.DataflowExport;
import org.integratedmodelling.klab.ide.IDEContextScope;
import org.integratedmodelling.klab.ide.KlabIDEController;
import org.integratedmodelling.klabeditor.MonacoEditorView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DataflowEditorTest {
  @BeforeAll static void startFx() throws Exception {
    var ready = new CompletableFuture<Void>();
    try { Platform.startup(() -> { Platform.setImplicitExit(false); ready.complete(null); }); }
    catch (IllegalStateException started) { Platform.runLater(() -> ready.complete(null)); }
    ready.get(15, TimeUnit.SECONDS);
  }

  private static <T> T fx(Callable<T> code) throws Exception {
    var task = new FutureTask<>(code);
    Platform.runLater(task);
    return task.get(15, TimeUnit.SECONDS);
  }

  @Test void graphOpensFirstAndCommitsRefreshOnlyTheSelectedSource() throws Exception {
    var previous = KlabIDEController.instance();
    var scope = mock(IDEContextScope.class, RETURNS_DEEP_STUBS);
    when(scope.getId()).thenReturn("demo");
    var user = mock(UserScope.class, RETURNS_DEEP_STUBS);
    when(user.getUser().getUsername()).thenReturn("curator");
    var local = mock(ResourcesService.class);
    when(local.serviceId()).thenReturn("local-id");
    when(local.serviceName()).thenReturn("local");
    String urn = "local:curator:demo:accepted";
    var opened = new AtomicReference<String>();
    var stored = new AtomicReference<Resource>();
    var result = new ResourceSet();
    var entry = new ResourceSet.Resource();
    entry.setResourceUrn(urn);
    result.getResources().add(entry);
    when(local.submit(any(Resource.class), any(), same(user))).thenAnswer(call -> {
      assertFalse(Platform.isFxApplicationThread());
      var resource = call.getArgument(0, org.integratedmodelling.klab.api.services.resources.impl.ResourceImpl.class);
      if (stored.get() == null) {
        assertEquals(ResourcesService.SubmissionMode.ADD, call.getArgument(1));
        resource.setUrn(urn);
      } else {
        assertEquals(ResourcesService.SubmissionMode.REPLACE, call.getArgument(1));
        assertEquals(urn, resource.getUrn());
      }
      stored.set(resource);
      return List.of(result);
    });
    when(local.retrieve(urn, Resource.class, user)).thenAnswer(call -> stored.get());
    var status = mock(KlabService.ServiceStatus.class);
    when(local.status()).thenReturn(status);
    when(user.getServices(ResourcesService.class)).thenReturn(List.of(local));
    when(local.isLocal()).thenReturn(true);
    when(status.getServiceType()).thenReturn(KlabService.Type.RESOURCES);
    when(status.isOperational()).thenReturn(true);
    var runtime = mock(RuntimeService.class);
    var calls = new AtomicInteger();
    when(runtime.exportDataflowSnapshot(scope)).thenAnswer(request -> {
      assertFalse(Platform.isFxApplicationThread());
      return new DataflowExport("dataflow test" + calls.incrementAndGet() + " version 1.0 mode replay;",
          "demo:site", Map.of("reconstruction.observations", "1"));
    });
    var page = fx(() -> {
      new KlabIDEController() {
        @Override public UserScope user() { return user; }
        @Override public LocalInstance getLanguageServer() { return null; }
        @Override public void openLocalResource(ResourcesService service, String id) {
          assertSame(local, service);
          opened.set(id);
        }
      };
      var twin = new DigitalTwinEditor(scope, runtime, null) {
        @Override protected Node createEditor(RuntimeAsset asset) { return new Label("Graph"); }
      };
      twin.edit(twin.getRootAsset());
      return twin;
    });
    Path file = null;
    try {
      var tabs = fx(() -> (TabPane) ((SplitPane) page.getCenter()).getItems().getFirst());
      var view = fx(() -> {
        assertEquals(2, tabs.getTabs().size());
        assertEquals(0, tabs.getSelectionModel().getSelectedIndex());
        var tab = tabs.getTabs().get(1);
        assertEquals("Dataflow", tab.getText());
        var pane = (DataflowSourceView) tab.getContent();
        assertNull(pane.getCenter());
        assertEquals(0, calls.get());
        tabs.getSelectionModel().select(tab);
        return pane;
      });
      var monaco = awaitEditor(view);
      file = Path.of(URI.create(monaco.getDocumentUri()));
      assertTrue(file.toString().endsWith(".obs"));
      assertTrue(Files.readString(file).contains("dataflow test1 "));
      var publish = fx(() -> button(view, "Publish"));
      assertTrue(fx(publish::isDisabled));
      when(status.isAvailable()).thenReturn(true);
      KlabIDEController.instance().notifyServiceStatus(local, status);
      assertFalse(fx(publish::isDisabled));
      when(status.isAvailable()).thenReturn(false);
      KlabIDEController.instance().notifyServiceStatus(local, status);
      assertTrue(fx(publish::isDisabled));
      assertEquals(1, calls.get());
      fx(() -> { tabs.getSelectionModel().selectFirst(); return null; });
      page.knowledgeGraphModified();
      page.executionCommitted();
      when(status.isAvailable()).thenReturn(true);
      fx(() -> { assertEquals(1, calls.get()); tabs.getSelectionModel().select(1); return null; });
      assertSame(monaco, awaitEditor(view));
      assertFalse(fx(publish::isDisabled));
      page.knowledgeGraphModified();
      assertSame(monaco, awaitEditor(view));
      assertEquals(3, calls.get());
      assertTrue(Files.readString(file).contains("dataflow test3 "));
      fx(() -> {
        new javafx.scene.Scene(view);
        Platform.runLater(() -> {
          var pane = (DialogPane) javafx.stage.Window.getWindows().stream()
              .filter(window -> window.getScene().getRoot() instanceof DialogPane)
              .findFirst().orElseThrow().getScene().getRoot();
          ((Button) pane.lookupButton(pane.getButtonTypes().getLast())).fire();
        });
        publish.fire();
        return null;
      });
      await(() -> publish.getText().equals("Update") && !publish.isDisabled());
      var ready = new CompletableFuture<Void>();
      fx(() -> { monaco.runAfterEditorRendered(() -> ready.complete(null)); return null; });
      ready.get(10, TimeUnit.SECONDS);
      var open = fx(() -> button(view, "Open"));
      fx(() -> { open.fire(); return null; });
      assertEquals(urn, opened.get());
      verify(local, never()).retrieve(anyString(), eq(Resource.class), same(user));
      String original = fx(monaco::getText);
      String edited = original.replace("test3", "edited");
      assertNotEquals(original, edited);
      fx(() -> {
        monaco.setText(edited);
        monaco.markSaved(original);
        return null;
      });
      await(monaco::isDirty);
      page.executionCommitted();
      await(() -> button(view, "Load latest").isVisible());
      assertEquals(edited, fx(monaco::getText));
      fx(() -> { publish.fire(); return null; });
      await(() -> !publish.isDisabled() && !monaco.isDirty());
      assertEquals(edited, stored.get().getParameters().get("source"));
      verify(local, times(1)).retrieve(urn, Resource.class, user);
      verify(local, times(2)).submit(any(Resource.class), any(), same(user));
      assertTrue(fx(open::isVisible));
      fx(() -> { button(view, "Load latest").fire(); return null; });
      await(() -> monaco.getText().contains("dataflow test4 ") && !monaco.isDirty());
      assertEquals(4, calls.get());
    } finally {
      fx(() -> {
        page.close();
        var singleton = KlabIDEController.class.getDeclaredField("_this");
        singleton.setAccessible(true);
        singleton.set(null, previous);
        return null;
      });
    }
    assertFalse(Files.exists(file));
  }

  private static Button button(DataflowSourceView view, String text) {
    return ((HBox) ((VBox) view.getTop()).getChildren().getFirst()).getChildren().stream()
        .filter(Button.class::isInstance).map(Button.class::cast)
        .filter(b -> text.equals(b.getText())).findFirst().orElseThrow();
  }

  private static void await(Callable<Boolean> done) throws Exception {
    for (int i = 0; i < 200; i++) {
      if (fx(done)) return;
      Thread.sleep(25);
    }
    fail("Timed out waiting for the editor");
  }

  private static MonacoEditorView awaitEditor(DataflowSourceView view) throws Exception {
    for (int i = 0; i < 100; i++) {
      if (fx(view::getCenter) instanceof MonacoEditorView editor) return editor;
      Thread.sleep(25);
    }
    throw new AssertionError("Monaco did not open");
  }
}
