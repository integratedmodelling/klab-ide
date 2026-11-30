package org.integratedmodelling.klab.ide.components.cards;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import org.integratedmodelling.klab.api.collections.Parameters;
import org.integratedmodelling.klab.api.identities.UserIdentity;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class UserViewComponentTest {
  @TempDir Path directory;

  @BeforeAll static void startFx() throws Exception {
    var ready = new CountDownLatch(1);
    try { Platform.startup(ready::countDown); }
    catch (IllegalStateException started) { Platform.runLater(ready::countDown); }
    assertTrue(ready.await(5, TimeUnit.SECONDS));
    Platform.setImplicitExit(false);
  }

  static <T> T fx(Callable<T> work) throws Exception {
    var result = new CompletableFuture<T>();
    Platform.runLater(() -> {
      try { result.complete(work.call()); }
      catch (Throwable e) { result.completeExceptionally(e); }
    });
    return result.get(5, TimeUnit.SECONDS);
  }

  UserScope user(String name) {
    var scope = mock(UserScope.class);
    var identity = mock(UserIdentity.class);
    when(scope.getUser()).thenReturn(identity);
    when(identity.getUsername()).thenReturn(name);
    when(identity.getData()).thenReturn(Parameters.create());
    when(identity.getGroups()).thenReturn(Set.of());
    when(identity.isAuthenticated()).thenReturn(true);
    return scope;
  }

  static VBox zone(UserViewComponent view) {
    return (VBox) view.lookup(".user-certificate-drop-zone");
  }

  static String text(UserViewComponent view) {
    return ((Label) view.lookup(".user-certificate-drop-zone-label")).getText();
  }

  static MenuButton accounts(UserViewComponent view) {
    return (MenuButton) view.lookup(".certificate-user-menu");
  }

  @Test void acceptsOneCertificateIncludingRenamedDownloads() throws Exception {
    var cert = Files.writeString(directory.resolve("klab.cert"), "data").toFile();
    var renamed = Files.writeString(directory.resolve("klab.cert (2)"), "data").toFile();
    var other = Files.writeString(directory.resolve("node.cert"), "data").toFile();
    assertTrue(UserViewComponent.acceptsCertificate(List.of(cert)));
    assertTrue(UserViewComponent.acceptsCertificate(List.of(renamed)));
    assertFalse(UserViewComponent.acceptsCertificate(List.of(other)));
    assertFalse(UserViewComponent.acceptsCertificate(List.of(cert, renamed)));
    assertFalse(UserViewComponent.acceptsCertificate(List.of(directory.toFile())));
    assertFalse(UserViewComponent.acceptsCertificate(List.of()));
  }

  @Test void importAddsAccountAndSelectionRefreshesIdentity() throws Exception {
    var saved = new AtomicReference<>(List.of("old"));
    var pending = new CompletableFuture<UserScope>();
    var view = fx(() -> new UserViewComponent(user("old"), () -> null, saved::get,
        file -> {
          saved.set(List.of("new", "old"));
          return CompletableFuture.completedFuture("new");
        },
        name -> {
          assertEquals("new", name);
          return pending;
        }));
    fx(() -> { view.importCertificate(directory.resolve("klab.cert").toFile()); return null; });
    fx(() -> {
      assertEquals("old", accounts(view).getText());
      assertTrue(text(view).contains("Certificate saved for new"));
      assertEquals(List.of("new", "old"),
          accounts(view).getItems().stream().map(item -> item.getText()).toList());
      accounts(view).getItems().getFirst().fire();
      assertTrue(zone(view).getPseudoClassStates().contains(PseudoClass.getPseudoClass("busy")));
      assertTrue(zone(view).getChildren().stream().anyMatch(ProgressIndicator.class::isInstance));
      assertTrue(accounts(view).isDisabled());
      assertTrue(text(view).contains("Authenticating new"));
      return null;
    });
    pending.complete(user("new"));
    fx(() -> {
      assertEquals("Authenticated as new", text(view));
      assertFalse(zone(view).getPseudoClassStates().contains(PseudoClass.getPseudoClass("busy")));
      assertEquals("new", accounts(view).getText());
      return null;
    });
  }

  @Test void localServicesDisableBothAccountActions() throws Exception {
    var rejection = new AtomicReference<String>("Stop all local services");
    var view = fx(() -> new UserViewComponent(user("old"), rejection::get, () -> List.of("new"),
        file -> fail("Import is disabled"), name -> fail("Switching is disabled")));
    fx(() -> {
      assertTrue(accounts(view).isDisabled());
      assertTrue(zone(view).isDisabled());
      view.importCertificate(directory.resolve("klab.cert").toFile());
      accounts(view).getItems().getFirst().fire();
      rejection.set(null);
      view.refreshAvailability();
      assertFalse(accounts(view).isDisabled());
      assertFalse(zone(view).isDisabled());
      return null;
    });
  }

  @Test void failureRemovesProgressAndAllowsRetry() throws Exception {
    var scope = user("user");
    var pending = new CompletableFuture<UserScope>();
    var view = fx(() -> new UserViewComponent(scope, () -> null, () -> List.of("other"),
        file -> fail("No import expected"), name -> pending));
    fx(() -> { view.switchUser("other"); return null; });
    pending.completeExceptionally(new IllegalStateException("Stop all local services"));
    fx(() -> {
      assertTrue(text(view).contains("Stop all local services"));
      assertTrue(zone(view).getPseudoClassStates().contains(PseudoClass.getPseudoClass("error")));
      assertFalse(zone(view).getChildren().stream().anyMatch(ProgressIndicator.class::isInstance));
      assertFalse(zone(view).getPseudoClassStates().contains(PseudoClass.getPseudoClass("busy")));
      assertEquals("user", accounts(view).getText());
      assertFalse(accounts(view).isDisabled());
      return null;
    });
  }
}
