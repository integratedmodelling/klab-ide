package org.integratedmodelling.klab.ide;

import atlantafx.base.controls.ModalPane;
import atlantafx.base.theme.Styles;
import com.google.common.collect.EvictingQueue;
import com.google.common.collect.Queues;
import java.awt.*;
import java.io.File;
import java.net.URL;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.integratedmodelling.common.commandline.KlabCommandLine;
import org.integratedmodelling.common.configuration.CommonConfiguration;
import org.integratedmodelling.common.logging.Logging;
import org.integratedmodelling.common.services.client.engine.EngineImpl;
import org.integratedmodelling.common.services.client.scope.ClientContextScope;
import org.integratedmodelling.common.utils.Utils;
import org.integratedmodelling.klab.api.Klab;
import org.integratedmodelling.klab.api.authentication.ExternalAuthenticationCredentials;
import org.integratedmodelling.klab.api.cli.CLI;
import org.integratedmodelling.klab.api.configuration.Setting;
import org.integratedmodelling.klab.api.data.RepositoryState;
import org.integratedmodelling.klab.api.data.Version;
import org.integratedmodelling.klab.api.digitaltwin.DigitalTwin;
import org.integratedmodelling.klab.api.digitaltwin.Scheduler;
import org.integratedmodelling.klab.api.engine.Engine;
import org.integratedmodelling.klab.api.engine.distribution.Distribution;
import org.integratedmodelling.klab.api.engine.distribution.LocalInstance;
import org.integratedmodelling.klab.api.engine.distribution.Stack;
import org.integratedmodelling.klab.api.exceptions.KlabInternalErrorException;
import org.integratedmodelling.klab.api.identities.UserIdentity;
import org.integratedmodelling.klab.api.knowledge.Artifact;
import org.integratedmodelling.klab.api.knowledge.KlabAsset;
import org.integratedmodelling.klab.api.knowledge.SemanticType;
import org.integratedmodelling.klab.api.knowledge.observation.Observation;
import org.integratedmodelling.klab.api.knowledge.organization.ProjectStorage;
import org.integratedmodelling.klab.api.scope.ContextScope;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.*;
import org.integratedmodelling.klab.api.services.resources.ResourceSet;
import org.integratedmodelling.klab.api.services.resources.workflow.Workflow;
import org.integratedmodelling.klab.api.services.runtime.Message;
import org.integratedmodelling.klab.api.services.runtime.Notification;
import org.integratedmodelling.klab.api.view.*;
import org.integratedmodelling.klab.api.view.modeler.Modeler;
import org.integratedmodelling.klab.api.view.modeler.navigation.NavigableAsset;
import org.integratedmodelling.klab.api.view.modeler.navigation.NavigableContainer;
import org.integratedmodelling.klab.api.view.modeler.navigation.NavigableDocument;
import org.integratedmodelling.klab.api.view.modeler.views.RuntimeView;
import org.integratedmodelling.klab.api.view.modeler.views.ServicesView;
import org.integratedmodelling.klab.api.view.modeler.views.controllers.RuntimeViewController;
import org.integratedmodelling.klab.api.view.modeler.views.controllers.ServicesViewController;
import org.integratedmodelling.klab.api.view.modeler.visualization.Visualization;
import org.integratedmodelling.klab.ide.api.DigitalTwinReactor;
import org.integratedmodelling.klab.ide.api.DigitalTwinViewer;
import org.integratedmodelling.klab.ide.components.*;
import org.integratedmodelling.klab.ide.components.cards.AssetViewComponent;
import org.integratedmodelling.klab.ide.components.generic.IconLabel;
import org.integratedmodelling.klab.ide.notifications.NotificationCard;
import org.integratedmodelling.klab.ide.pages.BrowsablePage;
import org.integratedmodelling.klab.ide.pages.EditorPage;
import org.integratedmodelling.klab.ide.utils.NodeUtils;
import org.integratedmodelling.klab.modeler.ModelerImpl;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.bootstrapicons.BootstrapIcons;
import org.kordamp.ikonli.carbonicons.CarbonIcons;
import org.kordamp.ikonli.evaicons.Evaicons;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2MZ;
import org.kordamp.ikonli.materialdesign.MaterialDesign;

public class KlabIDEController implements UIView, ServicesView, RuntimeView, Modeler {

  private static Modeler modeler;

  private View currentView;
  private UserScope user;
  private boolean inspectorIsOn;
  private Set<View> neverSeen = EnumSet.of(View.RESOURCES, View.WORKSPACES, View.DIGITAL_TWINS);
  private static KlabIDEController _this;
  private final Map<String, IDEContextScope> contextMap = new ConcurrentHashMap<>();
  private Queue<DigitalTwinReactor> digitalTwinReactors = new ConcurrentLinkedQueue<>();
  private AtomicReference<Engine.Status> engineStatus = new AtomicReference<>();
  private Label infoLabel;
  private Label errorLabel;
  private Label warningLabel;
  private Label messageLabel;
  private Button toggleDigitalTwinButton;
  private AtomicInteger infoCount = new AtomicInteger(0);
  private AtomicInteger errorCount = new AtomicInteger(0);
  private AtomicInteger warningCount = new AtomicInteger(0);
  private PauseTransition currentPause;
  private IDEContextScope focalScope;
  private HBox digitalTwinBox;
  private Button digitalTwinButton;
  //  private Label digitalTwinLabel;
  private EditorPage<?, ?> currentEditorPage; // keep this to interact with the DT
  private Button dtResetButton;
  private Button dtSwitchButton;
  private MenuButton digitalTwinSwitcher;
  private IconLabel dbIcon;
  private IconLabel messIcon;
  private IconLabel langIcon;
  private final KlabCommandLine cli =
      new ModelerCommandLine(() -> focalScope == null ? modeler().engine().getOwner() : focalScope);
  private boolean knowledgeInitialized;
  private final AtomicBoolean localServiceActionRunning = new AtomicBoolean(false);
  private final AtomicBoolean certificateInstallationRunning = new AtomicBoolean();
  private CompletableFuture<Void> initializationFuture;

  private final ConceptHighlighting conceptHighlighting = new ConceptHighlighting(() -> modeler == null ? null : user());

  public ConceptHighlighting conceptHighlighting() {
    return conceptHighlighting;
  }

  private Map<KlabService, KlabService.ServiceStatus> serviceStatus = new ConcurrentHashMap<>() {};
  private final Map<KlabService, List<Consumer<KlabService.ServiceStatus>>> serviceStatusListeners =
      new ConcurrentHashMap<>();
  private ModalPane modalPane;
  private boolean modalEscHandlerInstalled;
  private boolean modalDismissible = true;
  private final List<Runnable> softwareStackStateListeners = new CopyOnWriteArrayList<>();
  private ScheduledExecutorService stackUpdateChecker;
  private volatile Stack.Tag pendingDistributionTag;
  private final AtomicBoolean distributionSwitchMonitorRunning = new AtomicBoolean(false);
  private final EventHandler<KeyEvent> escHandler =
      event -> {
        if (event.getCode() == KeyCode.ESCAPE && modalDismissible) {
          removeModalOverlay();
          event.consume();
        }
      };
  private WorkflowUIProvider workflowProvider;
  private long lastWorkflowProviderUpdate = 0;

  public CLI getCLI() {
    return cli;
  }

  public <T, A> void digitalTwinPanelShown(
      EditorPage<A, T> atEditorPage, DigitalTwinControlPanel digitalTwinControlPanel) {
    digitalTwinPanelStateChanged(atEditorPage);
    //    digitalTwinLabel.getSelectionModel().select(digitalTwinControlPanel.getScope());
  }

  public <T, A> void digitalTwinPanelHidden(
      EditorPage<A, T> atEditorPage, DigitalTwinControlPanel digitalTwinControlPanel) {
    digitalTwinPanelStateChanged(atEditorPage);
    //      digitalTwinLabel.setText(digitalTwinControlPanel.getScope().getName());
  }

  public void digitalTwinPanelStateChanged(EditorPage<?, ?> editorPage) {
    refreshDigitalTwinControls();
  }

  public void setFocalEditor(EditorPage<?, ?> editorPage, boolean visible) {
    if (visible) {
      Logging.INSTANCE.info("Setting focal editor to " + editorPage.getEditedAsset());
      if (isSelectedEditorInCurrentView(editorPage)) {
        this.currentEditorPage = editorPage;
      }
    } else {
      Logging.INSTANCE.info("Removing focal editor for " + editorPage.getEditedAsset());
      if (this.currentEditorPage == editorPage) {
        this.currentEditorPage = getSelectedEditorInCurrentView();
      }
    }
    refreshDigitalTwinControls();
  }

  public LocalInstance getInstance(KlabService service) {
    if (Utils.URLs.isLocalHost(service.getUrl())) {
      var instance = engine().getServiceInstance(service.status().getServiceType());
      if (instance != null && instance.getStatus() == LocalInstance.Status.RUNNING) {
        return instance;
      }
    }
    return null;
  }

  public WorkflowUIProvider getDefaultWorkflowProvider() {

    var delay = System.currentTimeMillis() - lastWorkflowProviderUpdate;
    if (this.workflowProvider == null || delay > 30000) {
      this.workflowProvider =
          new WorkflowUIProvider() {
            @Override
            public WorkflowEditor.StageEditor stageEditor(Workflow workflow,
                org.integratedmodelling.klab.api.services.resources.workflow.Flow flow,
                org.integratedmodelling.klab.api.services.resources.workflow.Flow.State state,
                Workflow.StateSchema schema, boolean readOnly, Runnable validationChanged) {
              var review = org.integratedmodelling.klab.ide.components.ReviewStageEditor.create(
                  workflow, flow, state, user().getService(ResourcesService.class).getUrl());
              if (review != null) return review;
              return ProposalStageEditor.create(workflow, flow, state, schema, readOnly, validationChanged);
            }

            @Override
            public List<Workflow> availableWorkflows(KlabAsset asset, UserScope scope) {
              var ret = scope.getService(ResourcesService.class).list(Workflow.class, scope);
              return org.integratedmodelling.klab.ide.components.WorkflowCatalog.latest(ret);
            }
          };
    }
    return this.workflowProvider;
  }

  /** The "circled" (current) view in the main area. */
  public enum View {
    NOTEBOOK,
    RESOURCES,
    WORKSPACES,
    DIGITAL_TWINS,
    APPLICATIONS,
    WORLDVIEW
  }

  @FXML BorderPane rootPane;
  @FXML VBox notificationArea;
  private javafx.scene.control.ScrollPane notificationScrollPane;
  @FXML Button homeButton;
  @FXML Button workspacesButton;
  @FXML Button digitalTwinsButton;
  @FXML Button downloadButton;
  @FXML Button startButton;
  @FXML Button reasonerButton;
  @FXML Button resourcesButton;
  @FXML Button resolverButton;
  @FXML Button runtimeButton;
  @FXML Button settingsButton;
  @FXML Button inspectorButton;
  @FXML Button profileButton;
  @FXML Button resourcesManagerButton;
  @FXML Button sessionsButton;
  @FXML Button worldviewButton;
  @FXML HBox statusBar;
  @FXML NotebookViewer notebook;
  @FXML Pane mainArea;
  @FXML Pane inspectorArea;
  @FXML ImageView logo;
  @FXML HBox otherServices;

  private Button toggleRightSideButton;
  private final AtomicBoolean notificationsVisible = new AtomicBoolean(false);
  private Queue<Notification> notifications;
  private ServicesViewController servicesController;
  private RuntimeViewController runtimeController;
  private final Map<View, Button> viewButtons = new HashMap<>();

  private WorkspaceView workspaceView;
  private ResourcesView resourcesView;
  private DigitalTwinView digitalTwinView;
  private InspectorView inspectorView;
  private Stage detachedInspectorStage;
  private boolean inspectorDocked = true;
  private AgentView applicationView;
  private OntologyView ontologyView;

  public KlabIDEController() {
    _this = this;
  }

  public void setFocalScope(IDEContextScope focalScope, boolean isLocal) {
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> setFocalScope(focalScope, isLocal));
      return;
    }
    var canonicalScope =
        focalScope == null
            ? null
            : contextMap.computeIfAbsent(focalScope.getId(), id -> focalScope);
    if (canonicalScope == null && this.focalScope != null) {
      digitalTwinView.deselectDigitalTwin(this.focalScope);
      synchronized (this.digitalTwinReactors) {
        for (var reactor : this.digitalTwinReactors) {
          reactor.unsetDigitalTwin(this.focalScope);
        }
      }
    }
    this.focalScope = canonicalScope;
    synchronized (this.digitalTwinReactors) {
      for (var reactor : this.digitalTwinReactors) {
        reactor.setDigitalTwin(canonicalScope, canonicalScope != null);
      }
    }
    updateDigitalTwinChoices();
  }

  private void updateDigitalTwinChoices() {

    Logging.INSTANCE.info(
        "Setting focal scope to "
            + (focalScope == null ? "No digital twin" : focalScope.getName()));

    Platform.runLater(
        () -> {
          var contexts = new ArrayList<>(contextMap.values());
          contexts.sort(Comparator.comparing(c -> (focalScope != null && c == focalScope) ? 0 : 1));
          this.digitalTwinSwitcher.getItems().clear();
          this.digitalTwinSwitcher
              .getItems()
              .addAll(
                  contexts.stream()
                      .filter(c -> c != focalScope)
                      .map(
                          c -> {
                            // TODO use icon colors to reflect DT ownership/service
                            var item =
                                new MenuItem(
                                    c.getName(),
                                    new IconLabel(
                                        Theme.DIGITAL_TWINS_ICON, 16, Theme.FOREGROUND_COLOR));
                            item.setOnAction(actionEvent -> setFocalScope(c, false));
                            return item;
                          })
                      .toList());

          digitalTwinSwitcher.setText(
              focalScope == null ? "No digital twin" : focalScope.getName());
          dtResetButton.setDisable(focalScope == null);
          dtSwitchButton.setDisable(focalScope == null);
          digitalTwinSwitcher.setTooltip(
              new Tooltip(focalScope == null ? "No digital twin" : focalScope.getName())); // TODO
          digitalTwinSwitcher.setStyle("fx-font-weight: bold; -fx-text-fill: -fx-accent-color;");
          if (focalScope != null) {
            digitalTwinView.showDigitalTwin(focalScope);
          }
          refreshDigitalTwinControls();
        });
  }

  private void refreshDigitalTwinControls() {
    if (digitalTwinButton == null || dtResetButton == null || dtSwitchButton == null) {
      return;
    }

    Runnable update =
        () -> {
          currentEditorPage = getSelectedEditorInCurrentView();
          var panelReady =
              currentEditorPage != null && currentEditorPage.hasDigitalTwinControlPanel();
          var panelShown = panelReady && currentEditorPage.isDigitalTwinControlPanelShown();
          var hasFocalScope = focalScope != null;

          digitalTwinButton.setDisable(!hasFocalScope || !panelReady);
          digitalTwinButton.setGraphic(
              new IconLabel(
                  panelShown
                      ? FontAwesomeSolid.ARROW_CIRCLE_DOWN
                      : FontAwesomeSolid.ARROW_CIRCLE_UP,
                  14,
                  "-color-success-fg"));
          digitalTwinButton.setTooltip(
              new Tooltip(
                  panelShown
                      ? "Hide Digital Twin Control Panel"
                      : "Show Digital Twin Control Panel"));

          dtResetButton.setDisable(!hasFocalScope);
          dtResetButton.setGraphic(
              new IconLabel(FontAwesomeSolid.TIMES_CIRCLE, 14, "-color-danger-fg"));
          dtSwitchButton.setDisable(!hasFocalScope);
        };

    if (Platform.isFxApplicationThread()) {
      update.run();
    } else {
      Platform.runLater(update);
    }
  }

  private EditorPage<?, ?> getSelectedEditorInCurrentView() {
    var currentUI = getViewNode(currentView);
    return currentUI instanceof BrowsablePage<?, ?> browsablePage
        ? browsablePage.getSelectedEditor()
        : null;
  }

  private boolean isSelectedEditorInCurrentView(EditorPage<?, ?> editorPage) {
    return editorPage != null && editorPage == getSelectedEditorInCurrentView();
  }

  private Node getViewNode(View view) {
    if (view == null) {
      return null;
    }
    return switch (view) {
      case NOTEBOOK -> notebook;
      case RESOURCES -> resourcesView;
      case DIGITAL_TWINS -> digitalTwinView;
      case WORKSPACES -> workspaceView;
      case APPLICATIONS -> applicationView;
      case WORLDVIEW -> ontologyView;
    };
  }

  public IDEContextScope getFocalScope() {
    return focalScope;
  }

  /**
   * These are the persistent reactor views, such as editors. They remove themselves and manage
   * their sub-viewers directly through IDEContextScope.
   *
   * @param reactor
   */
  public void registerDigitalTwinReactor(DigitalTwinReactor reactor) {
    this.digitalTwinReactors.add(reactor);
  }

  /**
   * These are the persistent reactor views, such as editors. They remove themselves and manage
   * their sub-viewers directly through IDEContextScope.
   *
   * @param reactor
   */
  public void unregisterDigitalTwinReactor(DigitalTwinReactor reactor) {
    this.digitalTwinReactors.remove(reactor);
  }

  /**
   * The language server instance. I/O will be bound to the editor's for LSP support.
   *
   * @return
   */
  public LocalInstance getLanguageServer() {
    return engine().getServiceInstance(KlabService.Type.LANGUAGE_SERVER);
  }

  /**
   * Request a scope peer, creating one if needed. This is called by {@link DigitalTwinViewer}s,
   * which pass themselves to get registered for event propagation.
   *
   * @param scope
   * @param viewer
   * @return
   */
  public synchronized IDEContextScope requireDigitalTwinPeer(
      ContextScope scope, DigitalTwinViewer viewer) {
    if (scope == null) {
      return null;
    }
    if (scope.isEmpty() || scope.getId() == null || scope.getId().isBlank()) {
      throw new IllegalArgumentException("Cannot create an IDE peer for an uninitialized digital twin");
    }
    IDEContextScope ret = null;
    if (scope instanceof IDEContextScope ideContextScope) {
      // Keep one UI event boundary per digital-twin id. An IDE scope can arrive here from a
      // drag/drop path or from an already-open editor before it has been entered in contextMap.
      ret = contextMap.computeIfAbsent(scope.getId(), id -> ideContextScope);
    } else if (scope instanceof ClientContextScope clientContextScope) {
      ret =
          contextMap.computeIfAbsent(scope.getId(), id -> new IDEContextScope(clientContextScope));
    } else {
      throw new IllegalArgumentException("Only ClientContextScope is supported.");
    }
    if (viewer != null) {
      ret.addViewer(viewer);
    }
    return ret;
  }

  /** Explicit and on-demand creation share modeler bookkeeping and focal-scope activation. */
  public ContextScope createDigitalTwin(DigitalTwin.Configuration configuration, RuntimeService runtime) {
    var context = ((ModelerImpl) modeler).openNewContext(configuration, runtime, false);
    var peer = requireDigitalTwinPeer(context, null);
    setFocalScope(peer, Utils.URLs.isLocalHost(context.getUrl()));
    return peer;
  }

  public IDEContextScope getDigitalTwinPeer(String id) {
    return contextMap.get(id);
  }

  public void setDigitalTwinPeer(String id, IDEContextScope peer) {
    contextMap.put(id, peer);
  }

  public void removeDigitalTwinPeer(String id) {
    contextMap.remove(id);
  }

  public static KlabIDEController instance() {
    return _this;
  }

  private static Modeler modeler() {
    return modeler;
  }

  /**
   * Return whatever scope we have available, more specific first, or null.
   *
   * @return
   */
  public static UserScope scope() {
    if (_this != null) {
      return _this.getFocalScope() == null ? _this.user() : _this.getFocalScope();
    }
    return null;
  }

  private void createModeler() {

    modeler = new ModelerImpl(this) {
      @Override
      public void dispatch(UIReactor sender, UIEvent event, Object... payload) {
        // The Resources navigator filters out worldview events and unopened workspaces.
        if (event == UIEvent.WorkspaceModified && payload.length > 0
            && payload[0] instanceof ResourceSet changes) {
          conceptHighlighting.workspaceChanged(changes);
        }
        super.dispatch(sender, event, payload);
      }
    };

    this.servicesController = modeler.viewController(ServicesViewController.class);
    this.runtimeController = modeler.viewController(RuntimeViewController.class);

    this.servicesController.registerView(this);
    this.runtimeController.registerView(this);

    digitalTwinView = new DigitalTwinView();
    workspaceView = new WorkspaceView();
    resourcesView = new ResourcesView();
    inspectorView = new InspectorView();
    inspectorView.setDockingActions(this::undockInspector, this::dockInspector);
    applicationView = new AgentView();
    ontologyView = new OntologyView();

    Logging.INSTANCE.info("Modeler initialized");
  }

  /**
   * Boot and authenticate away from the JavaFX application thread. The returned future completes
   * only after the JavaFX-side startup state has also been installed.
   */
  public synchronized CompletableFuture<Void> startInitialization(DownloadMonitor startupProgress) {
    Objects.requireNonNull(startupProgress, "startupProgress");
    if (initializationFuture == null) {
      createModeler();
      initializationFuture =
          StartupInitialization.run(
                  () -> {
                    modeler.boot();
                    var authenticatedUser = modeler.authenticate();
                    var notificationCapacity =
                        modeler
                            .engine()
                            .getSettings()
                            .get(Setting.NOTIFICATIONS_CACHED, Integer.class);
                    return new StartupState(
                        authenticatedUser,
                        notificationCapacity,
                        startupStackSynchronizationTarget());
                  })
              .thenComposeAsync(
                  startupState -> completeInitialization(startupState, startupProgress),
                  Platform::runLater);
    }
    return initializationFuture;
  }

  private CompletableFuture<Void> completeInitialization(
      StartupState startupState, DownloadMonitor startupProgress) {
    this.user = startupState.user();

    // Must be explicit because the callback is not used before boot.
    notifyUser(this.user.getUser());
    notifications =
        Queues.synchronizedQueue(EvictingQueue.create(startupState.notificationCapacity()));

    if (startupState.synchronizationTarget() == null) {
      initializeSoftwareStack();
      scheduleSoftwareStackUpdateChecks();
      return CompletableFuture.completedFuture(null);
    }

    var target = startupState.synchronizationTarget();
    startupProgress.setManaged(true);
    startupProgress.setVisible(true);
    startupProgress.prepare("Preparing automatic software stack update");

    return StartupInitialization.run(
            () -> {
              synchronizeStartupStack(target, startupProgress);
              return null;
            })
        .thenRunAsync(
            () -> {
              startupProgress.setVisible(false);
              startupProgress.setManaged(false);
              initializeSoftwareStack();
              scheduleSoftwareStackUpdateChecks();
            },
            Platform::runLater);
  }

  private Stack.Tag startupStackSynchronizationTarget() {
    var settings = engine().getSettings();
    var enabled =
        Boolean.TRUE.equals(settings.get(Setting.SYNCHRONIZE_STACK_ON_STARTUP, Boolean.class));
    var stack = engine().getSoftwareStack();
    if (!enabled || stack == null) {
      return null;
    }
    try {
      // Authentication may take long enough for the network catalog to change. Base the decision
      // on a fresh catalog, while startup is still running away from the JavaFX thread.
      stack.refresh();
      var current = stack.resolve(engine().getDistributionTag());
      if (!StartupInitialization.isNetworkSynchronizationCandidate(enabled, current)) {
        return null;
      }
      return StartupInitialization.hasAvailableUpdate(stack.status(current)) ? current : null;
    } catch (Throwable throwable) {
      Logging.INSTANCE.warn("Unable to check for software stack updates during startup", throwable);
      return null;
    }
  }

  private void synchronizeStartupStack(Stack.Tag target, DownloadMonitor startupProgress) {
    try {
      var synchronizedSuccessfully =
          engine().getSoftwareStack().synchronize(target, startupProgress.synchronization());
      if (synchronizedSuccessfully) {
        startupProgress.complete("Software stack update completed");
        handleNotification(
            Notification.info(
                "Software stack updated automatically", Notification.Outcome.Success));
      } else {
        startupProgress.fail("Software stack update failed");
        handleNotification(
            Notification.warning(
                "Automatic software stack update failed", Notification.Outcome.Failure));
      }
    } catch (Throwable throwable) {
      Logging.INSTANCE.error("Automatic software stack update failed", throwable);
      startupProgress.fail(
          "Software stack update failed"
              + (throwable.getMessage() == null ? "" : ": " + throwable.getMessage()));
      handleNotification(
          Notification.warning(
              "Automatic software stack update failed", Notification.Outcome.Failure));
    }
  }

  private record StartupState(
      UserScope user, int notificationCapacity, Stack.Tag synchronizationTarget) {}

  public <T extends BrowsablePage<?, ?>> T getView(View view, Class<T> cls) {
    return (T)
        switch (view) {
          case NOTEBOOK -> notebook;
          case RESOURCES -> resourcesView;
          case DIGITAL_TWINS -> digitalTwinView;
          case WORKSPACES -> workspaceView;
          case APPLICATIONS -> applicationView;
          case WORLDVIEW -> ontologyView;
          default -> throw new IllegalStateException("Unexpected value: " + view);
        };
  }

  @Override
  public void alert(Notification notification) {
    var alert =
        new Alert(
            switch (notification.getLevel()) {
              case Debug, Info -> Alert.AlertType.INFORMATION;
              case Notification.Level.Warning -> Alert.AlertType.WARNING;
              case Error, SystemError -> Alert.AlertType.ERROR;
            });
    alert.setTitle("Notification");
    alert.setHeaderText("Alert");
    alert.setContentText(notification.getMessage());
    alert.initOwner(KlabIDEApplication.scene().getWindow());
    alert.initStyle(StageStyle.DECORATED);
    alert.showAndWait();
  }

  @Override
  public boolean confirm(Notification notification) {
    return false;
  }

  @Override
  public void log(Notification notification) {}

  @Override
  public void cleanWorkspace() {}

  @Override
  public ResourceSet processAlerts(ResourceSet resourceSet) {
    for (var notification : resourceSet.getNotifications()) {
      handleNotification(notification);
    }
    return resourceSet;
  }

  public void selectView(View view) {
    this.currentView = view;
    if (view == View.WORLDVIEW && ontologyView != null) ontologyView.show();
    for (var v : viewButtons.keySet()) {
      var button = viewButtons.get(v);
      if (v == view) {
        button.getStyleClass().removeAll(Styles.FLAT);
        button.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.BUTTON_OUTLINED);
      } else {
        button.getStyleClass().removeAll(Styles.BUTTON_OUTLINED);
        button.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
      }
    }

    var ui = getViewNode(view);

    currentEditorPage = getSelectedEditorInCurrentView();
    refreshDigitalTwinControls();

    // switch the main area to the requested view.
    Platform.runLater(
        () -> {
          // Reselecting the attached view must not detach its editors and restart their work.
          if (!mainArea.getChildren().contains(ui)) {
            mainArea.getChildren().removeIf(child -> child != modalPane);
            mainArea.getChildren().add(0, ui);
          }
          if (modalPane != null) {
            ensureModalPaneAttached();
          }
          currentEditorPage = getSelectedEditorInCurrentView();
          refreshDigitalTwinControls();
          // If it's a browser and it's empty with no tabs open, open the browser
          if (ui instanceof BrowsablePage<?, ?> browsablePage && browsablePage.isEmpty()) {
            // FIXME not working - the browser won't show in every view but the UI will hang.
            //            browsablePage.showBrowser();
          }
        });
  }

  /** Open a standalone k.Actors file in the Sessions page from another IDE action. */
  public void openBehaviorFile(Path file) {
    if (file == null || applicationView == null) return;
    Platform.runLater(
        () -> {
          selectView(View.APPLICATIONS);
          applicationView.openFile(file);
        });
  }

  /** Convenience overload for JavaFX and legacy callers that work with {@link File}. */
  public void openBehaviorFile(File file) {
    if (file != null) openBehaviorFile(file.toPath());
  }

  /** Reconcile an open local mirror with a changed project behavior. */
  public void synchronizeManagedBehavior(
      ResourcesService service,
      org.integratedmodelling.klab.api.lang.kactors.KActorsBehavior behavior) {
    if (applicationView != null) {
      applicationView.synchronizeManagedBehavior(service, behavior);
    }
  }

  public View selectedView() {
    return this.currentView;
  }

  /**
   * Shows NotebookView before creating a rail-triggered card, so its initial focus has a viewport.
   */
  private void showNotebookComponent(AssetViewComponent.Type type) {
    selectView(View.NOTEBOOK);
    Platform.runLater(() -> notebook.toggle(type));
  }

  @FXML
  protected void initialize() {

    // this is needed to manage the software stack API
    Klab.INSTANCE.setConfiguration(new CommonConfiguration());

    homeButton.setGraphic(new IconLabel(Material2AL.HOME, 24, "-color-fg-default"));
    workspacesButton.setGraphic(new IconLabel(Theme.WORKSPACES_ICON, 24, "-color-fg-muted"));
    resourcesManagerButton.setGraphic(new IconLabel(Theme.RESOURCES_ICON, 24, "-color-fg-muted"));
    digitalTwinsButton.setGraphic(new IconLabel(Theme.DIGITAL_TWINS_ICON, 24, "-color-fg-muted"));
    sessionsButton.setGraphic(new IconLabel(Theme.APPLICATION_VIEW_ICON, 24, "-color-fg-muted"));
    worldviewButton.setGraphic(new IconLabel(Theme.WORLDVIEW_ICON, 24, "-color-fg-muted"));
    downloadButton.setGraphic(new IconLabel(Material2AL.GET_APP, 16, "-color-fg-muted"));
    startButton.setGraphic(new IconLabel(BootstrapIcons.POWER, 16, "-color-fg-muted"));
    reasonerButton.setGraphic(new IconLabel(Theme.LOCAL_SERVICE_ICON, 16, "-color-fg-muted"));
    resourcesButton.setGraphic(new IconLabel(Theme.LOCAL_SERVICE_ICON, 16, "-color-fg-muted"));
    resolverButton.setGraphic(new IconLabel(Theme.LOCAL_SERVICE_ICON, 16, "-color-fg-muted"));
    runtimeButton.setGraphic(new IconLabel(Theme.LOCAL_SERVICE_ICON, 16, "-color-fg-muted"));
    settingsButton.setGraphic(new IconLabel(FontAwesomeSolid.COG, 24, "-color-fg-default"));
    inspectorButton.setGraphic(new IconLabel(Theme.INSPECTOR_ICON, 24, "-color-fg-default"));
    updateInspectorButton();
    profileButton.setGraphic(new IconLabel(FontAwesomeSolid.USER_CIRCLE, 32, "-color-fg-muted"));

    viewButtons.put(View.NOTEBOOK, homeButton);
    viewButtons.put(View.DIGITAL_TWINS, digitalTwinsButton);
    viewButtons.put(View.RESOURCES, resourcesManagerButton);
    viewButtons.put(View.APPLICATIONS, sessionsButton);
    viewButtons.put(View.WORKSPACES, workspacesButton);
    viewButtons.put(View.WORLDVIEW, worldviewButton);

    notificationArea = new VBox(8);
    notificationArea.setPadding(new Insets(8));
    notificationArea.setFillWidth(true);
    notificationArea.setMinWidth(0);
    notificationArea.setPrefWidth(280);
    BorderPane.setMargin(notificationArea, new Insets(0));
    notificationArea.setStyle("-fx-background-color: -color-neutral-muted;");

    notificationScrollPane = new javafx.scene.control.ScrollPane(notificationArea);
    notificationScrollPane.setFitToWidth(true);
    notificationScrollPane.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
    notificationScrollPane.setVbarPolicy(
        javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
    notificationScrollPane.setPannable(true);
    // The drawer scrolls within the window; its contents must not set the window's height.
    notificationScrollPane.setMinHeight(0);
    notificationScrollPane.setPrefHeight(0);
    notificationScrollPane.setMinWidth(280);
    notificationScrollPane.setPrefWidth(280);
    notificationScrollPane.setMaxWidth(280);
    notificationScrollPane.getStyleClass().add("notification-drawer");

    inspectorButton.setOnMouseClicked(
        event -> {
          toggleInspector();
        });

    startButton.setOnMouseClicked(mouseEvent -> handleStartButtonPress());

    downloadButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.Distribution);
        });
    logo.setOnMouseClicked(
        mouseEvent -> {
          notebook.toggle(AssetViewComponent.Type.About);
          //          selectView(View.NOTEBOOK);
        });
    profileButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.UserInfo);
        });
    settingsButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.Settings);
        });
    reasonerButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.ReasonerService);
        });
    resourcesButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.ResourcesService);
        });
    resolverButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.ResolverService);
        });
    runtimeButton.setOnMouseClicked(
        mouseEvent -> {
          showNotebookComponent(AssetViewComponent.Type.RuntimeService);
        });

    for (var key : viewButtons.keySet()) {
      viewButtons.get(key).setOnMouseClicked(mouseEvent -> selectView(key));
    }

    setStatusBar();
    ensureModalPaneAttached();

    this.dbIcon = new IconLabel(MaterialDesign.MDI_DATABASE, 11, "-color-fg-muted");
    this.langIcon = new IconLabel(CarbonIcons.LANGUAGE, 11, "-color-fg-muted");
    this.messIcon = new IconLabel(Evaicons.MESSAGE_SQUARE_OUTLINE, 11, "-color-fg-muted");
  }

  private void setStatusBar() {

    toggleRightSideButton = new Button();
    toggleRightSideButton.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
    toggleRightSideButton.setOnAction(e -> toggleNotificationPanel());
    toggleRightSideButton.setGraphic(
        new IconLabel(Material2MZ.NAVIGATE_BEFORE, 24, "-color-fg-default"));

    // This will contain the current DT name and statistics
    digitalTwinBox = new HBox(0);
    digitalTwinBox.setAlignment(Pos.CENTER_LEFT);
    this.digitalTwinSwitcher = new MenuButton();
    this.digitalTwinSwitcher.getStyleClass().addAll(Styles.FLAT);
    digitalTwinSwitcher.setPrefWidth(205);

    digitalTwinButton = new Button();
    digitalTwinButton.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
    digitalTwinButton.setTooltip(new Tooltip("Show Digital Twin Control Panel"));
    digitalTwinButton.setDisable(true);
    digitalTwinButton.setGraphic(
        new IconLabel(FontAwesomeSolid.ARROW_CIRCLE_UP, 14, "-color-success-fg"));
    digitalTwinButton.setOnAction(e -> toggleDigitalTwinControlPanel());

    dtResetButton = new Button();
    dtResetButton.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
    dtResetButton.setTooltip(new Tooltip("Show Digital Twin Control Panel"));
    dtResetButton.setDisable(true);
    dtResetButton.setGraphic(new IconLabel(FontAwesomeSolid.TIMES_CIRCLE, 14, "-color-danger-fg"));
    dtResetButton.setOnAction(e -> resetCurrentDigitalTwin());

    dtSwitchButton = new Button();
    dtSwitchButton.getStyleClass().addAll(Styles.BUTTON_CIRCLE, Styles.FLAT);
    dtSwitchButton.setTooltip(new Tooltip("Show Digital Twin Control Panel"));
    dtSwitchButton.setDisable(true);
    dtSwitchButton.setGraphic(new IconLabel(Theme.DIGITAL_TWINS_ICON, 16, "-color-fg-muted"));
    dtSwitchButton.setOnAction(
        e -> {
          if (getFocalScope() != null) {
            KlabIDEController.instance()
                .getView(KlabIDEController.View.DIGITAL_TWINS, DigitalTwinView.class)
                .showDigitalTwin(getFocalScope());
            KlabIDEController.instance().selectView(KlabIDEController.View.DIGITAL_TWINS);
          }
        });

    digitalTwinBox
        .getChildren()
        .addAll(
            new Separator(Orientation.VERTICAL),
            dtSwitchButton,
            digitalTwinSwitcher,
            digitalTwinButton,
            dtResetButton,
            new Separator(Orientation.VERTICAL));

    this.infoLabel =
        new Label(null, new IconLabel(Material2AL.FIBER_MANUAL_RECORD, 16, "-color-accent-fg"));
    this.errorLabel =
        new Label(null, new IconLabel(Material2AL.FIBER_MANUAL_RECORD, 16, "-color-danger-fg"));
    this.warningLabel =
        new Label(null, new IconLabel(Material2AL.FIBER_MANUAL_RECORD, 16, "-color-warning-fg"));
    this.messageLabel = new Label();
    messageLabel.setMinWidth(0);
    messageLabel.setMaxWidth(Double.MAX_VALUE);
    messageLabel.setGraphicTextGap(8);
    messageLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
    HBox.setHgrow(messageLabel, Priority.ALWAYS);
    this.warningLabel.setTooltip(new Tooltip("No unread warnings."));
    this.errorLabel.setTooltip(new Tooltip("No unread errors."));
    this.infoLabel.setTooltip(new Tooltip("No unread notifications."));

    var spacer = new Region();
    if (rootPane != null && rootPane.getLeft() instanceof Region leftRail) {
      spacer.minWidthProperty().bind(leftRail.widthProperty());
      spacer.prefWidthProperty().bind(leftRail.widthProperty());
      spacer.maxWidthProperty().bind(leftRail.widthProperty());
    }

    statusBar
        .getChildren()
        .addAll(
            spacer,
            messageLabel,
            digitalTwinBox,
            infoLabel,
            warningLabel,
            errorLabel,
            toggleRightSideButton);
  }

  private void resetCurrentDigitalTwin() {
    setFocalScope(null, false);
    if (currentEditorPage instanceof DigitalTwinEditor editor) {
      editor.close();
      currentEditorPage = null;
    }
  }

  public void showInModalOverlay(Node node) {
    showInModalOverlay(node, true);
  }

  public void showInModalOverlay(Node node, boolean dismissible) {

    Platform.runLater(
        () -> {
          modalDismissible = dismissible;
          ensureModalPaneAttached();
          if (!modalEscHandlerInstalled && mainArea.getScene() != null) {
            mainArea.getScene().addEventFilter(KeyEvent.KEY_PRESSED, escHandler);
            modalEscHandlerInstalled = true;
          }

          mainArea.applyCss();
          modalPane.applyCss();
          mainArea.layout();
          modalPane.layout();
          modalPane.show(node);
          modalPane.toFront();
          modalPane.requestFocus();
        });
  }

  private void ensureModalPaneAttached() {
    if (modalPane == null) {
      modalPane = new ModalPane();
      modalPane.setAlignment(Pos.CENTER);
      modalPane.setPickOnBounds(true);
      modalPane.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
      modalPane.prefWidthProperty().bind(mainArea.widthProperty());
      modalPane.prefHeightProperty().bind(mainArea.heightProperty());
      if (mainArea instanceof StackPane) {
        StackPane.setAlignment(modalPane, Pos.CENTER);
      }
    }
    if (!mainArea.getChildren().contains(modalPane)) {
      mainArea.getChildren().add(modalPane);
    }
    modalPane.toFront();
  }

  public void removeModalOverlay() {
    Platform.runLater(
        () -> {
          if (modalPane != null) {
            if (modalEscHandlerInstalled && mainArea.getScene() != null) {
              mainArea.getScene().removeEventFilter(KeyEvent.KEY_PRESSED, escHandler);
            }
            modalEscHandlerInstalled = false;
            modalPane.hide();
            modalDismissible = true;
          }
        });
  }

  private void toggleDigitalTwinControlPanel() {
    currentEditorPage = getSelectedEditorInCurrentView();
    if (currentEditorPage != null) {
      currentEditorPage.toggleDigitalTwinControlPanel();
    }
    refreshDigitalTwinControls();
  }

  private void handleStartButtonPress() {

    var condition =
        engineStatus.get() == null
            ? Engine.Status.EngineCondition.INOPERATIVE
            : engineStatus.get().getCondition();

    if (certificateInstallationRunning.get()
        || condition == Engine.Status.EngineCondition.TRANSITIONING
        || !localServiceActionRunning.compareAndSet(false, true)) {
      Toolkit.getDefaultToolkit().beep();
      return;
    }

    setButton(
        startButton,
        BootstrapIcons.CLOCK,
        16,
        "-color-warning-fg",
        "Local services are starting or stopping. Wait until status changes.");
    setStartButtonDisabled(true);
    notifySoftwareStackStateListeners();

    Thread.ofVirtual()
        .name("klab-local-services-action")
        .start(
            () -> {
              try {
                switch (condition) {
                  case INOPERATIVE, ACTIVE_REMOTE_ONLY ->
                      KlabIDEController.modeler().engine().startLocalServices();
                  case ACTIVE_LOCAL_ONLY, ACTIVE_LOCAL_AND_REMOTE ->
                      KlabIDEController.modeler().engine().stopLocalServices();
                  case TRANSITIONING -> {
                    // Already handled before starting the worker.
                  }
                }
              } catch (Throwable throwable) {
                Logging.INSTANCE.error(throwable);
              } finally {
                var currentStatus = engineStatus.get();
                if (currentStatus == null
                    || currentStatus.getCondition()
                        != Engine.Status.EngineCondition.TRANSITIONING) {
                  localServiceActionRunning.set(false);
                }
                if (currentStatus != null) {
                  engineStatusChanged(currentStatus);
                } else {
                  setStartButtonDisabled(false);
                }
              }
            });
  }

  private void setStartButtonDisabled(boolean disabled) {
    Platform.runLater(() -> startButton.setDisable(disabled || certificateInstallationRunning.get()));
  }

  public boolean handleNotification(Notification notification) {
    var ret = false;
    if (notification.getLevel().severity > 2) {
      ret = true;
    }

    notifications.add(notification);

    Platform.runLater(
        () -> {
          if (notificationsVisible.get()) {
            // add component on top
            redrawNotificationBox();
          } else {
            // notify unread status
            switch (notification.getLevel()) {
              case Debug, Info -> {
                infoLabel.setGraphic(
                    new IconLabel(Material2MZ.NOTIFICATIONS_ACTIVE, 16, "-color-accent-fg"));
                infoLabel.setTooltip(new Tooltip("There are new notifications."));
              }
              case Warning -> {
                warningLabel.setGraphic(
                    new IconLabel(Material2MZ.NOTIFICATIONS_ACTIVE, 16, "-color-warning-fg"));
                warningLabel.setTooltip(new Tooltip("There are new warnings."));
              }
              case Error, SystemError -> {
                errorLabel.setGraphic(
                    new IconLabel(Material2MZ.NOTIFICATIONS_ACTIVE, 16, "-color-danger-fg"));
                errorLabel.setTooltip(new Tooltip("There are new errors."));
              }
            }
          }

          if (currentPause != null) {
            currentPause.stop();
          }
          messageLabel.setText(notification.getMessage());
          messageLabel.setGraphic(
              switch (notification.getLevel()) {
                case Debug, Info ->
                    new IconLabel(
                        Notification.Outcome.Success == notification.getOutcome()
                            ? Material2AL.CHECK_CIRCLE
                            : Material2AL.INFO,
                        16,
                        Notification.Outcome.Success == notification.getOutcome()
                            ? "-color-success-fg"
                            : "-color-accent-fg");
                case Warning -> new IconLabel(Material2MZ.WARNING, 16, "-color-warning-fg");
                case Error, SystemError -> new IconLabel(Material2AL.ERROR, 16, "-color-danger-fg");
              });
          currentPause = new PauseTransition(Duration.seconds(5));
          currentPause.setOnFinished(
              event -> {
                messageLabel.setText("");
                messageLabel.setGraphic(null);
              });
          currentPause.play();
        });
    return ret;
  }

  private void redrawNotificationBox() {
    Platform.runLater(
        () -> {

          // reset icons to "all read"
          infoLabel.setGraphic(
              new IconLabel(Material2AL.FIBER_MANUAL_RECORD, 16, "-color-accent-fg"));
          warningLabel.setGraphic(
              new IconLabel(Material2AL.FIBER_MANUAL_RECORD, 16, "-color-warning-fg"));
          errorLabel.setGraphic(
              new IconLabel(Material2AL.FIBER_MANUAL_RECORD, 16, "-color-danger-fg"));
          infoLabel.setTooltip(new Tooltip("No unread notifications."));
          warningLabel.setTooltip(new Tooltip("No unread warnings."));
          errorLabel.setTooltip(new Tooltip("No unread errors."));

          notificationArea.getChildren().clear();

          var notificationOrder = new ArrayList<>(notifications);
          Collections.reverse(notificationOrder);
          for (var notification : notificationOrder) {
            notificationArea.getChildren().add(makeNotificationPanel(notification));
          }
        });
  }

  private Node makeNotificationPanel(Notification notification) {
    var date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(ZonedDateTime.now());
    var icon = new org.kordamp.ikonli.javafx.FontIcon(switch (notification.getLevel()) {
      case Debug, Info -> Notification.Outcome.Success == notification.getOutcome()
          ? Material2AL.CHECK_CIRCLE : Material2AL.INFO;
      case Warning -> Material2MZ.WARNING;
      case Error, SystemError -> Material2AL.ERROR;
    });
    icon.setIconSize(14);
    icon.setStyle("-fx-icon-color: " + switch (notification.getLevel()) {
      case Debug, Info -> Notification.Outcome.Success == notification.getOutcome()
          ? "-color-success-fg" : "-color-accent-fg";
      case Warning -> "-color-warning-fg";
      case Error, SystemError -> "-color-danger-fg";
    } + ";");
    var ret =
        new NotificationCard(
            switch (notification.getLevel()) {
                  case Debug, Info -> "Information";
                  case Warning -> "Warning";
                  case Error, SystemError -> "Error";
                }
                + " "
                + date,
            notification.getMessage(),
            icon);
    ret.getStyleClass()
        .addAll(
            switch (notification.getLevel()) {
              case Debug, Info ->
                  List.of(
                      Notification.Outcome.Success == notification.getOutcome()
                          ? Styles.SUCCESS
                          : Styles.ACCENT);
              case Warning -> List.of(Styles.WARNING);
              case Error, SystemError -> List.of(Styles.DANGER);
            });

    ret.setOnCloseAction(
        () -> {
          notifications.remove(notification);
          if (notifications.isEmpty()) {
            toggleNotificationPanel();
          } else {
            redrawNotificationBox();
          }
        });

    return ret;
  }

  /**
   * Receive a set of notifications and handle them through the UI; return true if any of them was
   * an error.
   *
   * @param notifications
   * @return
   */
  public boolean handleNotifications(List<Notification> notifications) {

    int errorCount = 0;
    for (var notification : notifications) {
      if (handleNotification(notification)) {
        errorCount++;
      }
    }
    return errorCount > 0;
  }

  private void toggleInspector() {
    if (inspectorIsOn) {
      hideInspector();
    } else {
      showInspector();
    }
  }

  public InspectorView showInspector() {
    Platform.runLater(
        () -> {
          if (inspectorDocked
              && engine() != null
              && Boolean.TRUE.equals(
                  engine().getSettings().get(Setting.UNDOCK_INSPECTOR, Boolean.class))) {
            inspectorDocked = false;
          }
          if (inspectorDocked) {
            inspectorView.setDocked(true);
            inspectorArea.getChildren().setAll(inspectorView);
            NodeUtils.toggleVisibility(inspectorArea, true);
          } else {
            inspectorView.setDocked(false);
            ensureDetachedInspectorStage();
            detachedInspectorStage.show();
            detachedInspectorStage.toFront();
            NodeUtils.toggleVisibility(inspectorArea, false);
          }
          inspectorIsOn = true;
          KlabIDEApplication.instance().setInspectorShown(true);
          updateInspectorButton();
        });
    return inspectorView;
  }

  public void hideInspector() {
    Platform.runLater(
        () -> {
          if (inspectorDocked) {
            inspectorArea.getChildren().clear();
            NodeUtils.toggleVisibility(inspectorArea, false);
          } else if (detachedInspectorStage != null) {
            detachedInspectorStage.hide();
          }
          inspectorIsOn = false;
          KlabIDEApplication.instance().setInspectorShown(false);
          updateInspectorButton();
        });
  }

  public void undockInspector() {
    Platform.runLater(
        () -> {
          if (!inspectorDocked) {
            showInspector();
            return;
          }
          inspectorDocked = false;
          inspectorView.setDocked(false);
          inspectorArea.getChildren().remove(inspectorView);
          NodeUtils.toggleVisibility(inspectorArea, false);
          ensureDetachedInspectorStage();
          detachedInspectorStage.show();
          detachedInspectorStage.toFront();
          inspectorIsOn = true;
          KlabIDEApplication.instance().setInspectorShown(true);
          updateInspectorButton();
        });
  }

  public void dockInspector() {
    Platform.runLater(
        () -> {
          boolean shouldShow =
              inspectorIsOn
                  || (detachedInspectorStage != null && detachedInspectorStage.isShowing());
          if (detachedInspectorStage != null) {
            if (detachedInspectorStage.getScene() != null
                && detachedInspectorStage.getScene().getRoot() instanceof Pane pane) {
              pane.getChildren().remove(inspectorView);
            }
            detachedInspectorStage.hide();
          }
          inspectorDocked = true;
          inspectorView.setDocked(true);
          if (shouldShow) {
            inspectorArea.getChildren().setAll(inspectorView);
            NodeUtils.toggleVisibility(inspectorArea, true);
            inspectorIsOn = true;
          } else {
            inspectorArea.getChildren().clear();
            NodeUtils.toggleVisibility(inspectorArea, false);
            inspectorIsOn = false;
          }
          KlabIDEApplication.instance().setInspectorShown(inspectorIsOn);
          updateInspectorButton();
        });
  }

  private void ensureDetachedInspectorStage() {
    if (detachedInspectorStage == null) {
      StackPane root = new StackPane();
      root.getStyleClass().add("inspector-window-root");
      Scene scene = new Scene(root, 1280, 910);
      if (KlabIDEApplication.scene() != null) {
        scene.getStylesheets().setAll(KlabIDEApplication.scene().getStylesheets());
      }
      detachedInspectorStage = new Stage(StageStyle.DECORATED);
      detachedInspectorStage.setTitle("k.LAB Inspector");
      // Keep the inspector independent of the primary stage. An owned JavaFX window is
      // constrained to remain above its owner, which prevents another IDE window from
      // becoming the active window after the inspector has been opened.
      detachedInspectorStage.setScene(scene);
      detachedInspectorStage.setOnCloseRequest(
          event -> {
            event.consume();
            hideInspector();
          });
    }

    if (detachedInspectorStage.getScene().getRoot() instanceof Pane pane
        && !pane.getChildren().contains(inspectorView)) {
      pane.getChildren().setAll(inspectorView);
    }
  }

  private void updateInspectorButton() {
    setButton(
        inspectorButton,
        Theme.INSPECTOR_ICON,
        24,
        inspectorIsOn ? "-color-warning-fg" : "-color-fg-default",
        inspectorIsOn
            ? (inspectorDocked
                ? "Click to hide the knowledge inspector"
                : "Click to hide the detached knowledge inspector")
            : (inspectorDocked
                ? "Click to show the knowledge inspector"
                : "Click to show the detached knowledge inspector"));
  }

  public boolean isInspectorShown() {
    return inspectorIsOn;
  }

  public InspectorView getInspector() {
    return inspectorView;
  }

  public void toggleNotificationPanel() {
    notificationsVisible.set(!notificationsVisible.get());
    if (notificationsVisible.get()) {
      redrawNotificationBox();
      rootPane.setRight(notificationScrollPane);
      setButton(
          toggleRightSideButton,
          Material2MZ.NAVIGATE_NEXT,
          24,
          Color.GREY,
          "Hide recent notifications");
    } else {
      rootPane.setRight(null);
      setButton(
          toggleRightSideButton,
          Material2MZ.NAVIGATE_BEFORE,
          24,
          Color.GREY,
          "Show recent notifications");
    }
  }

  @Override
  public void notifyServiceStatus(KlabService service, KlabService.ServiceStatus status) {
    this.serviceStatus.put(service, status);
    conceptHighlighting.serviceStatusChanged(status);
    refreshServiceDashboardAccess(status.getServiceType());
    if (ontologyView != null && (status.getServiceType() == KlabService.Type.RESOURCES
        || status.getServiceType() == KlabService.Type.REASONER)) ontologyView.refresh();
    // Status messages may contain a freshly deserialized service descriptor. Do
    // not require object identity with the descriptor held by the selected view.
    serviceStatusListeners.forEach(
        (registeredService, listeners) -> {
          if (registeredService == service || sameService(registeredService, service, status)) {
            listeners.forEach(listener -> listener.accept(status));
          }
        });
  }

  /** Dashboard access follows availability independently of the operational indicator styling. */
  private void refreshServiceDashboardAccess(KlabService.Type serviceType) {
    if (serviceType == null) return;
    var button = switch (serviceType) {
      case REASONER -> reasonerButton;
      case RESOURCES -> resourcesButton;
      case RESOLVER -> resolverButton;
      case RUNTIME -> runtimeButton;
      default -> null;
    };
    if (button == null) return;
    Platform.runLater(() -> {
      var status = engineStatus.get();
      var provision = status == null ? null : status.getServicesProvision().get(serviceType);
      boolean availableRemote = serviceStatus.entrySet().stream()
          .anyMatch(entry -> !entry.getKey().isLocal()
              && entry.getValue().getServiceType() == serviceType
              && entry.getValue().isAvailable());
      boolean provisionAvailable =
          provision != null && (provision.isOperational() || provision.isLocal());
      button.setDisable(!provisionAvailable && !availableRemote);
    });
  }

  private static boolean sameService(
      KlabService first, KlabService second, KlabService.ServiceStatus status) {
    if (first == null || second == null) return false;
    if (status != null
        && first.serviceId() != null
        && first.serviceId().equals(status.getServiceId())) return true;
    if (first.serviceId() != null && first.serviceId().equals(second.serviceId())) return true;
    return first.getUrl() != null && first.getUrl().equals(second.getUrl());
  }

  /** Register a view callback for the status stream emitted by the engine for a service. */
  public void addServiceStatusListener(
      KlabService service, Consumer<KlabService.ServiceStatus> listener) {
    serviceStatusListeners
        .computeIfAbsent(service, ignored -> new CopyOnWriteArrayList<>())
        .add(listener);
  }

  /** Remove a previously registered service status callback. */
  public void removeServiceStatusListener(
      KlabService service, Consumer<KlabService.ServiceStatus> listener) {
    var listeners = serviceStatusListeners.get(service);
    if (listeners != null) {
      listeners.remove(listener);
      if (listeners.isEmpty()) serviceStatusListeners.remove(service, listeners);
    }
  }

  /**
   * Return operational services plus available services that are not operational yet.
   * UserScope#getServices filters out non-operational services, although their status descriptors
   * are still needed to open their dashboards.
   */
  public <T extends KlabService> List<T> getServiceDashboardServices(
      Class<T> serviceClass, KlabService.Type serviceType) {
    var services = new ArrayList<>(user().getServices(serviceClass));
    var status = engineStatus.get();
    var provision = status == null ? null : status.getServicesProvision().get(serviceType);
    boolean localAvailable = provision != null && provision.isLocal();

    serviceStatus.forEach(
        (service, serviceStatus) -> {
          if (!serviceClass.isInstance(service)
              || serviceStatus == null
              || serviceStatus.getServiceType() != serviceType
              || !(service.isLocal() ? localAvailable : serviceStatus.isAvailable())) return;
          if (services.stream()
              .noneMatch(existing -> sameService(existing, service, serviceStatus))) {
            if (service.isLocal()) services.add(0, serviceClass.cast(service));
            else services.add(serviceClass.cast(service));
          }
        });
    return List.copyOf(services);
  }

  @Override
  public void engineStatusChanged(Engine.Status status) {

    engineStatus.set(status);
    completePendingDistributionSwitch();

    switch (status.getCondition()) {
      case TRANSITIONING -> {
        localServiceActionRunning.set(true);
        setStartButtonDisabled(true);
        setButton(
            startButton,
            BootstrapIcons.CLOCK,
            16,
            "-color-warning-fg",
            "Local services are starting or stopping. Wait until status changes.");
      }
      case INOPERATIVE, ACTIVE_REMOTE_ONLY -> {
        localServiceActionRunning.set(false);
        var hasValidSoftwareStack = engine().hasValidSoftwareStack();
        setStartButtonDisabled(false);
        if (hasValidSoftwareStack) {
          setButton(
              startButton,
              BootstrapIcons.POWER,
              16,
              "-color-success-fg",
              "Local services are not running. Click to start them.");
        } else {
          setButton(
              startButton,
              BootstrapIcons.POWER,
              16,
              "-color-fg-muted",
              "No distribution is available. Please download one.");
        }
      }
      case ACTIVE_LOCAL_ONLY, ACTIVE_LOCAL_AND_REMOTE -> {
        localServiceActionRunning.set(false);
        setStartButtonDisabled(false);
        setButton(
            startButton,
            BootstrapIcons.STOP,
            16,
            "-color-danger-fg",
            "Local services are running. Click to stop them.");
        if (notifications != null) {
          handleNotification(
              Notification.info("Local services ready for use", Notification.Outcome.Success));
        }
      }
    }
    notifySoftwareStackStateListeners();

    for (var serviceType : KlabService.Type.operationCritical()) {

      String serviceName = serviceType.name().toLowerCase();
      var provision = status.getServicesProvision().get(serviceType);
      if (provision == null) { // at init
        provision = Engine.Status.ServiceProvision.INOPERATIVE;
      }
      var button =
          switch (serviceType) {
            case REASONER -> reasonerButton;
            case RESOURCES -> resourcesButton;
            case RESOLVER -> resolverButton;
            case RUNTIME -> runtimeButton;
            default -> throw new KlabInternalErrorException("?"); // can't happen
          };

      var color =
          provision == Engine.Status.ServiceProvision.INOPERATIVE
              ? "-color-fg-muted"
              : switch (serviceType) {
                case REASONER ->
                    provision.isOperational() ? "-color-accent-fg" : "-color-accent-muted";
                case RESOURCES ->
                    provision.isOperational() ? "-color-success-fg" : "-color-success-muted";
                case RESOLVER ->
                    provision.isOperational() ? "-color-warning-fg" : "-color-warning-muted";
                case RUNTIME ->
                    provision.isOperational() ? "-color-danger-fg" : "-color-danger-muted";
                default -> throw new KlabInternalErrorException("?"); // can't happen
              };

      var icon =
          switch (provision) {
            case INOPERATIVE, LOCAL_INOP_SINGLE, LOCAL_SINGLE -> Theme.LOCAL_SERVICE_ICON;
            case REMOTE_SINGLE, LOCAL_INOP_REMOTE_SINGLE -> Theme.REMOTE_SERVICE_ICON_ONE;
            case REMOTE_MULTI, LOCAL_INOP_REMOTE_MULTI -> Theme.REMOTE_SERVICE_ICON_MANY;
            case LOCAL_REMOTE_SINGLE, LOCAL_REMOTE_MULTI -> Theme.LOCAL_AND_REMOTE_SERVICE_ICON;
          };

      refreshServiceDashboardAccess(serviceType);

      if (serviceType == KlabService.Type.RUNTIME) {
        if (provision.isOperational()) {
          setButton(
              digitalTwinsButton,
              Theme.DIGITAL_TWINS_ICON,
              24,
              "-color-success-fg",
              digitalTwinsButton.getTooltip().getText());
        } else {
          setButton(
              digitalTwinsButton,
              Theme.DIGITAL_TWINS_ICON,
              24,
              "-color-fg-muted",
              digitalTwinsButton.getTooltip().getText());
        }
      } else if (serviceType == KlabService.Type.REASONER) {
        if (provision.isOperational()) {
          setButton(
              worldviewButton,
              Theme.WORLDVIEW_ICON,
              24,
              "-color-success-fg",
              worldviewButton.getTooltip().getText());
        } else {
          setButton(
              worldviewButton,
              Theme.WORLDVIEW_ICON,
              24,
              "-color-fg-muted",
              worldviewButton.getTooltip().getText());
        }
      } else if (serviceType == KlabService.Type.RESOURCES) {
        if (provision.isOperational()) {
          setButton(
              workspacesButton,
              Theme.WORKSPACES_ICON,
              24,
              "-color-success-fg",
              workspacesButton.getTooltip().getText());
          setButton(
              resourcesManagerButton,
              Theme.RESOURCES_ICON,
              24,
              "-color-success-fg",
              resourcesManagerButton.getTooltip().getText());
          setButton(
              sessionsButton,
              Theme.APPLICATION_VIEW_ICON,
              24,
              "-color-success-fg",
              sessionsButton.getTooltip().getText());
        } else {
          setButton(
              workspacesButton,
              Theme.WORKSPACES_ICON,
              24,
              "-color-fg-muted",
              workspacesButton.getTooltip().getText());
          setButton(
              resourcesManagerButton,
              Theme.RESOURCES_ICON,
              24,
              "-color-fg-muted",
              resourcesManagerButton.getTooltip().getText());
          setButton(
              sessionsButton,
              Theme.APPLICATION_VIEW_ICON,
              24,
              "-color-fg-muted",
              sessionsButton.getTooltip().getText());
        }
      }

      this.dbIcon.set(
          Theme.DATABASE_ICON,
          11,
          status.getActiveAuxiliaryServices().contains(Distribution.Product.Type.DATABASE_SERVER)
              ? "-color-success-fg"
              : "-color-fg-muted");
      this.langIcon.set(
          Theme.LANGUAGE_SERVER_ICON,
          11,
          status.getActiveAuxiliaryServices().contains(Distribution.Product.Type.LANGUAGE_SERVER)
              ? "-color-success-fg"
              : "-color-fg-muted");
      this.messIcon.set(
          Theme.MESSAGING_ICON,
          11,
          status.getActiveAuxiliaryServices().contains(Distribution.Product.Type.AMQP_BROKER)
              ? "-color-success-fg"
              : "-color-fg-muted");

      var tooltip = serviceName; // FIXME use meaningful tooltip based on provision

      setButton(button, icon, 16, color, tooltip);
    }

    if (!knowledgeInitialized
        && (status.getCondition() == Engine.Status.EngineCondition.ACTIVE_LOCAL_AND_REMOTE
            || status.getCondition() == Engine.Status.EngineCondition.ACTIVE_LOCAL_ONLY)) {
      knowledgeInitialized = true;
      if (engine() instanceof EngineImpl engine) {
        // ensure the next worldview request gets the local version
        engine.resetWorldview();
      }
    }
    if (ontologyView != null) ontologyView.refresh();
  }

  @Override
  public void show() {}

  @Override
  public void hide() {}

  @Override
  public void enable() {}

  @Override
  public void disable() {}

  @Override
  public boolean isShown() {
    return true;
  }

  @Override
  public boolean isEnabled() {
    return false;
  }

  @Override
  public void notifyNewDigitalTwin(ContextScope scope, RuntimeService service) {
    var peer = requireDigitalTwinPeer(scope, null);
    setFocalScope(peer, Utils.URLs.isLocalHost(scope.getUrl()));
  }

  @Override
  public void notifyDigitalTwinModified(DigitalTwin digitalTwin, Message change) {
    Logging.INSTANCE.info("Digital twin changed: " + change);
    var peer = findDigitalTwinPeer(digitalTwin);
    if (peer != null) {
      peer.acceptDigitalTwinEvent(change);
    }
  }

  @Override
  public void notifyObservationSubmission(
      Observation observation, ContextScope contextScope, RuntimeService service) {
    Logging.INSTANCE.info("Observation submitted: " + observation);
    routeToDigitalTwin(contextScope, peer -> peer.notifySubmissionStarted(observation));
  }

  void unregisterDigitalTwin(IDEContextScope ideContextScope) {
    var wasFocalScope = focalScope != null && focalScope.getId().equals(ideContextScope.getId());

    // Use the same reset path as the explicit "reset digital twin" action.  Clearing the field
    // directly leaves the switcher, persistent reactors and the current editor bound to the
    // closed scope.
    if (wasFocalScope) {
      resetCurrentDigitalTwin();
    }
    for (var viewer : digitalTwinReactors) {
      if (viewer.isAffectedBy(ideContextScope)) {
        viewer.closeDigitalTwin(ideContextScope);
      }
    }
    inspectorView.closeDigitalTwin(ideContextScope);
    contextMap.remove(ideContextScope.getId());
    updateDigitalTwinChoices();
    handleNotification(
        Notification.info("Digital twin " + ideContextScope.getName() + " was closed"));
  }

  private void routeToDigitalTwin(
      ContextScope contextScope, Consumer<IDEContextScope> notification) {
    var peer = requireDigitalTwinPeer(contextScope, null);
    if (peer != null) {
      notification.accept(peer);
    }
  }

  private synchronized IDEContextScope findDigitalTwinPeer(DigitalTwin digitalTwin) {
    if (digitalTwin == null) {
      return null;
    }
    for (var peer : contextMap.values()) {
      if (peer.getDigitalTwin() == digitalTwin) {
        return peer;
      }
    }
    return null;
  }

  @Override
  public void notifyObservationSubmissionAborted(
      Observation observation, ContextScope contextScope, RuntimeService service) {
    Logging.INSTANCE.info("Observation submission aborted: " + observation);
    routeToDigitalTwin(contextScope, peer -> peer.notifySubmissionAborted(observation));
  }

  @Override
  public void notifyObservationSubmissionFinished(
      Observation observation, ContextScope contextScope, RuntimeService service) {
    Logging.INSTANCE.info("Observation submission finished: " + observation);
    routeToDigitalTwin(contextScope, peer -> peer.notifySubmissionFinished(observation));
  }

  @Override
  public void notifyContextObservationResolved(
      Observation observation, ContextScope contextScope, RuntimeService service) {
    Logging.INSTANCE.info("Context observation resolved: " + observation);
    routeToDigitalTwin(contextScope, peer -> peer.notifyContextChanged(observation));
  }

  @Override
  public void notifyObserverResolved(
      Observation observation, ContextScope contextScope, RuntimeService service) {
    Logging.INSTANCE.info("Observer resolved: " + observation);
    routeToDigitalTwin(contextScope, peer -> peer.notifyObserverChanged(observation));
  }

  //  @Override
  public void notifyUser(UserIdentity identity) {

    if (identity.isAnonymous()) {
      setButton(
          profileButton,
          FontAwesomeSolid.USER_CIRCLE,
          32,
          "-color-danger-fg",
          "Anonymous user. Please obtain a certificate.");
    } else if (identity.isAuthenticated()) {
      setButton(
          profileButton,
          FontAwesomeSolid.USER_CIRCLE,
          32,
          "-color-success-fg",
          "User " + identity.getUsername() + " logged in");
    } else {
      setButton(
          profileButton,
          FontAwesomeSolid.USER_CIRCLE,
          32,
          "-color-warning-fg",
          "Authentication failed for user " + identity.getUsername());
    }

    /*
    TODO set the service icons to the color and icon for the services currently available after authentication.
     They can be local or remote, should have different icons and service-dependent colors.
     */

  }

  /**
   * TODO use this from the distribution view. Switching should only be available with engines
   * stopped.
   *
   * @param tag
   */
  public boolean switchDistributionTag(Stack.Tag tag) {
    var stack = engine().getSoftwareStack();
    var resolved = stack == null ? null : stack.resolve(tag);
    if (resolved == null || !resolved.availableLocally() || !canRequestSoftwareStackChange()) {
      Toolkit.getDefaultToolkit().beep();
      return false;
    }
    if (!canChangeSoftwareStack()) {
      pendingDistributionTag = resolved;
      notifySoftwareStackStateListeners();
      if (!engine().stopAuxiliaryServices(KlabService.Type.LANGUAGE_SERVER)) {
        pendingDistributionTag = null;
        notifySoftwareStackStateListeners();
        Toolkit.getDefaultToolkit().beep();
        return false;
      }
      monitorPendingDistributionSwitch();
      return true;
    }
    return applyDistributionTag(resolved);
  }

  public boolean isSoftwareStackChangePending() {
    return pendingDistributionTag != null;
  }

  public boolean isSoftwareStackChangePending(Stack.Tag tag) {
    var stack = engine().getSoftwareStack();
    return pendingDistributionTag != null
        && stack != null
        && Objects.equals(pendingDistributionTag, stack.resolve(tag));
  }

  private boolean applyDistributionTag(Stack.Tag resolved) {
    if (engine() instanceof EngineImpl engine) {
      engine.setDistributionTag(resolved);
      Platform.runLater(this::initializeSoftwareStack);
      notifySoftwareStackStateListeners();
      return true;
    }
    return false;
  }

  /**
   * A running language server is not a deadlock for switching: it is stack-bound and can be stopped
   * and restarted around the change. Primary services, database, and broker remain hard blockers.
   */
  public boolean canRequestSoftwareStackChange() {
    if (canChangeSoftwareStack()) {
      return true;
    }
    var status = engineStatus.get();
    if (status == null
        || (status.getCondition() != Engine.Status.EngineCondition.INOPERATIVE
            && status.getCondition() != Engine.Status.EngineCondition.ACTIVE_REMOTE_ONLY)) {
      return false;
    }
    return !status.getActiveAuxiliaryServices().isEmpty()
        && status.getActiveAuxiliaryServices().stream()
            .allMatch(type -> type == Distribution.Product.Type.LANGUAGE_SERVER);
  }

  private synchronized void completePendingDistributionSwitch() {
    var pending = pendingDistributionTag;
    if (pending == null || !engine().areLocalServicesStopped()) {
      return;
    }
    var stack = engine().getSoftwareStack();
    var resolved = stack == null ? null : stack.resolve(pending);
    if (resolved != null && resolved.availableLocally()) {
      pendingDistributionTag = null;
      applyDistributionTag(resolved);
    }
  }

  /**
   * Targeted process shutdown is asynchronous. Complete the switch from authoritative process
   * liveness as well as status callbacks, so a missed or early status event cannot strand it.
   */
  private void monitorPendingDistributionSwitch() {
    if (!distributionSwitchMonitorRunning.compareAndSet(false, true)) {
      return;
    }
    Thread.ofVirtual()
        .name("klab-distribution-switch-monitor")
        .start(
            () -> {
              try {
                var deadline = System.currentTimeMillis() + 30_000;
                while (pendingDistributionTag != null && System.currentTimeMillis() < deadline) {
                  completePendingDistributionSwitch();
                  if (pendingDistributionTag == null) {
                    return;
                  }
                  Thread.sleep(100);
                }
                boolean timedOut;
                synchronized (this) {
                  timedOut = pendingDistributionTag != null;
                  if (timedOut) {
                    pendingDistributionTag = null;
                  }
                }
                if (timedOut) {
                  notifySoftwareStackStateListeners();
                  Platform.runLater(
                      () ->
                          handleNotification(
                              Notification.warning(
                                  "Could not switch software distributions because local processes did not stop",
                                  Notification.Outcome.Failure)));
                }
              } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
              } finally {
                distributionSwitchMonitorRunning.set(false);
              }
            });
  }

  /** True only when no local k.LAB or auxiliary process is active or transitioning. */
  public boolean canChangeSoftwareStack() {
    if (certificateInstallationRunning.get()) return false;
    var status = engineStatus.get();
    if (status == null) {
      return engine().areLocalServicesStopped();
    }
    var localServicesStopped =
        status.getCondition() == Engine.Status.EngineCondition.INOPERATIVE
            || status.getCondition() == Engine.Status.EngineCondition.ACTIVE_REMOTE_ONLY;
    return localServicesStopped
        && status.getActiveAuxiliaryServices().isEmpty()
        && engine().areLocalServicesStopped();
  }

  public void addSoftwareStackStateListener(Runnable listener) {
    softwareStackStateListeners.add(listener);
  }

  public void removeSoftwareStackStateListener(Runnable listener) {
    softwareStackStateListeners.remove(listener);
  }

  private void notifySoftwareStackStateListeners() {
    Platform.runLater(
        () -> {
          for (var listener : softwareStackStateListeners) {
            listener.run();
          }
        });
  }

  private void scheduleSoftwareStackUpdateChecks() {
    var interval =
        engine().getSettings().get(Setting.CHECK_FOR_UPDATES_INTERVAL_MINUTES, Integer.class);
    if (interval == null || interval <= 0 || stackUpdateChecker != null) {
      return;
    }
    stackUpdateChecker =
        Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("klab-stack-update-check").factory());
    stackUpdateChecker.scheduleWithFixedDelay(
        () -> {
          try {
            var stack = engine().getSoftwareStack();
            if (stack != null) {
              stack.refresh();
              Platform.runLater(this::refreshSoftwareStack);
            }
          } catch (Throwable throwable) {
            Logging.INSTANCE.warn("Unable to refresh the software stack catalog", throwable);
          }
        },
        interval,
        interval,
        TimeUnit.MINUTES);
  }

  public void initializeSoftwareStack() {
    initializeSoftwareStack(true);
  }

  public void refreshSoftwareStack() {
    initializeSoftwareStack(false);
  }

  private void initializeSoftwareStack(boolean startConfiguredAuxiliaries) {

    if (!otherServices.getChildren().contains(dbIcon)) {
      otherServices.getChildren().addAll(dbIcon, langIcon, messIcon);
    }

    Ikon icon = BootstrapIcons.DOWNLOAD;
    var color = "-color-success-fg";
    var tooltip = "No k.LAB distribution is available";
    var startColor = "-color-success-fg";
    var startTooltip = "Local services are not available";
    var startEnabled = false;
    var distributionTag = engine().getSoftwareStack().resolve(engine().getDistributionTag());
    if (distributionTag == null) {
      updateInactiveStartButton(false, "-color-fg-muted", startTooltip);
      setButton(downloadButton, icon, 16, "-color-danger-fg", tooltip);
      notifySoftwareStackStateListeners();
      return;
    }
    if (distributionTag.version() == Version.HEAD) {

      icon = BootstrapIcons.LAPTOP;
      tooltip = "Using locally available source k.LAB distribution";
      startTooltip = "Start local k.LAB services";
      startEnabled = true;

    } else {

      var stack = engine().getSoftwareStack();
      var status = stack.status(distributionTag);
      var automaticSynchronization =
          Boolean.TRUE.equals(
              engine().getSettings().get(Setting.SYNCHRONIZE_STACK_ON_STARTUP, Boolean.class));
      var updateAvailable =
          status.downloadSize() > 0 || hasNewerDistribution(stack, distributionTag);

      if (status.equals(Stack.Status.ABSENT)) {
        color = "-color-danger-fg";
        tooltip = "No distribution available. Click to download";
      } else if (updateAvailable && !automaticSynchronization) {
        color = "-color-warning-fg";
        startColor = "-color-warning-fg";
        tooltip = "Updated k.LAB distribution available. Click to update";
        startTooltip = "Start out-of-date local services";
        startEnabled = true;
      } else if (distributionTag.availableLocally()) {
        startTooltip = "Start local k.LAB services";
        icon = BootstrapIcons.CHECK;
        startEnabled = true;
      } else {
        color = "-color-danger-fg";
        tooltip = "Distribution is not available locally. Click to download";
      }
    }
    updateInactiveStartButton(startEnabled, startColor, startTooltip);
    setButton(downloadButton, icon, 16, color, tooltip);

    if (startConfiguredAuxiliaries
        && engine().getSettings().get(Setting.START_LSP_SERVER_ON_STARTUP, Boolean.class)) {
      if (engine().startAuxiliaryServices(KlabService.Type.LANGUAGE_SERVER)) {
        handleNotification(
            Notification.info("Language server started", Notification.Outcome.Success));
        langIcon.set(Theme.LANGUAGE_SERVER_ICON, 11, "-color-success-fg");
      } else {
        handleNotification(
            Notification.warning("Language server not available", Notification.Outcome.Failure));
        langIcon.set(Theme.LANGUAGE_SERVER_ICON, 11, "-color-danger-fg");
      }
    } else if (startConfiguredAuxiliaries) {
      handleNotification(Notification.info("Language server was disabled in settings"));
    }
    notifySoftwareStackStateListeners();
  }

  /**
   * Distribution refreshes may describe whether services can be started, but must not overwrite the
   * authoritative running or transitioning state rendered by {@link #engineStatusChanged}.
   */
  private void updateInactiveStartButton(boolean enabled, String color, String tooltip) {
    var status = engineStatus.get();
    if (status != null
        && (status.getCondition() == Engine.Status.EngineCondition.TRANSITIONING
            || status.getCondition() == Engine.Status.EngineCondition.ACTIVE_LOCAL_ONLY
            || status.getCondition() == Engine.Status.EngineCondition.ACTIVE_LOCAL_AND_REMOTE)) {
      return;
    }
    setStartButtonDisabled(!enabled);
    setButton(startButton, BootstrapIcons.POWER, 16, color, tooltip);
  }

  private boolean hasNewerDistribution(Stack stack, Stack.Tag current) {
    for (var tag : stack.tags()) {
      if (tag.version() != Version.HEAD && !tag.orphan()) {
        if (Objects.equals(tag, current)) {
          return false;
        }
        return true;
      }
    }
    return false;
  }

  public static void setButton(Button button, Ikon icon, int size, Color color, String tooltip) {
    var iconControl = button.getGraphic();
    if (iconControl instanceof IconLabel fontIcon) {
      Platform.runLater(
          () -> {
            fontIcon.set(icon, size, color);
            var ttp = new Tooltip(tooltip);
            ttp.setShowDelay(Duration.millis(200));
            button.setTooltip(ttp);
          });
    }
  }

  /** Sets a button icon using an AtlantaFX color lookup so it follows theme changes. */
  public static void setButton(
      Button button, Ikon icon, int size, String cssColor, String tooltip) {
    Platform.runLater(
        () -> {
          button.setGraphic(new IconLabel(icon, size, cssColor));
          var ttp = new Tooltip(tooltip);
          ttp.setShowDelay(Duration.millis(200));
          button.setTooltip(ttp);
        });
  }

  @Visualization(
      geometry = "S2", // means all other dims have size 1
      artifactTypes = Artifact.Type.OBSERVATION,
      provides = "text/html",
      requires = "image/tiff;application=geotiff")
  public URL visualizeRasterAsHtml(File tiffFile, Observation observation) {

    var templateUrl = this.getClass().getResource("templates/geotiff.jte");
    var html =
        Utils.Templates.renderJTEHtml(
            templateUrl, Map.of("url", Utils.Files.getFileName(tiffFile)));
    File output =
        new File(
            tiffFile.getParentFile() + File.separator + "geotiff_" + observation.getId() + ".html");

    Utils.Files.writeStringToFile(html, output);
    return modeler().publishLocally(output, "modeler", tiffFile);
  }

  /* --------------------------------------------------------------------------------------------------
   * Delegate methods
   * --------------------------------------------------------------------------------------------------
   */

  @Override
  public UserScope authenticate() {
    return modeler.authenticate();
  }

  public String certificateInstallationRejection() {
    if (certificateInstallationRunning.get()) return "Certificate authentication is already in progress";
    if (localServiceActionRunning.get() || !canChangeSoftwareStack()
        || !engine().canChangeCertificate()) {
      return "Stop all local services to import certificates or switch users";
    }
    return null;
  }

  @Override
  public List<String> getCertificateUsers() {
    return modeler.getCertificateUsers();
  }

  public CompletableFuture<String> importCertificateAsync(File file) {
    return runCertificateAction(() -> modeler.importCertificate(file), "Certificate import failed");
  }

  public CompletableFuture<UserScope> switchCertificateUserAsync(String username) {
    return runCertificateAction(
        () -> modeler.switchCertificateUser(username), "User authentication failed");
  }

  private <T> CompletableFuture<T> runCertificateAction(Supplier<T> action, String errorMessage) {
    var rejection = certificateInstallationRejection();
    if (rejection != null) return CompletableFuture.failedFuture(new IllegalStateException(rejection));
    if (!certificateInstallationRunning.compareAndSet(false, true)) {
      return CompletableFuture.failedFuture(new IllegalStateException("Certificate authentication is already in progress"));
    }
    if (!localServiceActionRunning.compareAndSet(false, true)) {
      certificateInstallationRunning.set(false);
      return CompletableFuture.failedFuture(new IllegalStateException("Wait for the local service operation to finish"));
    }
    setStartButtonDisabled(true);
    notifySoftwareStackStateListeners();
    return StartupInitialization.run(action).handleAsync((value, failure) -> {
      try {
        var currentUser = modeler.engine().getOwner();
        if (currentUser != null && currentUser != user) {
          setFocalScope(null, false);
          contextMap.clear();
          user = currentUser;
          notifyUser(user.getUser());
        }
        if (failure != null) {
          handleNotification(Notification.error(errorMessage, failure));
          throw new java.util.concurrent.CompletionException(failure);
        }
        return value;
      } finally {
        certificateInstallationRunning.set(false);
        localServiceActionRunning.set(false);
        setStartButtonDisabled(false);
        notifySoftwareStackStateListeners();
      }
    }, Platform::runLater);
  }

  @Override
  public CompletableFuture<Observation> observe(ContextScope scope, Object asset, boolean adding) {
    // Keep the original future: remote submissions expose their Job API identity through the
    // concrete PollingFuture and dependent CompletableFuture stages would erase it.
    var submissionScope =
        scope instanceof IDEContextScope ideContextScope ? ideContextScope.delegate : scope;
    var submission = modeler.observe(submissionScope, asset, adding);
    if (scope instanceof IDEContextScope ideContextScope) {
      ideContextScope.notifySubmissionTask(submission);
    }
    submission.whenComplete(
        (observation, failure) -> {
          if (failure != null) {
            if (!isCancellation(failure)) {
              handleNotification(Notification.error("Observation failed: ", failure));
            }
            return;
          }
          if (observation.isEmpty()) {
            if (observation.getNotifications().isEmpty()) {
              handleNotification(
                  Notification.error(
                      "Observation "
                          + (observation.getObservable() == null
                              ? ""
                              : ("of " + observation.getObservable().getUrn()))
                          + " failed"));
            }
            for (var notification : observation.getNotifications()) {
              handleNotification(notification);
            }
          } else if (observation.getObservable().is(SemanticType.SUBJECT)
              && !observation.getObservable().getSemantics().isCollective()
              && scope instanceof IDEContextScope) {
            // set as context to avoid pain
            // FIXME check - this does not do anything? Also, do we really want it?
            scope.within(observation);
          }
        });
    return submission;
  }

  private static boolean isCancellation(Throwable failure) {
    while (failure != null) {
      if (failure instanceof java.util.concurrent.CancellationException) {
        return true;
      }
      failure = failure.getCause();
    }
    return false;
  }

  @Override
  public <T> T visualize(
      KlabAsset asset,
      Scheduler.Event event,
      String mediaType,
      ContextScope contextScope,
      Map<String, Object> visualizationOptions,
      Class<T> outputType) {
    return modeler.visualize(
        asset, event, mediaType, contextScope, visualizationOptions, outputType);
  }

  @Override
  public synchronized ContextScope createDefaultContext() {
    return createDefaultContext(null);
  }

  @Override
  public synchronized ContextScope createDefaultContext(String gridUrn) {
    var context = modeler.createDefaultContext(gridUrn);
    if (context == null) {
      alert(Notification.error("Failed to create default context: is the local runtime running?"));
      return null;
    }
    var ret = new IDEContextScope((ClientContextScope) context);
    contextMap.put(ret.getId(), ret);
    setFocalScope(ret, true);
    return ret;
  }

  @Override
  public URL publishLocally(File inputFile, String workspace, File... additionalFiles) {
    return modeler.publishLocally(inputFile, workspace, additionalFiles);
  }

  @Override
  public boolean shutdown(boolean shutdownLocalServices) {
    if (ontologyView != null) ontologyView.close();
    if (stackUpdateChecker != null) {
      stackUpdateChecker.shutdownNow();
      stackUpdateChecker = null;
    }
    return modeler == null || modeler.shutdown(shutdownLocalServices);
  }

  @Override
  public void importProject(
      ResourcesService service,
      String workspaceName,
      String projectUrl,
      boolean overwriteExisting) {
    modeler.importProject(service, workspaceName, projectUrl, overwriteExisting);
  }

  @Override
  public void deleteProject(ResourcesService service, String projectUrl) {
    modeler.deleteProject(service, projectUrl);
  }

  @Override
  public void deleteAsset(ResourcesService service, NavigableAsset asset) {
    Thread.startVirtualThread(
        () -> {
          try {
            handleResultSets(DocumentDeletion.delete(service, asset, user()));
          } catch (Throwable error) {
            handleResultSets(
                List.of(ResourceSet.empty(Notification.error("Cannot delete " + asset.getUrn(), error))));
          }
        });
  }

  @Override
  public void manageProject(
      ResourcesService service,
      String projectId,
      RepositoryState.Operation operation,
      String... arguments) {
    modeler.manageProject(service, projectId, operation, arguments);
  }

  @Override
  public boolean handleResultSets(List<ResourceSet> ret) {
    ret.forEach(set -> handleNotifications(set.getNotifications()));
    return modeler.handleResultSets(ret);
  }

  @Override
  public void editProperties(ResourcesService service, String projectId) {
    modeler.editProperties(service, projectId);
  }

  @Override
  public boolean createProject(ResourcesService service, String projectName, String workspaceName) {
    return modeler.createProject(service, projectName, workspaceName);
  }

  @Override
  public boolean createWorkspace(
      ResourcesService service, String workspaceName, String description) {
    return modeler.createWorkspace(service, workspaceName, description);
  }

  @Override
  public boolean createDocument(
      ResourcesService service,
      String projectName,
      String documentUrn,
      ProjectStorage.ResourceType documentType) {
    return modeler.createDocument(service, projectName, documentUrn, documentType);
  }

  @Override
  public boolean updateDocument(
      ResourcesService service,
      String projectName,
      String documentUrn,
      ProjectStorage.ResourceType documentType,
      String updatedContent) {
    return modeler.updateDocument(service, projectName, documentUrn, documentType, updatedContent);
  }

  @Override
  public UIView getUI() {
    return this;
  }

  @Override
  public UserScope user() {
    return modeler.user();
  }

  @Override
  public Engine engine() {
    return modeler.engine();
  }

  @Override
  public void boot() {
    modeler.boot();
  }

  @Override
  public void dispatch(UIReactor sender, UIEvent event, Object... payload) {
    modeler.dispatch(sender, event, payload);
  }

  @Override
  public void registerViewController(Object reactor) {
    modeler.registerViewController(reactor);
  }

  @Override
  public void registerPanelControllerClass(Class<? extends PanelController<?, ?>> cls) {
    modeler.registerPanelControllerClass(cls);
  }

  @Override
  public void closePanel(PanelController<?, ?> controller) {
    modeler.closePanel(controller);
  }

  @Override
  public <T extends ViewController<?>> T viewController(Class<T> controllerClass) {
    return modeler.viewController(controllerClass);
  }

  @Override
  public <P, T extends PanelView<P>> T openPanel(Class<T> panelType, P payload) {
    return modeler.openPanel(panelType, payload);
  }

  @Override
  public <T extends PanelController<?, ?>> Collection<T> getOpenPanels(
      Class<T> panelControllerClass) {
    return modeler.getOpenPanels(panelControllerClass);
  }

  @Override
  public void unregister(UIReactor reactor) {
    modeler.unregister(reactor);
  }

  @Override
  public void switchWorkbenchService(
      UIReactor requestingReactor, KlabService.ServiceCapabilities service) {
    modeler.switchWorkbenchService(requestingReactor, service);
  }

  @Override
  public void switchWorkbench(UIReactor requestingReactor, NavigableContainer container) {
    modeler.switchWorkbench(requestingReactor, container);
  }

  @Override
  public void configureWorkbench(
      UIReactor requestingReactor, NavigableDocument document, boolean shown) {
    modeler.configureWorkbench(requestingReactor, document, shown);
  }

  @Override
  public void storeView(Object... changedElements) {
    modeler.storeView(changedElements);
  }

  @Override
  public <P, T extends PanelController<P, ?>> T getPanelController(
      P payload, Class<T> panelControllerClass) {
    return modeler.getPanelController(payload, panelControllerClass);
  }

  @Override
  public List<ExternalAuthenticationCredentials.CredentialInfo> getCredentials(
      KlabService.Type serviceType, String serviceId) {
    return modeler.getCredentials(serviceType, serviceId);
  }

  @Override
  public ExternalAuthenticationCredentials.CredentialInfo setCredentials(
      String host,
      ExternalAuthenticationCredentials credentials,
      KlabService.Type serviceType,
      String serviceId) {
    return modeler.setCredentials(host, credentials, serviceType, serviceId);
  }

  public IDEContextScope requireDefaultContext() {
    return requireDefaultContext(null);
  }

  public IDEContextScope requireDefaultContext(String gridUrn) {
    if (focalScope == null) {
      var context = createDefaultContext(gridUrn);
      if (context == null) {
        return null;
      }
      focalScope = requireDigitalTwinPeer(context, null);
    }

    return focalScope;
  }

  @Override
  public UIController getController() {
    return modeler.getController();
  }
}
