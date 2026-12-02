package org.integratedmodelling.klab.ide.components.cards;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import org.integratedmodelling.klab.api.authentication.*;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.KlabService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CredentialsViewTest {
  @BeforeAll static void startFx() throws Exception {
    var ready = new CompletableFuture<Void>();
    try {
      Platform.startup(() -> { Platform.setImplicitExit(false); ready.complete(null); });
    } catch (IllegalStateException started) {
      Platform.runLater(() -> ready.complete(null));
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  @Test void gitTokenIsMaskedAndCanBeKeptOrReplaced() throws Exception {
    var caller = mock(UserScope.class);
    var schema = new CredentialSchema("token", "Git access token", "basic", List.of(
        new CredentialSchema.Field("username", "Username", false, true),
        new CredentialSchema.Field("token", "Personal access token", true, true)));
    var info = new ExternalAuthenticationCredentials.CredentialInfo(
        "https://github.com/org", "Repository", "token", "set-1",
        Map.of("username", "git"), List.of("username", "token"), ResourcePrivileges.empty());

    for (String replacement : List.of("", "replacement-fixture-token")) {
      var service = mock(KlabService.class);
      when(service.getCredentialSchemas(caller)).thenReturn(List.of(schema));
      when(service.getCredentialInfo(caller)).thenReturn(List.of(info));
      var ready = new CompletableFuture<CredentialsView>();
      onFx(() -> {
        var view = new CredentialsView(service, caller);
        new Scene(view, 900, 600);
        view.disableProperty().addListener((o, previous, disabled) -> {
          if (!disabled) ready.complete(view);
        });
      });
      var view = ready.get(10, TimeUnit.SECONDS);
      onFx(() -> {
        view.applyCss();
        ((ListView<?>) view.lookup(".list-view")).getSelectionModel().select(0);
        view.applyCss();
        var username = (TextField) field(view, "Username *");
        var token = assertInstanceOf(PasswordField.class, field(view, "Personal access token *"));
        var save = view.lookupAll(".button").stream().filter(Button.class::isInstance)
            .map(Button.class::cast).filter(b -> b.getText().equals("Save credential set")).findFirst().orElseThrow();
        assertEquals("git", username.getText());
        assertTrue(token.getText().isEmpty());
        assertFalse(token.getPromptText().isBlank());
        username.clear();
        save.fire();
        verify(service, never()).addCredentials(anyString(), any(), any());
        username.setText("git");
        token.setText(replacement);
        save.fire();
        assertTrue(token.getText().isEmpty());
      });
      var write = ArgumentCaptor.forClass(ExternalAuthenticationCredentials.class);
      verify(service, timeout(5000)).addCredentials(eq(info.host()), write.capture(), same(caller));
      assertEquals(info.key(), write.getValue().getId());
      assertEquals("token", write.getValue().getScheme());
      assertEquals(replacement.isEmpty() ? Map.of("username", "git") : Map.of("username", "git", "token", replacement),
          write.getValue().getParameters());
    }
  }

  private static javafx.scene.Node field(CredentialsView view, String name) {
    return view.lookupAll(".label").stream().map(Label.class::cast)
        .filter(label -> name.equals(label.getText())).findFirst().orElseThrow().getLabelFor();
  }

  private static void onFx(Runnable action) throws Exception {
    var task = new FutureTask<Void>(action, null);
    Platform.runLater(task);
    task.get(10, TimeUnit.SECONDS);
  }
}
