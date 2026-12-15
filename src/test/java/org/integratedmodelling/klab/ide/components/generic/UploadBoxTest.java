package org.integratedmodelling.klab.ide.components.generic;

import static org.junit.jupiter.api.Assertions.*;

import atlantafx.base.theme.PrimerLight;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadBoxTest {
  @Test
  void largeDirectoryScrollsInsideDropTarget(@TempDir Path temp) throws Exception {
    var source = Files.createDirectory(temp.resolve("source"));
    var uploaded = new CountDownLatch(100);
    for (int i = 0; i < 100; i++) {
      Files.createFile(source.resolve("conservation_".repeat(6) + i + "_resource.json"));
    }

    try {
      Platform.startup(() -> Platform.setImplicitExit(false));
    } catch (IllegalStateException alreadyRunning) {
      // Other JavaFX tests share the toolkit.
    }
    var start = new FutureTask<>(() -> {
      var box = new UploadBox(temp.resolve("target").toString(), "Drop files",
          file -> uploaded.countDown(), null);
      var scene = new Scene(box, 320, 180);
      scene.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
      box.processDirectory(source.toFile());
      return box;
    });
    Platform.runLater(start);
    var box = start.get(10, TimeUnit.SECONDS);
    try {
      assertTrue(uploaded.await(15, TimeUnit.SECONDS));
      var check = new FutureTask<Void>(() -> {
        box.applyCss();
        box.layout();
        var pane = (ScrollPane) box.lookup(".scroll-pane");
        assertNotNull(pane);
        var rows = (VBox) pane.getContent();
        assertEquals(100, rows.getChildren().size());
        assertTrue(rows.getHeight() > pane.getViewportBounds().getHeight());
        assertTrue(rows.getWidth() <= pane.getViewportBounds().getWidth() + 1);
        assertTrue(box.getLayoutBounds().contains(pane.localToScene(pane.getLayoutBounds())));
        pane.setVvalue(pane.getVmax());
        box.layout();
        var last = rows.getChildren().getLast();
        assertTrue(box.getLayoutBounds().contains(last.localToScene(last.getLayoutBounds())));
        return null;
      });
      Platform.runLater(check);
      check.get(10, TimeUnit.SECONDS);
    } finally {
      Platform.runLater(box::dispose);
    }
  }
}
