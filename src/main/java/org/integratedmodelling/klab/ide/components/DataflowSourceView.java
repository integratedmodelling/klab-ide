package org.integratedmodelling.klab.ide.components;

import atlantafx.base.theme.Styles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.integratedmodelling.klab.api.lang.KlabLanguage;
import org.integratedmodelling.klab.api.scope.ContextScope;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.RuntimeService;
import org.integratedmodelling.klab.api.services.runtime.DataflowExport;
import org.integratedmodelling.klab.ide.KlabIDEController;
import org.integratedmodelling.klab.ide.Theme;
import org.integratedmodelling.klab.ide.utils.AsyncOpen;
import org.integratedmodelling.klabeditor.MonacoEditorView;
import org.integratedmodelling.klabeditor.lsp.KlabLspService;
import org.integratedmodelling.klabeditor.lsp.LspDocumentSession;

/** Per-twin source preview. Neither Monaco nor the export request exists before selection. */
final class DataflowSourceView extends BorderPane implements AutoCloseable {
  private final DataflowPreview preview;
  private static final String LANGUAGE = KlabLanguage.OBSERVATION.languageId();
  private final AsyncOpen<MonacoEditorView, Boolean> opening = new AsyncOpen<>();
  private LspDocumentSession session;
  private volatile Path sourceFile;
  private final Label status = new Label();
  private final Button publish = new Button("Publish");
  private final Button retry = new Button("Retry");
  private final Button open = new Button("Open");
  private final Button latest = new Button("Load latest");
  private final Label error = new Label();
  private MonacoEditorView editor;
  private DataflowExport displayed;
  private DataflowPublication.Published published;
  private boolean publishing;
  private volatile boolean closed;
  private Runnable unsubscribe;
  private Dialog<?> dialog;

  DataflowSourceView(RuntimeService runtime, ContextScope scope) {
    this.preview = new DataflowPreview(() -> {
      var snapshot = runtime.exportDataflowSnapshot(scope);
      if (snapshot != null) writeSource(snapshot.source());
      return snapshot;
    },
        Thread::startVirtualThread, Platform::runLater, this::render);
    status.getStyleClass().add(Styles.TEXT_MUTED);
    status.setMaxWidth(Double.MAX_VALUE);
    status.setMinWidth(0);
    HBox.setHgrow(status, Priority.ALWAYS);
    publish.getStyleClass().addAll(Styles.SMALL, Styles.BUTTON_OUTLINED, Styles.SUCCESS);
    publish.setDisable(true);
    publish.setOnAction(event -> publish(null));
    retry.getStyleClass().add(Styles.SMALL);
    retry.setOnAction(event -> invalidate());
    retry.managedProperty().bind(retry.visibleProperty());
    for (var button : new Button[] {open, latest}) {
      button.getStyleClass().addAll(Styles.SMALL, Styles.BUTTON_OUTLINED);
      button.managedProperty().bind(button.visibleProperty());
      button.setVisible(false);
    }
    open.setOnAction(event -> {
      var controller = KlabIDEController.instance();
      var service = published.service(controller.user());
      if (service != null) controller.openLocalResource(service, published.urn());
      else updateAvailability();
    });
    latest.setTooltip(new Tooltip("Discard local edits and load the latest twin source"));
    latest.setOnAction(event -> {
      if (preview.snapshot() != null) display(preview.snapshot());
      updateAvailability();
    });
    var bar = new HBox(10, new Label("Dataflow source"), status, latest, open, retry, publish);
    bar.setAlignment(Pos.CENTER_LEFT);
    bar.setPadding(new Insets(6, 10, 6, 10));
    error.setWrapText(true);
    error.setPadding(new Insets(4, 10, 8, 10));
    error.getStyleClass().add(Styles.DANGER);
    error.managedProperty().bind(error.visibleProperty());
    error.setVisible(false);
    setTop(new VBox(bar, error));
  }

  // Keep the URI stable across commits. A late export cannot recreate a disposed file.
  private synchronized void writeSource(String text) {
    if (closed) return;
    try {
      if (sourceFile == null) sourceFile = Files.createTempFile("reconstruction-", ".obs");
      Files.writeString(sourceFile, text);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void openLanguageSession() {
    var controller = KlabIDEController.instance();
    var server = controller.getLanguageServer();
    var user = controller.user();
    if (server == null || user == null || session != null) return;
    var lsp = KlabLspService.getInstance();
    opening.open(editor, () -> lsp.ensureInitialized(server, user),
        () -> !closed && server == controller.getLanguageServer() && user == controller.user(),
        available -> {
          if (available) editor.runAfterEditorRendered(() -> {
            if (closed || session != null || !lsp.isInitialized()) return;
            editor.preloadKeywordHighlighterCache(LANGUAGE, lsp.getLanguageKeywords(LANGUAGE));
            session = new LspDocumentSession(editor, LANGUAGE, editor.getText());
          });
        }, failure -> status.setTooltip(new Tooltip("Language support unavailable")), () -> {});
  }

  void select(boolean visible) {
    if (closed) return;
    if (visible && unsubscribe == null) {
      unsubscribe = KlabIDEController.instance().onResourcesAvailabilityChanged(
          () -> Platform.runLater(this::updateAvailability));
    } else if (!visible && unsubscribe != null) {
      unsubscribe.run();
      unsubscribe = null;
    }
    preview.select(visible);
  }

  void invalidate() {
    if (closed) return;
    error.setVisible(false);
    latest.setVisible(false);
    publish.setDisable(true);
    preview.invalidate();
  }

  private void render() {
    var snapshot = preview.snapshot();
    retry.setVisible(preview.failure() != null);
    if (preview.failure() != null) {
      status.setText("Extraction failed");
      showError(preview.failure());
      setCenter(published != null && editor.isDirty() ? editor : null);
    } else if (snapshot == null) {
      error.setVisible(false);
      status.setText("Extracting committed dataflow…");
      if (published != null && editor.isDirty()) {
        setCenter(editor);
      } else {
        var loading = new ProgressIndicator();
        loading.setMaxSize(28, 28);
        setCenter(loading);
      }
    } else {
      // Keep a draft paired with the provenance of the snapshot it was edited from.
      if (snapshot != displayed && (published == null || !editor.isDirty() && !latest.isVisible()))
        display(snapshot);
      setCenter(editor);
      openLanguageSession();
    }
    updateAvailability();
  }

  private void display(DataflowExport snapshot) {
    latest.setVisible(false);
    error.setVisible(false);
    if (editor == null) {
      editor = new MonacoEditorView(sourceFile.toUri().toString(), ignored -> {});
      editor.setUseSharedLspMetadata(false);
      KlabIDEController.instance().conceptHighlighting().attach(editor, null);
      editor.loadEditor(snapshot.source(), LANGUAGE, theme(), true);
    } else if (published != null || !snapshot.source().equals(displayed.source())) {
      editor.setText(snapshot.source());
    }
    displayed = snapshot;
  }

  private static String theme() {
    return Theme.CURRENT_THEME.isDark() ? "vs-dark" : "vs";
  }

  private ResourcesService local(UserScope user) {
    return published == null ? DataflowPublication.local(user) : published.service(user);
  }

  private void updateAvailability() {
    if (closed || unsubscribe == null) return;
    var service = local(KlabIDEController.instance().user());
    open.setDisable(service == null || publishing);
    publish.setDisable(service == null || publishing || preview.snapshot() == null);
    latest.setDisable(publishing);
    latest.setVisible(preview.snapshot() != null && displayed != preview.snapshot());
    if (preview.snapshot() == null) return;
    if (publishing) status.setText(published == null ? "Creating local resource…" : "Updating local resource…");
    else if (service == null) status.setText("Local Resources unavailable");
    else updateEditorStatus();
  }

  private void updateEditorStatus() {
    if (closed || publish.isDisabled() || displayed == null) return;
    var count = displayed.metadata().get("reconstruction.observations");
    var state = published == null ? "Read-only" : editor.isDirty() ? "Unsaved edits" : "Editable";
    if (latest.isVisible()) status.setText("Twin changed · " + state);
    else if (count == null) status.setText(state);
    else status.setText(state + " · " + count + ("1".equals(count) ? " observation" : " observations"));
  }

  private void publish(String saveText) {
    if (closed || publishing || unsubscribe == null || preview.snapshot() == null) return;
    var controller = KlabIDEController.instance();
    var user = controller.user();
    var service = local(user);
    var snapshot = displayed;
    if (service == null) {
      updateAvailability();
      return;
    }
    var target = published;
    Supplier<String> submit;
    String text;
    if (target == null) {
      var prompt = publicationDialog(DataflowPublication.defaults(snapshot));
      dialog = prompt;
      var choice = prompt.showAndWait();
      dialog = null;
      if (closed || choice.isEmpty()) return;
      // A modal JavaFX dialog still processes incoming commits and service changes.
      if (snapshot != preview.snapshot()) {
        showError(new IllegalStateException("The twin changed. Review the refreshed source before publishing."));
        return;
      }
      if (user != controller.user() || !Objects.equals(service, local(user))) {
        updateAvailability();
        showError(new IllegalStateException("Local Resources changed. Please retry."));
        return;
      }
      text = snapshot.source();
      submit = () -> DataflowPublication.submit(service, user, snapshot, choice.get());
    } else {
      text = saveText == null ? editor.getText() : saveText;
      if (text.isBlank()) {
        showError(new IllegalArgumentException("The dataflow source is empty."));
        return;
      }
      var edited = new DataflowExport(text, snapshot.submission(), snapshot.metadata());
      submit = () -> target.update(service, user, edited);
    }
    publishing = true;
    error.setVisible(false);
    updateAvailability();
    CompletableFuture.supplyAsync(submit, Thread::startVirtualThread)
        .whenCompleteAsync((urn, failure) -> {
          if (failure == null) controller.refreshLocalResources();
          if (closed) return;
          publishing = false;
          if (failure != null) {
            showError(failure);
          } else if (target == null) {
            published = new DataflowPublication.Published(service.serviceId(), urn);
            open.setTooltip(new Tooltip("Open " + urn + " in Resources"));
            open.setVisible(true);
            publish.setText("Update");
            publish.setTooltip(new Tooltip("Replace " + urn + " with the editor contents"));
            editor.setSaveAcknowledgementRequired(true);
            editor.setOnSave(this::publish);
            editor.setOnDirtyChanged(ignored -> updateEditorStatus());
            editor.loadEditor(displayed.source(), LANGUAGE, theme(), false);
          } else if (displayed == snapshot) {
            editor.markSaved(text);
          }
          updateAvailability();
        }, Platform::runLater);
  }

  private Dialog<DataflowPublication.Name> publicationDialog(DataflowPublication.Name defaults) {
    var prompt = new Dialog<DataflowPublication.Name>();
    prompt.initOwner(getScene().getWindow());
    prompt.setTitle("Publish dataflow");
    prompt.setHeaderText("Create a resource in local Resources for curation");
    var create = new ButtonType("Create resource", ButtonBar.ButtonData.OK_DONE);
    var pane = prompt.getDialogPane();
    pane.getButtonTypes().addAll(ButtonType.CANCEL, create);
    var namespace = new TextField(defaults.namespace());
    var id = new TextField(defaults.id());
    var fields = new GridPane();
    fields.setHgap(12);
    fields.setVgap(10);
    fields.setPrefWidth(470);
    var names = new Label("Namespace");
    names.setLabelFor(namespace);
    var identifier = new Label("Resource ID");
    identifier.setLabelFor(id);
    fields.addRow(0, names, namespace);
    fields.addRow(1, identifier, id);
    GridPane.setHgrow(namespace, Priority.ALWAYS);
    GridPane.setHgrow(id, Priority.ALWAYS);
    var hint = new Label();
    hint.setWrapText(true);
    hint.getStyleClass().add(Styles.TEXT_SMALL);
    fields.add(hint, 0, 2, 2, 1);
    pane.setContent(fields);
    Runnable validate = () -> {
      var name = new DataflowPublication.Name(namespace.getText(), id.getText());
      pane.lookupButton(create).setDisable(!name.valid());
      hint.setText(name.valid() ? "Local resource  " + name.namespace() + ":" + name.id()
          : "Start each part with a letter. Use letters, digits, dots, underscores or hyphens.");
    };
    namespace.textProperty().addListener(ignored -> validate.run());
    id.textProperty().addListener(ignored -> validate.run());
    validate.run();
    prompt.setResultConverter(button -> button == create
        ? new DataflowPublication.Name(namespace.getText(), id.getText()) : null);
    return prompt;
  }

  private void showError(Throwable failure) {
    while (failure.getCause() != null && failure.getCause() != failure) failure = failure.getCause();
    error.setText(Objects.toString(failure.getMessage(), "The operation failed. Check the service log."));
    error.setVisible(true);
  }

  @Override public void close() {
    closed = true;
    if (unsubscribe != null) unsubscribe.run();
    if (dialog != null) dialog.close();
    preview.close();
    opening.cancelAll();
    if (session != null) session.close();
    if (editor != null) {
      KlabIDEController.instance().conceptHighlighting().detach(editor);
      editor.close();
    }
    synchronized (this) {
      if (sourceFile != null) {
        try { Files.deleteIfExists(sourceFile); }
        catch (IOException busy) { sourceFile.toFile().deleteOnExit(); }
      }
    }
  }
}
