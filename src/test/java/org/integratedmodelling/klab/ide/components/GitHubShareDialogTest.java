package org.integratedmodelling.klab.ide.components;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.resources.GitHubShare;
import org.integratedmodelling.klab.api.services.resources.ResourceSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GitHubShareDialogTest {
  @BeforeAll static void startFx() throws Exception {
    var ready = new CompletableFuture<Void>();
    try {
      Platform.startup(() -> { Platform.setImplicitExit(false); ready.complete(null); });
    } catch (IllegalStateException started) {
      Platform.runLater(() -> ready.complete(null));
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  private static <T> T fx(Callable<T> action) throws Exception {
    var task = new FutureTask<>(action);
    Platform.runLater(task);
    return task.get(10, TimeUnit.SECONDS);
  }

  private static DialogPane open(ResourcesService service, UserScope user,
                                 CompletableFuture<List<ResourceSet>> refreshed) throws Exception {
    return fx(() -> {
      new GitHubShareDialog(null, service, "im.demo", user, refreshed::complete).show();
      return Window.getWindows().stream().map(window -> window.getScene().getRoot())
          .filter(DialogPane.class::isInstance).map(DialogPane.class::cast).findFirst().orElseThrow();
    });
  }

  @Test void cancellingDuringDiscoveryDoesNotContinueOrPublish() throws Exception {
    var service = mock(ResourcesService.class);
    var user = mock(UserScope.class);
    var refreshed = new CompletableFuture<List<ResourceSet>>();
    var pending = new CompletableFuture<GitHubShare.Result>();
    var started = new CompletableFuture<Void>();
    when(service.shareOnGitHub(eq("im.demo"), any(), same(user))).thenAnswer(call -> {
      started.complete(null);
      return pending.get(10, TimeUnit.SECONDS);
    });
    var pane = open(service, user, refreshed);
    started.get(5, TimeUnit.SECONDS);
    fx(() -> {
      ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
      return null;
    });
    pending.complete(new GitHubShare.Result(
        List.of(new GitHubShare.Credential("selected", "Work")), List.of(), null, null, List.of()));
    verify(service, after(300).times(1)).shareOnGitHub(eq("im.demo"), any(), same(user));
    assertFalse(refreshed.isDone());
  }

  @Test void ownerChangeInvalidatesPendingCheckAndOnlyConfirmationPublishes() throws Exception {
    var service = mock(ResourcesService.class);
    var user = mock(UserScope.class);
    var requests = new LinkedBlockingQueue<GitHubShare.Request>();
    var firstCheck = new CompletableFuture<GitHubShare.Result>();
    var refreshed = new CompletableFuture<List<ResourceSet>>();
    var available = new GitHubShare.Result(List.of(), List.of(), null, null, List.of());
    var changes = List.of(new ResourceSet());
    when(service.shareOnGitHub(eq("im.demo"), any(), same(user))).thenAnswer(call -> {
      assertFalse(Platform.isFxApplicationThread());
      GitHubShare.Request request = call.getArgument(1);
      requests.add(request);
      return switch (request.action()) {
        case CREDENTIALS -> new GitHubShare.Result(
            List.of(new GitHubShare.Credential("token-id", "Work")), List.of(), null, null, List.of());
        case OWNERS -> new GitHubShare.Result(List.of(), List.of("ana", "team"), "ana", null, List.of());
        case CHECK -> request.owner().equals("ana") ? firstCheck.get(10, TimeUnit.SECONDS) : available;
        case CREATE -> new GitHubShare.Result(List.of(), List.of(), null, null, changes);
      };
    });
    var pane = open(service, user, refreshed);
    try {
      assertEquals(GitHubShare.Action.CREDENTIALS, requests.poll(5, TimeUnit.SECONDS).action());
      assertEquals(GitHubShare.Action.OWNERS, requests.poll(5, TimeUnit.SECONDS).action());
      assertEquals("ana", requests.poll(5, TimeUnit.SECONDS).owner());
      var ready = new CompletableFuture<Void>();
      var share = fx(() -> {
        var fields = (GridPane) ((VBox) pane.getContent()).getChildren().getFirst();
        var owners = (ComboBox<?>) fields.getChildren().get(3);
        var button = (Button) pane.lookupButton(pane.getButtonTypes().getFirst());
        assertTrue(button.isDisabled());
        button.disabledProperty().addListener((o, old, disabled) -> {
          if (!disabled) ready.complete(null);
        });
        owners.getSelectionModel().select(1);
        return button;
      });
      firstCheck.complete(GitHubShare.Result.failure("Already exists"));
      assertEquals("team", requests.poll(5, TimeUnit.SECONDS).owner());
      ready.get(5, TimeUnit.SECONDS);
      assertTrue(requests.isEmpty());
      fx(() -> { share.fire(); share.fire(); return null; });
      assertEquals(new GitHubShare.Request(GitHubShare.Action.CREATE, "token-id", "ana", "team", true),
          requests.poll(5, TimeUnit.SECONDS));
      assertSame(changes, refreshed.get(5, TimeUnit.SECONDS));
      assertTrue(requests.isEmpty());
    } finally {
      firstCheck.complete(available);
      fx(() -> { if (pane.getScene() != null) pane.getScene().getWindow().hide(); return null; });
    }
  }
}
