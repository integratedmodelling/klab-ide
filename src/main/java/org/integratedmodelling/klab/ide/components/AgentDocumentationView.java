package org.integratedmodelling.klab.ide.components;

import atlantafx.base.theme.Styles;
import atlantafx.base.theme.Tweaks;
import atlantafx.base.util.BBCodeParser;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import org.integratedmodelling.common.services.client.ResourcesMerger;
import org.integratedmodelling.klab.api.documentation.FixtureDocumentation;
import org.integratedmodelling.klab.api.scope.UserScope;
import java.util.function.Function;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import org.integratedmodelling.klab.api.collections.DomainObject;
import org.integratedmodelling.klab.ide.components.generic.DomainObjectView;
import org.integratedmodelling.klab.ide.components.generic.TreeSearchField;
import org.integratedmodelling.klab.ide.utils.BBCodeNodeRenderer;

/** Searchable documentation browser for fixtures advertised by Resources services. */
public final class AgentDocumentationView extends DomainObjectView {

  public static final String AGENT = AgentDocumentationModel.AGENT;
  public static final String DOCUMENTATION = AgentDocumentationModel.DOCUMENTATION;
  public static final String MARKDOWN = AgentDocumentationModel.MARKDOWN;
  public static final String SYNTAX = AgentDocumentationModel.SYNTAX;

  private static final String COMPACT_STYLE = "-fx-font-size: 10px;";
  private static final String LEAF_STYLE = COMPACT_STYLE + "-fx-indent: 0; -fx-padding: 0 0 0 -18px;";

  private final Function<String, String> markdownToBBCode;
  private final TreeView<DomainObject> documentationTree = new TreeView<>();
  private final Label status = new Label();
  private boolean loading;


  public AgentDocumentationView() {
    this(AgentDocumentationView::markdownToBBCode);
  }

  /**
   * @param markdownToBBCode renderer used for the supplied documentation
   */
  public AgentDocumentationView(Function<String, String> markdownToBBCode) {
    this.markdownToBBCode = Objects.requireNonNull(markdownToBBCode, "markdownToBBCode");

    documentationTree.setShowRoot(false);
    status.setPadding(new Insets(3, 5, 3, 5));
    documentationTree.getStyleClass().addAll(Tweaks.EDGE_TO_EDGE, Styles.DENSE);
    documentationTree.setCellFactory(ignored -> new DocumentationTreeCell());
    documentationTree.setStyle(COMPACT_STYLE);

    var search = new TreeSearchField<>(documentationTree, AgentDocumentationModel::matches);
    search.setPadding(new Insets(4, 5, 4, 5));

    var layout = new VBox(search, status, documentationTree);
    VBox.setVgrow(documentationTree, Priority.ALWAYS);
    layout.setStyle(COMPACT_STYLE);
    setFitToWidth(true);
    setFitToHeight(true);
    setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    setContent(layout);
    status.setText("No fixture documentation available");
  }

  /** Refresh on demand without blocking the editor event thread. */
  void load(UserScope user, Set<FixtureDocumentation.Kind> kinds) {
    if (loading) return;
    loading = true;
    status.setText("Loading fixture documentation…");
    setDomainObject(null);
    CompletableFuture.supplyAsync(
            () -> new ResourcesMerger(user).documentation(kinds, Set.of(), user),
            Thread::startVirtualThread)
        .whenComplete((documentation, failure) -> Platform.runLater(() -> {
          loading = false;
          status.setText(failure == null
              ? "No fixture documentation available"
              : "Could not load fixture documentation");
          setDomainObject(documentation);
        }));
  }

  @Override
  public void refresh() {
    var rootObject = getDomainObject();
    var root = new TreeItem<DomainObject>(rootObject);
    root.setExpanded(true);
    if (rootObject != null) {
      for (var entry : rootObject.getChildren()) {
        root.getChildren().add(documentationItem(entry));
      }
    }
    documentationTree.setRoot(root);
    status.setVisible(root.getChildren().isEmpty());
    status.setManaged(status.isVisible());
  }

  private TreeItem<DomainObject> documentationItem(DomainObject entry) {
    var item = new TreeItem<>(entry);
    item.getChildren().add(new TreeItem<>(AgentDocumentationModel.documentationNode(entry)));
    for (var child : entry.getChildren()) {
      item.getChildren().add(documentationItem(child));
    }
    return item;
  }

  private Node renderDocumentation(DomainObject documentation) {
    String markdown = documentation.get(MARKDOWN, String.class);
    String bbCode = markdownToBBCode.apply(markdown == null ? "" : markdown);
    if (bbCode == null || bbCode.isBlank()) {
      var empty = new Label("No documentation available");
      empty.getStyleClass().add(Styles.TEXT_MUTED);
      return empty;
    }
    try {
      var layout = BBCodeParser.createLayout(bbCode);
      layout.setMaxWidth(Double.MAX_VALUE);
      layout.setStyle(COMPACT_STYLE);
      layout.getStyleClass().add("documentation-card");
      return layout;
    } catch (RuntimeException malformedBBCode) {
      var fallback = new Label(markdown);
      fallback.setWrapText(true);
      return fallback;
    }
  }

  /**
   * Use Flexmark with the BBCode renderer in this project.
   */
  static String markdownToBBCode(String markdown) {
    return BBCodeNodeRenderer.fromMarkdown(markdown);
  }

  private final class DocumentationTreeCell extends TreeCell<DomainObject> {

    @Override
    protected void updateItem(DomainObject item, boolean empty) {
      super.updateItem(item, empty);
      setText(null);
      setGraphic(null);
      setStyle(COMPACT_STYLE);
      setPadding(Insets.EMPTY);
      if (empty || item == null) {
        return;
      }
      if (DOCUMENTATION.equals(item.type())) {
        setStyle(LEAF_STYLE);
        var content = renderDocumentation(item);
        if (content instanceof Region region) {
          region.prefWidthProperty().bind(documentationTree.widthProperty().subtract(10));
        }
        setGraphic(content);
        setPadding(new Insets(3, 5, 8, 2));
        return;
      }
      var syntax = item.get(SYNTAX, String.class);
      var label = new Label(syntax == null || syntax.isBlank() ? objectTitle(item) : syntax);
      label.setStyle(COMPACT_STYLE);
      if (AGENT.equals(item.type())) label.getStyleClass().add(Styles.TEXT_BOLD);
      var provenance = item.getList(FixtureDocumentation.SERVICE_IDS, String.class);
      var tooltip = humanize(item.type()) + " · " + item.get(DomainObject.VERSION, String.class);
      if (!provenance.isEmpty()) tooltip += "\nResources services: " + String.join(", ", provenance);
      label.setTooltip(new javafx.scene.control.Tooltip(tooltip));
      setGraphic(label);
    }
  }
}
