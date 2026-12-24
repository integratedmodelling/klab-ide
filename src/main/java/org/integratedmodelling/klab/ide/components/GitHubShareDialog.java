package org.integratedmodelling.klab.ide.components;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.resources.GitHubShare;
import org.integratedmodelling.klab.api.services.resources.GitHubShare.Action;
import org.integratedmodelling.klab.api.services.resources.ResourceSet;

/** All remote work runs on the project's hosting service, including credential discovery. */
final class GitHubShareDialog {
  private final Dialog<Void> dialog = new Dialog<>();
  private final ComboBox<GitHubShare.Credential> credentials = new ComboBox<>();
  private final ComboBox<String> owner = new ComboBox<>();
  private final CheckBox privateRepo = new CheckBox("Private repository");
  private final Label status = new Label();
  private final Label destination = new Label();
  private final PauseTransition debounce = new PauseTransition(Duration.millis(350));
  private final Button share;
  private final Button cancel;
  private final ResourcesService service;
  private final String project;
  private final UserScope user;
  private final Consumer<List<ResourceSet>> onChanges;
  private String login;
  private int generation;
  private boolean publishing;

  GitHubShareDialog(Window window, ResourcesService service, String project, UserScope user,
                    Consumer<List<ResourceSet>> onChanges) {
    this.service = service;
    this.project = project;
    this.user = user;
    this.onChanges = onChanges;
    dialog.initOwner(window);
    dialog.setTitle("Share on GitHub");
    dialog.setHeaderText("Share " + project + " on GitHub");
    var pane = dialog.getDialogPane();
    var create = new ButtonType("Create and push", ButtonBar.ButtonData.OK_DONE);
    pane.getButtonTypes().addAll(create, ButtonType.CANCEL);
    share = (Button) pane.lookupButton(create);
    cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
    share.setDisable(true);
    credentials.setDisable(true);
    owner.setDisable(true);
    owner.setEditable(true);
    owner.setPromptText("Select an account or enter an organization");
    owner.setTooltip(new Tooltip("Select an account or type the name of a GitHub organization."));
    privateRepo.setSelected(true);
    destination.setWrapText(true);
    credentials.setMaxWidth(Double.MAX_VALUE);
    owner.setMaxWidth(Double.MAX_VALUE);
    GridPane.setHgrow(credentials, Priority.ALWAYS);
    var fields = new GridPane(12, 10);
    fields.addRow(0, new Label("Credentials"), credentials);
    fields.addRow(1, new Label("Owner"), owner);
    fields.add(privateRepo, 1, 2);
    var summary = new Label("The Resources service will commit and push all saved project files "
        + "except those excluded by Git. Check for sensitive files before sharing.");
    summary.setWrapText(true);
    status.setWrapText(true);
    status.setMinHeight(60);
    var content = new VBox(12, fields, destination, summary, status);
    content.setPrefWidth(460);
    pane.setContent(content);
    dialog.setOnCloseRequest(event -> { if (publishing) event.consume(); });
    dialog.setOnHidden(event -> { generation++; debounce.stop(); });
    credentials.valueProperty().addListener((observable, previous, selected) -> {
      debounce.stop();
      login = null;
      owner.setDisable(true);
      owner.getItems().clear();
      owner.getEditor().clear();
      destination.setText("");
      if (selected != null) run(Action.OWNERS, "Loading GitHub accounts…");
    });
    owner.getEditor().textProperty().addListener((observable, previous, selected) -> check());
    privateRepo.setOnAction(event -> updateDestination());
    debounce.setOnFinished(event -> run(Action.CHECK, "Checking repository availability…"));
    share.addEventFilter(ActionEvent.ACTION, event -> {
      event.consume();
      publishing = true;
      fields.setDisable(true);
      cancel.setDisable(true);
      run(Action.CREATE, "Creating the repository and pushing the initial commit…");
    });
  }

  void show() {
    dialog.show();
    run(Action.CREDENTIALS, "Looking up GitHub credentials…");
  }

  private String selectedOwner() {
    return owner.getEditor().getText().strip();
  }

  private void updateDestination() {
    destination.setText(selectedOwner().isEmpty() ? "" :
        (privateRepo.isSelected() ? "Private" : "Public") + " · github.com/" + selectedOwner() + "/" + project);
  }

  private void check() {
    if (login == null || publishing) return;
    generation++;
    debounce.stop();
    share.setDisable(true);
    updateDestination();
    if (!selectedOwner().matches("[a-zA-Z0-9][a-zA-Z0-9_-]{0,99}")) {
      status.setText("Select your account or enter a GitHub organization.");
      return;
    }
    status.setText("Checking repository availability…");
    debounce.playFromStart();
  }

  private void run(Action action, String message) {
    int current = ++generation;
    status.setText(message);
    share.setDisable(true);
    var credential = credentials.getValue();
    var request = new GitHubShare.Request(action, credential == null ? null : credential.id(),
        login, selectedOwner(), privateRepo.isSelected());
    CompletableFuture.supplyAsync(() -> service.shareOnGitHub(project, request, user))
        .whenComplete((result, failure) -> Platform.runLater(() -> {
          if (current != generation || !dialog.isShowing()) return;
          if (action == Action.CREATE) {
            publishing = false;
            cancel.setDisable(false);
            cancel.setText("Close");
          }
          if (failure != null || result == null) {
            status.setText(action == Action.CREATE
                ? "No confirmation from Resources. Check GitHub and refresh the project before retrying."
                : "Cannot reach GitHub sharing. Check service availability and administrator access.");
            return;
          }
          if (!result.changes().isEmpty()) onChanges.accept(result.changes());
          if (result.error() != null) {
            status.setText(result.error());
            return;
          }
          switch (action) {
            case CREDENTIALS -> {
              credentials.getItems().setAll(result.credentials());
              credentials.setDisable(false);
              credentials.getSelectionModel().selectFirst();
            }
            case OWNERS -> {
              login = result.login();
              owner.getItems().setAll(result.owners());
              owner.setDisable(false);
              owner.setValue(login);
              owner.getEditor().setText(login);
              check();
            }
            case CHECK -> {
              status.setText("Repository name available.");
              share.setDisable(false);
            }
            case CREATE -> dialog.close();
          }
        }));
  }
}
