package org.integratedmodelling.klab.ide.components;

import atlantafx.base.theme.Styles;
import atlantafx.base.theme.Tweaks;
import java.util.*;
import java.util.function.Consumer;

import com.brunomnsilva.smartgraph.graphview.SmartGraphPanel;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.integratedmodelling.common.logging.Logging;
import org.integratedmodelling.common.services.client.digitaltwin.ClientDigitalTwin;
import org.integratedmodelling.common.services.client.digitaltwin.ClientKnowledgeGraph;
import org.integratedmodelling.klab.api.data.KnowledgeGraph;
import org.integratedmodelling.klab.api.data.Metadata;
import org.integratedmodelling.klab.api.data.RuntimeAsset;
import org.integratedmodelling.klab.api.knowledge.KlabAsset;
import org.integratedmodelling.klab.api.knowledge.SemanticType;
import org.integratedmodelling.klab.api.knowledge.observation.Observation;
import org.integratedmodelling.klab.api.knowledge.observation.scale.time.Schedule;
import org.integratedmodelling.klab.api.knowledge.organization.ProjectStorage;
import org.integratedmodelling.klab.api.scope.ContextScope;
import org.integratedmodelling.klab.api.scope.Persistence;
import org.integratedmodelling.klab.api.services.RuntimeService;
import org.integratedmodelling.klab.ide.IDEContextScope;
import org.integratedmodelling.klab.ide.KlabIDEApplication;
import org.integratedmodelling.klab.ide.KlabIDEController;
import org.integratedmodelling.klab.ide.Theme;
import org.integratedmodelling.klab.ide.api.DigitalTwinViewer;
import org.integratedmodelling.klab.ide.components.cards.ObservationCard;
import org.integratedmodelling.klab.ide.components.generic.IconLabel;
import org.integratedmodelling.klab.ide.components.generic.TreeSearchField;
import org.integratedmodelling.klab.ide.components.treeviews.KnowledgeGraphTree;
import org.integratedmodelling.klab.ide.pages.EditorPage;
import org.kordamp.ikonli.material2.Material2MZ;

public class DigitalTwinEditor extends EditorPage<IDEContextScope, RuntimeAsset>
    implements DigitalTwinViewer {

  private final Map<Long, org.integratedmodelling.klab.ide.components.cards.ObserverCard> observerCards = new HashMap<>();
  private final RuntimeService runtimeService;
  private final DigitalTwinView view;
  private ClientKnowledgeGraph knowledgeGraph;
  private KnowledgeGraphTree treeView;
  private RuntimeAsset context;
  private KnowledgeGraphView knowledgeGraphView;
  private DataflowSourceView dataflow;
  private final IDEContextScope contextScope;

  public DigitalTwinEditor(
      IDEContextScope contextScope,
      RuntimeService runtimeService,
      DigitalTwinView digitalTwinView) {
    super(contextScope);
    this.contextScope = contextScope;
    this.runtimeService = runtimeService;
    if (contextScope.getDigitalTwin() instanceof ClientDigitalTwin clientDigitalTwin) {
      this.knowledgeGraph = clientDigitalTwin.getKnowledgeGraph();
    }
    this.context = RuntimeAsset.CONTEXT_ASSET;
    this.view = digitalTwinView;
    this.contextScope.addViewer(this);
    setDigitalTwin(contextScope, true);
  }

  @Override
  public void knowledgeGraphModified() {
    Platform.runLater(() -> {
      if (dataflow != null) dataflow.invalidate();
      observerCards.values().forEach(org.integratedmodelling.klab.ide.components.cards.ObserverCard::geometryChanged);
    });
    if (treeView != null) {
      treeView.knowledgeGraphModified();
    }
    if (knowledgeGraphView != null) {
      knowledgeGraphView.knowledgeGraphModified();
    }
  }

  @Override
  public void executionCommitted() {
    Platform.runLater(() -> {
      if (dataflow != null) dataflow.invalidate();
    });
  }

  @Override
  public void temporalTransitionCommitted(org.integratedmodelling.klab.api.digitaltwin.TransitionCommit transition) {
    // Fetch on the scope's serial worker, before handing UI work to JavaFX.
    var refreshed=new java.util.HashMap<Long,Observation>();
    for(var delta:transition.qualities()) {
      var observation=knowledgeGraph.getAsset(delta.observationId(),contextScope,Observation.class);
      if(observation!=null) refreshed.put(observation.getId(),observation);
    }
    Platform.runLater(() -> {
      for(var openAsset:getOpenEditorAssets()) {
        var observation=refreshed.get(openAsset.getId());
        if(observation!=null) refreshEditor(openAsset,observation);
      }
    });
  }

  @Override
  public void scheduleModified(Schedule schedule) {
    if (knowledgeGraphView != null) {
      knowledgeGraphView.scheduleModified(schedule);
    }
  }

  @Override
  public void cleanup() {
    Platform.runLater(() -> this.view.removeDigitalTwin(contextScope));
  }

  @Override
  protected void onSingleClickItemSelection(RuntimeAsset value) {}

  @Override
  protected void onDoubleClickItemSelection(RuntimeAsset value) {}

  private ContextMenu activeContextMenu;

  @Override
  protected TreeView<RuntimeAsset> createContentTree() {

    treeView = new KnowledgeGraphTree(this, this.context, contextScope);
    treeView.getStyleClass().addAll(Tweaks.EDGE_TO_EDGE, Styles.DENSE);
    treeView.setShowRoot(false);
    treeView.setPrefWidth(340);
    this.knowledgeGraphView.setDigitalTwin(contextScope, true);
    return treeView;
  }

  @Override
  protected Node createTopMenu() {
    var searchField = new TreeSearchField<>(treeView, treeView::selectMatchingAsset);
    HBox.setHgrow(searchField, Priority.ALWAYS);

    var openInBrowser =
        new Button("", new IconLabel(Material2MZ.OPEN_IN_NEW, 16, "-color-fg-default"));
    openInBrowser.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
    openInBrowser.setAccessibleText("Open digital twin in browser");
    openInBrowser.setTooltip(new Tooltip("Open digital twin in browser"));
    var configuration = contextScope.getConfiguration();
    var twinUrl = configuration == null ? null : configuration.getUrl();
    if (twinUrl == null) {
      openInBrowser.setDisable(true);
    } else {
      openInBrowser.setOnAction(
          event -> KlabIDEApplication.instance().getHostServices()
              .showDocument(twinUrl.toExternalForm()));
    }

    var header = new HBox(searchField, openInBrowser);
    header.setAlignment(Pos.CENTER_LEFT);
    return header;
  }

  void showDetails(RuntimeAsset asset) {
    if (asset instanceof KlabAsset klabAsset) {
      edit(asset);
    }
  }

  void exportToFilesystem(RuntimeAsset observation) {
    Logging.INSTANCE.info("Exporting observation to filesystem: " + observation);
  }

  void setAsContext(Observation observation) {
    contextScope.within(observation);
  }

  @Override
  public void activitiesModified() {}

  @Override
  protected void onVisualize(boolean visibleAfterCall) {
    KlabIDEController.instance().setFocalEditor(this, visibleAfterCall);
  }

  @Override
  protected void configureDigitalTwinWidget(DigitalTwinControlPanel digitalTwinMinified) {
    digitalTwinMinified.setDigitalTwin(contextScope, true);
  }

  @Override
  public void edit(RuntimeAsset asset) {
    super.edit(asset);
    if (asset == context && dataflow == null) {
      dataflow = new DataflowSourceView(runtimeService, contextScope);
      var tab = addAuxiliaryEditor("dataflow", "Dataflow", dataflow, false);
      tab.setClosable(false);
      tab.selectedProperty().addListener((property, previous, selected) -> dataflow.select(selected));
      if (tab.isSelected()) dataflow.select(true);
    }
  }

  @Override
  protected Node createEditor(RuntimeAsset asset) {
    if (asset == context) {
      var ret =
          this.knowledgeGraphView =
              new KnowledgeGraphView(this.contextScope, this.knowledgeGraph, this);
      return ret;
    } else if (asset instanceof Observation observation) {
      return new ObservationCard(observation, contextScope, true);
    }
    return null;
  }

  public RuntimeAsset getRootAsset() {
    return this.context;
  }

  @Override
  public void submissionStarted(Observation observation) {}

  @Override
  public void submissionAborted(Observation observation) {}

  @Override
  public void submissionFinished(Observation observation) {
    if (observation.getId() == Observation.QUERY_ID) {
      if (!observation.isEmpty()) Platform.runLater(() -> edit(observation));
      return;
    }
    if (knowledgeGraphView != null) {
      knowledgeGraphView.submissionFinished(observation);
    }
    Platform.runLater(
        () -> {
          for (var openAsset : getOpenEditorAssets()) {
            if (openAsset instanceof Observation openObservation
                && openObservation.getId() == observation.getId()) {
              refreshEditor(openAsset, observation);
              break;
            }
          }
        });
  }

  @Override
  public void setContext(Observation observation) {
    if (treeView != null) {
      treeView.setContext(observation);
    }
  }

  @Override
  public void setObserver(Observation observation) {}

  public void selectAsset(RuntimeAsset asset) {
    // TODO we can link the action to the selection and stop here.
    Logging.INSTANCE.info("Selecting asset: " + asset);
    var item = treeView.findItemById(asset.getId());
    if (item != null) {
      Platform.runLater(
          () -> {
            treeView.getSelectionModel().select(item);
          });
    }
  }

  public KnowledgeGraphTree getKnowledgeTree() {
    return treeView;
  }

  @Override
  public boolean isAffectedBy(IDEContextScope scope) {
    return this.contextScope.getId().equals(scope.getId());
  }

  @Override
  public void setDigitalTwin(IDEContextScope scope, boolean focus) {

    //    this.digitalTwinControlPanel.setDigitalTwin(scope, focus);
  }

  @Override
  public void close() {

    /** TODO if the scope is ONE_OFF, should alert and remove */
    if (contextScope.getConfiguration().getPersistence() == Persistence.IDLE_TIMEOUT) {
      // TODO start timeout counter, add a notification (scope ... will be removed in xxxx if not
      // used again)
    }
    contextScope.removeViewer(this);
    if (knowledgeGraphView != null) {
      knowledgeGraphView.close();
    }
    if (treeView != null) {
      treeView.close();
    }
    super.close();
  }

  @Override
  public void closeDigitalTwin(IDEContextScope ideContextScope) {
    Platform.runLater(
        () -> {
          close();
          view.removeDigitalTwin(contextScope);
        });
  }

  @Override
  public void unsetDigitalTwin(IDEContextScope focalScope) {
    if (this.contextScope.getId().equals(focalScope.getId())) {
      this.view.removeDigitalTwin(focalScope);
    }
  }

  public void openObserver(Observation observer) {
    if (observer.getId() <= 0 || !observer.getObservable().is(SemanticType.AGENT)) return;
    String key = "observer:" + observer.getId();
    var card = observerCards.computeIfAbsent(observer.getId(), id ->
        new org.integratedmodelling.klab.ide.components.cards.ObserverCard(observer, contextScope, runtimeService));
    showAuxiliaryEditor(key, "Observer: " + Theme.getLabel(observer), card);
    selectAuxiliaryEditor(key);
  }

  @Override
  protected void disposeAuxiliaryEditor(Node node) {
    if (node instanceof DataflowSourceView source) source.close();
    if (node instanceof org.integratedmodelling.klab.ide.components.cards.ObserverCard card) {
      observerCards.values().removeIf(value -> value == card);
      card.close();
    }
    super.disposeAuxiliaryEditor(node);
  }

  public void setupAssetMenu(ContextMenu contextMenu, RuntimeAsset asset) {

    contextMenu.getItems().clear();

    var showDetails = new MenuItem("Open detailed view");
    showDetails.setOnAction(event -> showDetails(asset));

    contextMenu.getItems().add(showDetails);

    if (asset instanceof Observation observation) {
      if (observation.getObservable().is(SemanticType.AGENT)) {
        var audit = new MenuItem("Audit / edit observer geometry");
        audit.setOnAction(event -> openObserver(observation));
        contextMenu.getItems().add(audit);
      }
      if (observation.getObservable().is(SemanticType.QUALITY)) {
        var exportMenu = new MenuItem("Export to filesystem...");
        exportMenu.setOnAction(event -> exportToFilesystem(asset));
        contextMenu.getItems().add(exportMenu);
      } else if (observation.getObservable().is(SemanticType.SUBJECT)) {
        var setAsContext = new MenuItem("Set as context");
        setAsContext.setOnAction(event -> setAsContext(observation));
        contextMenu.getItems().add(setAsContext);
      }
    }
  }
}
