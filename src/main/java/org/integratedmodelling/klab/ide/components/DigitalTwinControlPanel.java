package org.integratedmodelling.klab.ide.components;

import atlantafx.base.theme.Styles;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import org.integratedmodelling.klab.api.data.KnowledgeGraph;
import org.integratedmodelling.klab.api.data.Metadata;
import org.integratedmodelling.klab.api.data.RuntimeAsset;
import org.integratedmodelling.klab.api.knowledge.observation.Observation;
import org.integratedmodelling.klab.api.knowledge.observation.scale.time.Schedule;
import org.integratedmodelling.klab.api.lang.kim.KimNamespace;
import org.integratedmodelling.klab.api.provenance.Activity;
import org.integratedmodelling.klab.ide.IDEContextScope;
import org.integratedmodelling.klab.ide.KlabIDEController;
import org.integratedmodelling.klab.ide.Theme;
import org.integratedmodelling.klab.ide.api.DigitalTwinViewer;
import org.integratedmodelling.klab.ide.components.cards.GeometryCard;
import org.integratedmodelling.klab.ide.components.generic.IconLabel;
import org.integratedmodelling.klab.ide.components.generic.Switcher;
import org.integratedmodelling.klab.ide.components.generic.TaskCancellationButton;
import org.integratedmodelling.klab.ide.components.generic.TreeSearchField;
import org.integratedmodelling.klab.ide.components.treeviews.ActivityTree;
import org.integratedmodelling.klab.ide.components.treeviews.ObservationTree;
import org.integratedmodelling.klab.ide.components.treeviews.ObserverTree;
import org.integratedmodelling.klab.ide.components.treeviews.ScenarioTree;
import org.integratedmodelling.klab.ide.pages.EditorPage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.material2.Material2AL;

/**
 * Controlled by the current DT peer installed in the main IDE controller. Differently from other DT
 * views, this one is installed in all {@link EditorPage}s, although it may not be in view. Its
 * visibility is controlled for the current editor page using the UI status bar. The current DT can
 * be swapped, which causes all instances of the DT control panel to be refocused.
 *
 * <p>Center area shows content of the DT according to the selected viee in IDLE or COMPUTING state,
 * and displays the "drop here" arrow when in RECEIVING mode (normally during a drag of a suitable
 * resolvable from the associated editor page).
 */
public class DigitalTwinControlPanel extends BorderPane implements DigitalTwinViewer {

  private final ProgressIndicator progressIndicator;
  private final HBox topBar;
  private final Button resetButton;
  private final Button activitiesButton;
  private final Button scenarioButton;
  private final Button observationButton;
  private final Button observerButton;
  private final Button homeButton;
  private final Switcher searchArea;
  private final TaskCancellationButton stopButton;
  private final TreeSearchField<Activity> activitySearch;
  private final TreeSearchField<RuntimeAsset> observationSearch;
  private final TreeSearchField<RuntimeAsset> observerSearch;
  private final TreeSearchField<KimNamespace> scenarioSearch;

  @Deprecated
  // FIXME don't copy, carry over from the modeler
  private volatile IDEContextScope scope;

  public enum Status {
    IDLE,
    COMPUTING,
    ERROR,
    RECEIVING,
    INFO
  }

  public enum View {
    ACTIVITIES,
    OBSERVATIONS,
    OBSERVERS,
    SCENARIOS,
    IDLE;
  }

  private StackPane dropZone;
  private Status status = Status.IDLE;
  private ActivityTree activityTree;
  private ObservationTree observationTree;
  private ScenarioTree scenarioTree;
  private ObserverTree observerTree;

  private View currentView = View.OBSERVATIONS;
  private final AtomicReference<CompletableFuture<Observation>> activeSubmission =
      new AtomicReference<>();
  private volatile CompletableFuture<Observation> cancelledSubmission;

  public DigitalTwinControlPanel(int size, EditorPage<?, ?> editorPage) {

    super();

    setMinHeight(size);
    setMinWidth(size);

    // Create top control bar
    this.topBar = new HBox(0);
    topBar.setPrefHeight(38);
    topBar.setAlignment(Pos.CENTER_LEFT);
    topBar.setStyle("-fx-background-color: -color-neutral-muted;");

    this.activitiesButton =
        new Button("", new IconLabel(Theme.ACTIVITY_ICON, 14, "-color-fg-muted"));
    this.observationButton =
        new Button("", new IconLabel(Theme.KNOWLEDGE_GRAPH_ICON, 14, "-color-fg-muted"));
    this.observerButton = new Button("", new IconLabel(Theme.OBSERVER_ICON, 14, "-color-fg-muted"));
    this.scenarioButton = new Button("", new IconLabel(Theme.SCENARIO_ICON, 14, "-color-fg-muted"));
    this.resetButton =
        new Button("", new IconLabel(Material2AL.DELETE_FOREVER, 18, "-color-danger-fg"));

    resetButton.setOnAction(e -> editorPage.deleteScope(scope));


    activitiesButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);
    observationButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);
    observerButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);
    scenarioButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);
    resetButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);

    activitiesButton.setOnAction(click -> setView(View.ACTIVITIES));
    observationButton.setOnAction(click -> setView(View.OBSERVATIONS));
    observerButton.setOnAction(click -> { observerTree.update(scope); setView(View.OBSERVERS); });
    scenarioButton.setOnAction(click -> setView(View.SCENARIOS));

    var aTooltip = new Tooltip("Activities");
    var oTooltip = new Tooltip("Observations");
    var sTooltip = new Tooltip("Scenarios");
    var bTooltip = new Tooltip("Observers");

    aTooltip.setShowDelay(Duration.millis(200));
    oTooltip.setShowDelay(Duration.millis(200));
    sTooltip.setShowDelay(Duration.millis(200));
    bTooltip.setShowDelay(Duration.millis(200));

    activitiesButton.setTooltip(aTooltip);
    observationButton.setTooltip(oTooltip);
    observerButton.setTooltip(bTooltip);
    scenarioButton.setTooltip(sTooltip);

    activityTree = new ActivityTree();
    observationTree = new ObservationTree();
    scenarioTree = new ScenarioTree();
    observerTree = new ObserverTree();
    observerTree.setObserverEditor(observer -> {
      var targetScope = scope;
      if (targetScope == null) return;
      var controller = KlabIDEController.instance();
      var twinEditor = controller.getView(KlabIDEController.View.DIGITAL_TWINS, DigitalTwinView.class)
          .showDigitalTwin(targetScope);
      controller.selectView(KlabIDEController.View.DIGITAL_TWINS);
      twinEditor.openObserver(observer);
    });

    this.activitySearch = new TreeSearchField<>(activityTree, activityTree::matches);
    this.observationSearch = new TreeSearchField<>(observationTree, observationTree::matches);
    this.scenarioSearch = new TreeSearchField<>(scenarioTree, scenarioTree::matches);
    this.observerSearch = new TreeSearchField<>(observerTree, observerTree::matches);

    this.searchArea =
        new Switcher(
            Map.of(
                "activities",
                activitySearch,
                "observations",
                observationSearch,
                "scenarios",
                scenarioSearch,
                "observers",
                observerSearch));

    searchArea.show("activities");

    this.homeButton = new Button("", new IconLabel(Material2AL.HOME, 14, "-color-fg-default"));
    homeButton.setOnAction(e -> contextScopeAction());
    homeButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);

    homeButton.setOnContextMenuRequested(e -> showContextScopeMenu(e.getScreenX(), e.getScreenY()));

    var hbTooltip =
        new Tooltip("Click to bring the whole graph into view. Right-click to recontextualize.");
    hbTooltip.setShowDelay(Duration.millis(200));
    homeButton.setTooltip(hbTooltip);

    var conceptButton =
        new Button("", new IconLabel(Theme.WORLDVIEW_ICON, 14, "-color-fg-default"));
    conceptButton.setOnAction(
        e -> {
          var targetScope = scope;
          var controller = KlabIDEController.instance();
          SemanticComposerOverlay.show(conceptButton, dismiss -> new SemanticComposer(
              () -> KlabIDEController.scope().getService(org.integratedmodelling.klab.api.services.Reasoner.class),
              observable -> {
                if (scope != targetScope) {
                  return CompletableFuture.failedFuture(new IllegalStateException(
                      "The selected digital twin changed. Reopen the composer in the intended context."));
                }
                return CompletableFuture.supplyAsync(() -> {
                  if (scope != targetScope) {
                    throw new IllegalStateException("The selected digital twin changed. Reopen the composer.");
                  }
                  var submissionScope = targetScope == null ? controller.requireDefaultContext() : targetScope;
                  if (submissionScope == null) throw new IllegalStateException("No runtime is available.");
                  var submission = controller.observe(submissionScope, observable, false);
                  // Keep immediate adaptation failures in the composer. Once dispatched, the twin
                  // owns progress, cancellation and eventual failure notifications.
                  if (submission.isDone()) {
                    var observation = submission.join();
                    if (observation == null || observation.isEmpty()) {
                      throw new IllegalStateException("The observation could not be submitted. Review the activity notifications.");
                    }
                  }
                  return submission;
                });
              },
              dismiss, null, Duration.seconds(30),
              () -> AuthorityBrowser.Source.load(KlabIDEController.scope())).forObservation(), () -> {});
        });
    conceptButton.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_CIRCLE);
    HBox.setHgrow(searchArea, Priority.ALWAYS);
    HBox.setMargin(searchArea, new Insets(5, 0, 0, 0));

    this.progressIndicator = new ProgressIndicator(0);
    progressIndicator.setPrefSize(12, 12);
    progressIndicator.setMaxSize(12, 12);
    progressIndicator.setMinSize(12, 12);
    progressIndicator.setManaged(false);
    this.stopButton = new TaskCancellationButton();
    topBar
        .getChildren()
        .addAll(
            activitiesButton,
            observationButton,
            scenarioButton,
            observerButton,
            searchArea,
            stopButton,
            progressIndicator,
            homeButton,
            conceptButton,
            resetButton);

    setTop(topBar);

    activityTree.setMinSize(220, 220);

    dropZone = new StackPane();
    dropZone.setMinSize(220, 220);
    dropZone.setMaxSize(220, 220);
    dropZone.setStyle(
        "-fx-background-color: -color-bg-subtle;"
            + " -fx-border-color: -color-border-default;"
            + " -fx-border-width: 2;"
            + " -fx-border-style: dashed;"
            + " -fx-border-radius: 10;"
            + " -fx-background-radius: 10;");
    // DROP TARGET CONTENT: replace or extend this prompt when the receiving interaction evolves.
    Label dropLabel = new Label("Drop asset here");
    dropLabel.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 14px;");
    dropZone.getChildren().add(dropLabel);
    setCenter(null); // TODO use some idle view
  }

  private Status statusBeforeDrag;
  private long previewGeneration;

  public void beginReceiving(Object asset) {
    statusBeforeDrag = status;
    long generation = ++previewGeneration;
    Label prompt = new Label("Drop asset here");
    prompt.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 14px;");
    dropZone.getChildren().setAll(prompt);
    setStatus(Status.RECEIVING);
    if (asset instanceof org.integratedmodelling.klab.api.knowledge.organization.Project) {
      prompt.setText("Drop project to review deployment");
      prompt.setWrapText(true);
      prompt.setMaxWidth(200);
      return;
    }
    var grid=ObservationDropTarget.gridDefinition(asset);
    if (grid!=null) {
      prompt.setText("Install grid: "+grid.getName()+"\nApplies to the whole digital twin before observations");
      prompt.setWrapText(true); prompt.setMaxWidth(200);
      return;
    }
    var targetScope = scope;
    if (targetScope == null) return;
    var context = targetScope.getContextObservation();
    var observer = targetScope.getObserver();
    CompletableFuture.supplyAsync(
            () -> ObservationDropTarget.resolve(asset, targetScope, context, observer))
        .whenComplete(
            (target, failure) ->
                runOnFxThread(
                    () -> {
                      if (generation != previewGeneration
                          || status != Status.RECEIVING
                          || scope != targetScope
                          || failure != null
                          || target == null) return;
                      var preview = GeometryCard.spatialPreview(target.geometry());
                      preview.setMouseTransparent(true);
                      Label label = new Label(target.label());
                      label.setWrapText(true);
                      label.setMaxWidth(200);
                      label.setAlignment(Pos.CENTER);
                      label.setStyle(
                          "-fx-text-fill: -color-fg-default; -fx-padding: 6;");
                      Region labelBackground = new Region();
                      labelBackground.setStyle(
                          "-fx-background-color: -color-bg-default; -fx-background-radius: 5;");
                      labelBackground.setOpacity(0.7);
                      StackPane caption = new StackPane(labelBackground, label);
                      caption.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
                      caption.setMouseTransparent(true);
                      dropZone.getChildren().setAll(preview, caption);
                    }));
  }

  public void showDropProgress() {
    ++previewGeneration;
    ProgressIndicator spinner = new ProgressIndicator();
    spinner.setMaxSize(36, 36);
    dropZone.getChildren().setAll(spinner);
    setStatus(Status.RECEIVING);
  }

  public void endReceiving() {
    ++previewGeneration;
    if (status == Status.RECEIVING) {
      setStatus(statusBeforeDrag == null ? Status.IDLE : statusBeforeDrag);
    }
    statusBeforeDrag = null;
    dropZone.getChildren().clear();
  }

  /** Action for the home button, which resets the graph to the root of the KG */
  private void contextScopeAction() {
    observationTree.update(RuntimeAsset.CONTEXT_ASSET, null, scope);
  }

  private void showContextScopeMenu(double screenX, double screenY) {
    var homeContextMenu = new ContextMenu();
    homeContextMenu.setStyle("-fx-font-size: 11px;");
    if (scope != null && scope.getContextObservation() != null) {
      var homeMenuItem1 = new MenuItem("Reset the context observation");
      homeMenuItem1.setOnAction(
          e -> {
            scope.within(null);
            observationTree.refresh();
          });
      homeContextMenu.getItems().add(homeMenuItem1);
    }

    if (scope != null) {
      for (var commit : scope.getCommits()) {
        var homeMenuItem2 = new MenuItem(Theme.getLabel(commit.getFirst()));
        homeMenuItem2.setOnAction(
            e -> {
              observationTree.update(commit.getFirst(), null, scope);
            });
        homeContextMenu.getItems().addAll(homeMenuItem2);
      }
    }

    if (!homeContextMenu.getItems().isEmpty()) {
      homeContextMenu.show(homeButton, screenX, screenY);
    }
  }

  private void setView(View view) {
    if (this.currentView == view) return;
    this.currentView = view;
    this.setMainView();
  }

  private void loadScope(IDEContextScope scope) {
    this.scope = scope;
    if (scope != null && scope.getActivityGraph().vertexSet().isEmpty()) currentView = View.OBSERVATIONS;
    if (scope != null) {
      scope.addViewer(this);
      runOnFxThread(
          () -> {
            if (this.scope != scope) return;
            observationTree.update(scope.getFocalRoot(), scope.getFocalAsset(), scope);
            observerTree.update(scope);
            if (!scope.getActivityGraph().vertexSet().isEmpty()) {
              activityTree.update(scope);
            }
            setMainView();
          });
    } else {
      runOnFxThread(this::setMainView);
    }
  }

  private static void runOnFxThread(Runnable action) {
    if (Platform.isFxApplicationThread()) {
      action.run();
    } else {
      Platform.runLater(action);
    }
  }

  public Status getStatus() {
    return status;
  }

  public void setStatus(Status status) {
    this.status = status;
    runOnFxThread(
        () -> {
          switch (status) {
            case IDLE -> {
              homeButton.setManaged(true);
              homeButton.setVisible(true);
              progressIndicator.setManaged(false);
              progressIndicator.setVisible(false);
              progressIndicator.setProgress(0);
              setMainView();
            }
            case RECEIVING -> {
              setCenter(dropZone);
            }
            case COMPUTING -> {
              setMainView();
              setView(View.ACTIVITIES);
              homeButton.setManaged(false);
              homeButton.setVisible(false);
              progressIndicator.setManaged(true);
              progressIndicator.setVisible(true);
              progressIndicator.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
            }
            case ERROR, INFO -> {
              homeButton.setManaged(true);
              homeButton.setVisible(true);
              progressIndicator.setManaged(false);
              progressIndicator.setVisible(false);
              progressIndicator.setProgress(0);
              setMainView();
            }
          }
        });
  }

  private void setMainView() {

    if (scope == null) {
      setCenter(null); // TODO use some idle view
      //      this.contextPath.setSelectedCrumb(null);
    } else {
      if (status != Status.RECEIVING) {
        this.setCenter(
            switch (currentView) {
              case ACTIVITIES -> activityTree;
              case OBSERVATIONS -> observationTree;
              case OBSERVERS -> observerTree;
              case SCENARIOS -> scenarioTree;
              case IDLE -> null;
            });
      }
      this.searchArea.show(
          switch (currentView) {
            case ACTIVITIES -> "activities";
            case OBSERVATIONS -> "observations";
            case OBSERVERS -> "observers";
            case SCENARIOS -> "scenarios";
            case IDLE -> null;
          });
    }

    this.activitiesButton.setGraphic(
        new IconLabel(
            Theme.ACTIVITY_ICON,
            14,
            scope == null
                ? "-color-fg-muted"
                : (currentView == View.ACTIVITIES ? "-color-success-fg" : "-color-fg-default")));
    this.observationButton.setGraphic(
        new IconLabel(
            Theme.KNOWLEDGE_GRAPH_ICON,
            14,
            scope == null
                ? "-color-fg-muted"
                : (currentView == View.OBSERVATIONS ? "-color-success-fg" : "-color-fg-default")));
    this.observerButton.setGraphic(
        new IconLabel(
            Theme.OBSERVER_ICON,
            14,
            scope == null
                ? "-color-fg-muted"
                : (currentView == View.OBSERVERS ? "-color-success-fg" : "-color-fg-default")));
    this.scenarioButton.setGraphic(
        new IconLabel(
            Theme.SCENARIO_ICON,
            14,
            scope == null
                ? "-color-fg-muted"
                : (currentView == View.SCENARIOS ? "-color-success-fg" : "-color-fg-default")));
    this.homeButton.setGraphic(
        new IconLabel(
            (scope == null || scope.getContextObservation() == null)
                ? Material2AL.HOME
                : FontAwesomeSolid.HOME,
            (scope == null || scope.getContextObservation() == null) ? 16 : 14,
            scope == null ? "-color-fg-muted" : "-color-fg-default"));

    this.resetButton.setGraphic(
        new IconLabel(
            Material2AL.DELETE_FOREVER,
            18,
            scope == null ? "-color-fg-muted" : "-color-danger-fg"));

    outlineButton(this.activitiesButton, currentView == View.ACTIVITIES);
    outlineButton(this.observationButton, currentView == View.OBSERVATIONS);
    outlineButton(this.observerButton, currentView == View.OBSERVERS);
    outlineButton(this.scenarioButton, currentView == View.SCENARIOS);
  }

  private void outlineButton(Button button, boolean b) {
    if (scope == null) {
      button.getStyleClass().removeAll(Styles.BUTTON_OUTLINED);
      button.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
      button.setDisable(true);
    } else {
      button.setDisable(false);
      if (b) {
        button.getStyleClass().removeAll(Styles.FLAT);
        button.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.BUTTON_OUTLINED);
      } else {
        button.getStyleClass().removeAll(Styles.BUTTON_OUTLINED);
        button.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
      }
    }
  }

  @Override
  public void setDigitalTwin(IDEContextScope scope, boolean focus) {
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> setDigitalTwin(scope, focus));
      return;
    }
    var alignment=scope==null ? null : scope.getConfiguration().getGridAlignment();
    homeButton.setTooltip(new Tooltip(alignment==null ? "Click to bring the whole graph into view. Right-click to recontextualize." :
        "Grid: "+alignment.definitionUrn()+"\n"+alignment.projection()+"; cells "+alignment.stepX()+" x "+alignment.stepY()
        +"; "+(alignment.strict() ? "strict" : "nested resolutions")+"; "+(alignment.snap() ? "snapped anchor" : "exact anchor")));
    if (this.scope == scope) {
      if (scope != null) {
        observationTree.update(scope.getFocalRoot(), scope.getFocalAsset(), scope);
      }
      return;
    }
    close();
    loadScope(scope);
  }

  @Override
  public void close() {
    var previousScope = this.scope;
    this.scope = null;
    if (previousScope != null) {
      previousScope.removeViewer(this);
    }
    reset(null);
  }

  @Override
  public void closeDigitalTwin(IDEContextScope ideContextScope) {
    if (this.scope != null && this.scope.getId().equals(ideContextScope.getId())) {
      reset();
      this.scope = null;
      this.status = Status.IDLE;
      this.setMainView();
    }
  }

  @Override
  public void unsetDigitalTwin(IDEContextScope focalScope) {
    if (this.scope != null && this.scope.getId().equals(focalScope.getId())) {
      this.scope.removeViewer(this);
      this.scope = null;
      this.status = Status.IDLE;
      Platform.runLater(this::setMainView);
    }
  }

  public IDEContextScope getScope() {
    return this.scope;
  }

  @Override
  public void submissionStarted(Observation observation) {
    cancelledSubmission = null;
    setStatus(Status.COMPUTING);
  }

  @Override
  public void submissionTask(CompletableFuture<Observation> task) {
    if (!(task instanceof org.integratedmodelling.common.utils.Utils.Http.PollingFuture<?>)) {
      return;
    }
    activeSubmission.set(task);
    stopButton.monitor(task);
    task.whenComplete(
        (result, failure) -> {
          if (activeSubmission.compareAndSet(task, null)) {
            if (task.isCancelled()) {
              cancelledSubmission = task;
              setStatus(Status.IDLE);
            }
          }
        });
  }

  @Override
  public void submissionAborted(Observation observation) {
    var submission = activeSubmission.get();
    if ((submission != null && submission.isCancelled()) || cancelledSubmission != null) {
      setStatus(Status.IDLE);
    } else {
      setStatus(Status.ERROR);
    }
  }

  @Override
  public void submissionFinished(Observation observation) {
    var eventScope = scope;
    if (eventScope == null) return;
    if (observation.getId() == Observation.QUERY_ID) {
      runOnFxThread(() -> {
        if (scope == eventScope) setStatus(Status.IDLE);
      });
      return;
    }
    var root =
        observation.getMetadata().containsKey(Metadata.IM_COMMIT)
            ? observation.getMetadata().get(Metadata.IM_COMMIT, KnowledgeGraph.Commit.class)
            : RuntimeAsset.CONTEXT_ASSET;
    Platform.runLater(
        () -> {
          if (scope != eventScope) return;
          status = Status.IDLE;
          homeButton.setManaged(true);
          homeButton.setVisible(true);
          progressIndicator.setManaged(false);
          progressIndicator.setVisible(false);
          progressIndicator.setProgress(0);
          observationTree.update(root, observation, eventScope);
          setView(View.OBSERVATIONS);
        });
  }

  public void reset() {
    reset(scope);
  }

  private void reset(IDEContextScope scopeToReset) {
    runOnFxThread(
        () -> {
          if (scopeToReset != null && scope != scopeToReset) return;
          if (scopeToReset == null && scope != null) return;
          if (scopeToReset == null) {
            observationTree.reset();
            activityTree.reset();
            scenarioTree.reset();
            observerTree.reset();
          } else {
            observationTree.update(
                RuntimeAsset.CONTEXT_ASSET, scopeToReset.getContextObservation(), scopeToReset);
            activityTree.reset();
            observerTree.update(scopeToReset);
          }
        });
  }

  @Override
  public void setContext(Observation observation) {
    var eventScope = scope;
    if (eventScope == null) return;
    runOnFxThread(
        () -> {
          if (scope != eventScope) return;
          homeButton.setGraphic(
              observation == null
                  ? new IconLabel(Material2AL.HOME, 16, "-color-fg-default")
                  : new IconLabel(FontAwesomeSolid.HOME, 14, "-color-fg-default"));
          var tooltip =
              new Tooltip(
                  observation == null
                      ? "No context observation set"
                      : "Context observation set to " + Theme.getLabel(observation));
          tooltip.setShowDelay(Duration.millis(200));
          homeButton.setTooltip(tooltip);
          if (scope != null) {
            observationTree.refresh();
          }
        });
  }

  @Override
  public void setObserver(Observation observation) {
    var eventScope = scope;
    if (eventScope == null) return;
    runOnFxThread(
        () -> {
          if (scope != eventScope) return;
          observerTree.update(eventScope);
          observerButton.setTooltip(new Tooltip(observation == null ? "No observer selected"
              : "Observer: " + Theme.getLabel(observation)));
        });
  }

  @Override
  public void knowledgeGraphModified() {
    var currentScope = scope;
    if (currentScope != null) {
      Platform.runLater(
          () -> {
            if (scope == currentScope) {
              observationTree.update(
                  currentScope.getFocalRoot(), currentScope.getFocalAsset(), currentScope);
              observerTree.update(currentScope);
            }
          });
    }
  }

  @Override
  public void activitiesModified() {
    var currentScope = scope;
    if (currentScope != null) {
      runOnFxThread(
          () -> {
            if (scope == currentScope) {
              activityTree.update(currentScope);
            }
          });
    }
  }

  @Override
  public boolean isAffectedBy(IDEContextScope scope) {
    return this.scope != null && scope != null && this.scope.getId().equals(scope.getId());
  }

  @Override
  public void scheduleModified(Schedule schedule) {}

  @Override
  public void cleanup() {}
}
