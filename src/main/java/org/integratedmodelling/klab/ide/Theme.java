package org.integratedmodelling.klab.ide;

import atlantafx.base.theme.*;
import atlantafx.base.util.BBCodeParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import org.atteo.evo.inflector.English;
import org.integratedmodelling.common.utils.Utils;
import org.integratedmodelling.klab.api.branding.Branding;
import org.integratedmodelling.klab.api.data.KnowledgeGraph;
import org.integratedmodelling.klab.api.data.RepositoryState;
import org.integratedmodelling.klab.api.data.RuntimeAsset;
import org.integratedmodelling.klab.api.data.Storage;
import org.integratedmodelling.klab.api.exceptions.KlabInternalErrorException;
import org.integratedmodelling.klab.api.knowledge.*;
import org.integratedmodelling.klab.api.knowledge.observation.Observation;
import org.integratedmodelling.klab.api.knowledge.observation.scale.time.TimeInstant;
import org.integratedmodelling.klab.api.knowledge.organization.Project;
import org.integratedmodelling.klab.api.lang.kactors.KActorsBehavior;
import org.integratedmodelling.klab.api.lang.kim.KimModel;
import org.integratedmodelling.klab.api.lang.kim.KimObservable;
import org.integratedmodelling.klab.api.lang.kim.KimSymbolDefinition;
import org.integratedmodelling.klab.api.lang.kim.style.KimStyle;
import org.integratedmodelling.klab.api.provenance.Activity;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.runtime.Actuator;
import org.integratedmodelling.klab.api.services.runtime.Notification;
import org.integratedmodelling.klab.api.view.modeler.navigation.NavigableAsset;
import org.integratedmodelling.klab.api.view.modeler.navigation.NavigableFolder;
import org.integratedmodelling.klab.ide.components.Asset;
import org.integratedmodelling.klab.ide.components.cards.ActivityCard;
import org.integratedmodelling.klab.ide.components.cards.CohortCard;
import org.integratedmodelling.klab.ide.components.cards.ObservableCard;
import org.integratedmodelling.klab.ide.components.cards.ObservationCard;
import org.integratedmodelling.klab.ide.components.generic.BBCodeRenderer;
import org.integratedmodelling.klab.ide.components.generic.IconLabel;
import org.integratedmodelling.klab.ide.utils.BBCodeNodeRenderer;
import org.integratedmodelling.klab.modeler.model.NavigableKimConceptStatement;
import org.integratedmodelling.klab.modeler.model.NavigableKimNamespace;
import org.integratedmodelling.klab.modeler.model.NavigableKimOntology;
import org.integratedmodelling.klab.modeler.model.NavigableProject;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.bootstrapicons.BootstrapIcons;
import org.kordamp.ikonli.carbonicons.CarbonIcons;
import org.kordamp.ikonli.codicons.Codicons;
import org.kordamp.ikonli.coreui.CoreUiFree;
import org.kordamp.ikonli.evaicons.Evaicons;
import org.kordamp.ikonli.fileicons.FileIcons;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2MZ;
import org.kordamp.ikonli.materialdesign.MaterialDesign;
import org.kordamp.ikonli.octicons.Octicons;
import org.kordamp.ikonli.simplelineicons.SimpleLineIcons;
import org.kordamp.ikonli.unicons.UniconsLine;

public enum Theme {
  LIGHT_DEFAULT("Light Default", false),
  DARK_DEFAULT("Dark Default", true),
  LIGHT_COOL("Light Cool", false),
  DARK_COOL("Dark Cool", true),
  LIGHT_HC("Light Warm", false),
  DARK_HC("Dark Warm", true),
  DARK_ALTERNATIVE("Dark Alternative", true);

  public enum Detail {
    /** Must fit on one line or equivalent. */
    ONE_LINER,
    /** Suitable for a tooltip or a carousel */
    BADGE,
    /**
     * Suitable for a complete description in the inspector or in a notebook item, potentially with
     * internal "link" buttons to substitute the contents.
     */
    CARD
  }

  public String description;

  private boolean dark;

  Theme(String description, boolean dark) {
    this.description = description;
    this.dark = dark;
  }

  public static void setLabel(Label label, RuntimeAsset asset) {

    Platform.runLater(() -> {
      switch (asset) {
        case Observation observation -> {
          label.setText(
              observation.getName() == null
                  ? observation.getObservable().getName()
                  : observation.getName());
          label.setGraphic(getGraphics(asset));
          label.setTooltip(new Tooltip(observation.getObservable().getUrn()));
        }
        default -> label.setText("?????");
      }
    });
  }

  public boolean isDark() {
    return dark;
  }

  private static final Path THEME_FILE =
      Path.of(System.getProperty("user.home"), ".klab", "modeler", "theme");

  public static Theme CURRENT_THEME = loadPersistedTheme();

  public static void setCurrentTheme(Theme theme) {
    CURRENT_THEME = theme;
    Application.setUserAgentStylesheet(theme.getStylesheet());
    persistTheme(theme);
  }

  private static Theme loadPersistedTheme() {
    try {
      return valueOf(Files.readString(THEME_FILE).trim());
    } catch (IOException | IllegalArgumentException e) {
      return LIGHT_DEFAULT;
    }
  }

  private static void persistTheme(Theme theme) {
    try {
      Files.createDirectories(THEME_FILE.getParent());
      Files.writeString(THEME_FILE, theme.name());
    } catch (IOException e) {
      // Theme persistence is best effort; the application can continue with the selected theme.
    }
  }

  // color coding for services. TODO may be non-static, styled according to the current theme
  public static final Color REASONER_COLOR_MUTED = Color.web("#b3d1ff");
  public static final Color RESOURCES_COLOR_MUTED = Color.web("#c2f0c2");
  public static final Color RESOLVER_COLOR_MUTED = Color.web("#ffd9b3");
  public static final Color RUNTIME_COLOR_MUTED = Color.web("#ffb3b3");
  public static final Color REASONER_COLOR_ACTIVE = Color.web("#0052cc");
  public static final Color RESOURCES_COLOR_ACTIVE = Color.web("#29a329");
  public static final Color RESOLVER_COLOR_ACTIVE = Color.web("#cc6600");
  public static final Color RUNTIME_COLOR_ACTIVE = Color.web("#cc0000");
  public static final Color FOREGROUND_COLOR = CURRENT_THEME.dark ? Color.LIGHTGREY : Color.BLACK;

  public static final Color SUBJECT_COLOR =
      Color.rgb(
          Branding.COLOR_SUBJECT_RGB[0],
          Branding.COLOR_SUBJECT_RGB[1],
          Branding.COLOR_SUBJECT_RGB[2]);
  public static final Color QUALITY_COLOR =
      Color.rgb(
          Branding.COLOR_QUALITY_RGB[0],
          Branding.COLOR_QUALITY_RGB[1],
          Branding.COLOR_QUALITY_RGB[2]);
  public static final Color EVENT_COLOR =
      Color.rgb(
          Branding.COLOR_EVENT_RGB[0], Branding.COLOR_EVENT_RGB[1], Branding.COLOR_EVENT_RGB[2]);
  public static final Color PROCESS_COLOR =
      Color.rgb(
          Branding.COLOR_PROCESS_RGB[0],
          Branding.COLOR_PROCESS_RGB[1],
          Branding.COLOR_PROCESS_RGB[2]);
  public static final Color TRAIT_COLOR =
      Color.rgb(
          Branding.COLOR_TRAIT_RGB[0], Branding.COLOR_TRAIT_RGB[1], Branding.COLOR_TRAIT_RGB[2]);
  public static final Color CONFIGURATION_COLOR =
      Color.rgb(
          Branding.COLOR_CONFIGURATION_RGB[0],
          Branding.COLOR_CONFIGURATION_RGB[1],
          Branding.COLOR_CONFIGURATION_RGB[2]);
  public static final Color RELATIONSHIP_COLOR =
      Color.rgb(
          Branding.COLOR_RELATIONSHIP_RGB[0],
          Branding.COLOR_RELATIONSHIP_RGB[1],
          Branding.COLOR_RELATIONSHIP_RGB[2]);
  public static final Color DOMAIN_COLOR =
      Color.rgb(
          Branding.COLOR_DOMAIN_RGB[0], Branding.COLOR_DOMAIN_RGB[1], Branding.COLOR_DOMAIN_RGB[2]);
  public static final Color ROLE_COLOR =
      Color.rgb(Branding.COLOR_ROLE_RGB[0], Branding.COLOR_ROLE_RGB[1], Branding.COLOR_ROLE_RGB[2]);
  // assets
  public static Ikon PROJECT_ICON = Material2MZ.WORK_OUTLINE;
  public static Ikon ONTOLOGY_ICON = CarbonIcons.CONCEPT;
  public static Ikon NAMESPACE_ICON = Material2AL.DEVELOPER_BOARD;
  public static Ikon MODEL_ICON = Material2MZ.WORK_OUTLINE;
  public static Ikon CONCEPT_DEFINITION_ICON = BootstrapIcons.LIGHTBULB_FILL;
  public static Ikon OBSERVATION_FOLDER_ICON = Material2AL.ADJUST;
  public static Ikon OBSERVATION_ICON = Material2AL.FIBER_MANUAL_RECORD;
  public static Ikon OBSERVER_ICON = UniconsLine.HEAD_SIDE;
  public static Ikon LOGS_ICON = Evaicons.FILE_TEXT_OUTLINE;
  public static Ikon ACTIVITY_ICON = Evaicons.ACTIVITY;
  public static Ikon DEFINITION_ICON = Material2MZ.SUBSCRIPTIONS;
  public static Ikon BEHAVIOR_ICON = Material2MZ.WORK_OUTLINE;
  public static Ikon SCRIPT_ICON = Octicons.FILE_CODE_24;
  public static Ikon FOLDER_ICON = Material2AL.FOLDER_OPEN;
  public static Ikon COHORT_ICON = Material2AL.FOLDER_OPEN;
  public static Ikon TESTCASE_ICON = FileIcons.TEST_GENERIC;
  public static Ikon APP_ICON = CoreUiFree.TOUCH_APP;
  public static Ikon COMPONENT_ICON = Codicons.LIBRARY;
  public static Ikon ACTION_ICON = SimpleLineIcons.ACTION_REDO;
  public static Ikon STRATEGY_DOCUMENT_ICON = Material2MZ.WORK_OUTLINE;
  public static Ikon STRATEGY_ICON = Material2MZ.WORK_OUTLINE;
  public static Ikon WORKSPACE_ICON = Material2AL.APPS;
  public static Ikon WORKSPACE_SETTINGS_ICON = CarbonIcons.SETTINGS;
  public static Ikon SCENARIO_ICON = UniconsLine.SCENERY;
  public static Ikon UNKNOWN_ICON = BootstrapIcons.LIGHTBULB_OFF_FILL;
  public static Ikon KNOWLEDGE_GRAPH_ICON = BootstrapIcons.DIAGRAM_3;
  public static Ikon INSTANTIATOR_MODEL_ICON = FontAwesomeSolid.COGS;
  public static Ikon RESOLVER_MODEL_ICON = FontAwesomeSolid.COG;
  public static Ikon DATABASE_ICON = MaterialDesign.MDI_DATABASE;
  public static Ikon LANGUAGE_SERVER_ICON = CarbonIcons.LANGUAGE;
  public static Ikon MESSAGING_ICON = Evaicons.MESSAGE_SQUARE_OUTLINE;

  // views
  public static Ikon RESOURCES_ICON = FontAwesomeSolid.CUBES;
  public static Ikon RESOURCE_ICON = FontAwesomeSolid.CUBE;
  public static Ikon WORKSPACES_ICON = Material2AL.APPS; // BootstrapIcons.BORDER_ALL;
  public static Ikon DIGITAL_TWINS_ICON = Material2AL.GRAPHIC_EQ;
  public static Ikon APPLICATION_VIEW_ICON = Material2AL.DIRECTIONS_RUN;
  public static Ikon WORLDVIEW_ICON = Evaicons.BULB_OUTLINE;
  public static Ikon INSPECTOR_ICON = Evaicons.EYE;

  // functionalities
  public static final Ikon ADD_ASSET_ICON = Material2AL.ADD_CIRCLE;
  public static final Ikon ADD_PROJECT_ICON = Evaicons.FOLDER_ADD_OUTLINE;
  public static final Ikon IMPORT_ASSET_ICON = Material2AL.IMPORT_EXPORT;
  public static final Ikon EDIT_ICON = Material2AL.EDIT;
  public static final Ikon COLLAPSE_ICON = Evaicons.COLLAPSE;
  public static final Ikon EXPAND_ICON = Evaicons.EXPAND;
  public static final Ikon OPEN_IN_BROWSER = Material2MZ.OPEN_IN_BROWSER;

  // services
  public static final Ikon LOCAL_SERVICE_ICON = Material2AL.DONUT_SMALL;
  public static final Ikon REMOTE_SERVICE_ICON_ONE = BootstrapIcons.CLOUD;
  public static final Ikon REMOTE_SERVICE_ICON_MANY = BootstrapIcons.CLOUDS;
  public static final Ikon LOCAL_AND_REMOTE_SERVICE_ICON = BootstrapIcons.CLOUD_SUN;

  public static Ikon getIcon(Notification.Level level) {
    return switch (level) {
      // TODO
      case Debug -> MODEL_ICON;
      case Info -> MODEL_ICON;
      case Warning -> MODEL_ICON;
      case Error -> MODEL_ICON;
      case SystemError -> MODEL_ICON;
    };
  }

  public static Ikon getIcon(KlabAsset.KnowledgeClass knowledgeClass) {
    return switch (knowledgeClass) {
      case CONCEPT -> CONCEPT_DEFINITION_ICON;
      case OBSERVABLE -> CONCEPT_DEFINITION_ICON;
      case MODEL -> MODEL_ICON;
      case DEFINITION -> CONCEPT_DEFINITION_ICON;
      case RESOURCE -> RESOURCES_ICON;
      case NAMESPACE -> NAMESPACE_ICON;
      case BEHAVIOR -> BEHAVIOR_ICON;
      case SCRIPT -> SCRIPT_ICON;
      case TESTCASE -> TESTCASE_ICON;
      case APPLICATION -> APP_ICON;
      case ONTOLOGY -> ONTOLOGY_ICON;
      case OBSERVATION_STRATEGY -> ONTOLOGY_ICON;
      case OBSERVATION_STRATEGY_DOCUMENT -> ONTOLOGY_ICON;
      case COMPONENT -> COMPONENT_ICON;
      case RESOURCE_ADAPTER -> COMPONENT_ICON;
      case PROJECT -> PROJECT_ICON;
      case WORLDVIEW -> WORLDVIEW_ICON;
      case WORKSPACE -> WORKSPACE_ICON;
      case CONCEPT_STATEMENT -> CONCEPT_DEFINITION_ICON;
      case SERVICE_IMPLEMENTATION -> COMPONENT_ICON;
      case OBSERVATION -> OBSERVATION_ICON;
      case WORKFLOW, WORKFLOW_STATE, WORKFLOW_TRANSITION -> COMPONENT_ICON;
      case FLOW, FLOW_STATE, FLOW_TRANSITION, FLOW_ATTACHMENT -> OBSERVATION_ICON;
      case CODELIST -> RESOURCES_ICON;
      case GRID_ALIGNMENT, ADDITIONAL_MATERIAL -> RESOURCES_ICON;
      case INFORMATION -> null; // shouldn't happen
    };
  }

  public static Ikon getIcon(KActorsBehavior behavior) {
    return getIcon(behavior.getBehaviorType());
  }

  public static Ikon getIcon(KActorsBehavior.Type behaviorType) {
    return switch (behaviorType) {
      case BEHAVIOR, USER -> APPLICATION_VIEW_ICON;
      case APP -> APP_ICON;
      case COMPONENT, TRAIT, LIBRARY -> COMPONENT_ICON;
      case UNITTEST -> TESTCASE_ICON;
      case SCRIPT, TASK -> SCRIPT_ICON;
    };
  }

  public static IconLabel getGraphics(Object asset) {

    int errorCount = 0;
    int warningCount = 0;
    int infoCount = 0;
    RepositoryState.Status repositoryStatus = null;

    if (asset instanceof Asset runtimeAsset) {
      asset = runtimeAsset.getDelegate();
    }

    if (asset instanceof NavigableAsset navigableAsset) {
      errorCount =
          navigableAsset.localMetadata().get(NavigableAsset.ERROR_NOTIFICATION_COUNT_KEY, 0);
      warningCount =
          navigableAsset.localMetadata().get(NavigableAsset.WARNING_NOTIFICATION_COUNT_KEY, 0);
      infoCount = navigableAsset.localMetadata().get(NavigableAsset.INFO_NOTIFICATION_COUNT_KEY, 0);
      repositoryStatus =
          navigableAsset
              .localMetadata()
              .get(NavigableAsset.REPOSITORY_STATUS_KEY, RepositoryState.Status.class);
    }

    SemanticType semanticType = null;
    var icon =
        switch (asset) {
          case NavigableProject ignored -> PROJECT_ICON;
          case NavigableKimOntology ignored -> ONTOLOGY_ICON;
          case NavigableKimNamespace ignored -> NAMESPACE_ICON;
          case NavigableFolder ignored -> FOLDER_ICON;
          case KActorsBehavior behavior -> getIcon(behavior);
          case Cohort ignored -> COHORT_ICON;
          case Resource ignored -> RESOURCE_ICON;
          case Observation observation -> {
            semanticType =
                SemanticType.fundamentalType(observation.getObservable().getSemantics().getType());
            yield observation.getObservable().getSemantics().isCollective()
                ? OBSERVATION_FOLDER_ICON
                : OBSERVATION_ICON;
          }
          case NavigableKimConceptStatement definition -> {
            semanticType = SemanticType.fundamentalType(definition.getType());
            yield semanticType == SemanticType.NOTHING ? UNKNOWN_ICON : CONCEPT_DEFINITION_ICON;
          }
          case KimSymbolDefinition definition -> {
            // TODO change based on class and, if applicable, define semantics
            yield OBSERVATION_ICON;
          }
          case KimModel model -> {
            semanticType =
                model.getObservables().isEmpty()
                    ? SemanticType.NOTHING
                    : SemanticType.fundamentalType(
                        model.getObservables().getFirst().getSemantics().getType());
            yield model.getObservables().isEmpty()
                ? RESOLVER_MODEL_ICON
                : (model.getObservables().getFirst().getSemantics().isCollective()
                    ? INSTANTIATOR_MODEL_ICON
                    : RESOLVER_MODEL_ICON);
          }
          // TODO all runtime asset first
          case RuntimeAsset ignored -> KNOWLEDGE_GRAPH_ICON;
          default -> UNKNOWN_ICON;
        };
    var cssColor = "-color-fg-default";
    if (errorCount > 0) {
      cssColor = "-color-danger-fg";
    } else if (warningCount > 0) {
      cssColor = "-color-warning-fg";
    } else if (infoCount > 0) {
      cssColor = "-color-accent-fg";
    }

    if (semanticType != null) {
      return new IconLabel(icon, 18, getColorForType(semanticType));
    }

    return new IconLabel(icon, 18, cssColor);
  }

  public static Color getColorForType(SemanticType semanticType) {
    return switch (semanticType) {
      case SUBJECT, AGENT -> SUBJECT_COLOR;
      case QUALITY -> QUALITY_COLOR;
      case EVENT -> EVENT_COLOR;
      case PROCESS -> PROCESS_COLOR;
      case ROLE -> ROLE_COLOR;
      case IDENTITY, ATTRIBUTE, REALM -> TRAIT_COLOR;
      case CONFIGURATION -> CONFIGURATION_COLOR;
      case RELATIONSHIP -> RELATIONSHIP_COLOR;
      case DOMAIN -> DOMAIN_COLOR;
      case NOTHING -> Color.RED;
      default -> throw new KlabInternalErrorException("KAKA " + semanticType);
    };
  }

  /**
   * Render accepted semantic-search tokens with the same k.IM palette and font styles used by
   * getDisplayObject's concept renderer. Works for incomplete expressions without fetching syntax
   * from Resources. Text nodes keep literal values (including BBCode-like text) literal.
   */
  public static javafx.scene.text.TextFlow semanticExpression(
      java.util.List<org.integratedmodelling.klab.api.services.reasoner.objects.StyledKimToken>
          tokens) {
    var flow = new javafx.scene.text.TextFlow();
    flow.setTextAlignment(TextAlignment.LEFT);
    org.integratedmodelling.klab.api.services.reasoner.objects.StyledKimToken previous = null;
    for (var token : tokens) {
      if (previous != null
          && token.isNeedsWhitespaceBefore()
          && previous.isNeedsWhitespaceAfter()) {
        flow.getChildren().add(new javafx.scene.text.Text(" "));
      }
      var text = new javafx.scene.text.Text(token.getValue());
      var color = token.getColor();
      if (color != null && color != KimStyle.Color.UNKNOWN) {
        int[] rgb = color.rgb;
        text.setFill(Color.rgb(rgb[0], rgb[1], rgb[2]));
      } else {
        text.setStyle("-fx-fill: -color-fg-default;");
      }
      var font = token.getFont();
      boolean bold = font == KimStyle.FontStyle.BOLD || font == KimStyle.FontStyle.BOLD_ITALIC;
      boolean italic = font == KimStyle.FontStyle.ITALIC || font == KimStyle.FontStyle.BOLD_ITALIC;
      text.setStyle(
          text.getStyle()
              + " -fx-font-weight: "
              + (bold ? "bold" : "normal")
              + "; -fx-font-style: "
              + (italic ? "italic" : "normal")
              + ";");
      if (token.getDescription() != null && !token.getDescription().isBlank()) {
        var documentation =
            BBCodeParser.createLayout(BBCodeNodeRenderer.fromMarkdown(token.getDescription()));
        documentation.setPrefWidth(360);
        documentation.setMaxWidth(360);
        var tooltip = new Tooltip();
        tooltip.setGraphic(documentation);
        Tooltip.install(text, tooltip);
      }
      flow.getChildren().add(text);
      previous = token;
    }
    return flow;
  }

  public static <T> String getLabel(T asset) {

    if (asset instanceof NavigableAsset navigableAsset) {
      return getLabel(navigableAsset, navigableAsset.getUrn());
    } else if (asset instanceof RuntimeAsset runtimeAsset) {
      // TODO all real chances first
      if (asset instanceof Observation observation) {
        var semantics =
            Branding.conceptDescription(
                observation.getObservable(), Branding.DescriptionStyle.SHORTEST);
        var name = observation.getName();
        return name == null || name.isBlank() ? semantics : name + " (" + semantics + ")";
      } else if (asset instanceof Cohort cohort) {
        return English.plural(
            Branding.conceptDescription(
                cohort.getObservable(), Branding.DescriptionStyle.SHORTEST));
      } else if (asset instanceof RuntimeAsset.ContextAsset) {
        return "Knowledge Graph";
      } else if (asset instanceof KnowledgeGraph.Commit commit) {
        return "Commit "
            + Utils.Time.actualizedFormat(TimeInstant.create(commit.getTimestamp()))
            + " by "
            + commit.getOwner();
      } else if (asset instanceof Storage.Shard shard) {
        return "Data (" + shard.getGeometry().size() + ")";
      } else if (asset == RuntimeAsset.DATAFLOW_ASSET) {
        return "Dataflow";
      } else if (asset == RuntimeAsset.PROVENANCE_ASSET) {
        return "Provenance";
      } else if (asset instanceof Actuator) {
        return "Actuator"; // TODO
      } else if (asset instanceof Activity activity) {
        return ActivityPresentation.type(activity) + " activity"; // TODO improve
      }
      return "CARAJO " + asset;
    }

    return asset.toString();
  }

  public static String getLabel(NavigableAsset asset, String name) {
    var metadata = asset.localMetadata();
    var label =
        repositoryStatusPrefix(
                metadata.get(NavigableAsset.REPOSITORY_STATUS_KEY, RepositoryState.Status.class))
            + name;
    if (asset instanceof Project) {
      var branch = metadata.get(NavigableAsset.REPOSITORY_CURRENT_BRANCH_KEY, String.class);
      if (branch != null) {
        label += " [" + branch + "]";
      }
    }
    return label;
  }

  public static String repositoryStatusPrefix(RepositoryState.Status repositoryStatus) {

    if (repositoryStatus == null) {
      return "";
    }

    return switch (repositoryStatus) {
      case UNTRACKED -> "? ";
      case ADDED -> "+ ";
      case CONFLICTED -> "! ";
      case MODIFIED -> "> ";
      // TODO more
      default -> "";
    };
  }

  public String getStylesheet() {
    return switch (this) {
      case LIGHT_DEFAULT -> new PrimerLight().getUserAgentStylesheet();
      case DARK_DEFAULT -> new PrimerDark().getUserAgentStylesheet();
      case LIGHT_COOL -> new NordLight().getUserAgentStylesheet();
      case DARK_COOL -> new NordDark().getUserAgentStylesheet();
      case LIGHT_HC -> new CupertinoLight().getUserAgentStylesheet();
      case DARK_HC -> new CupertinoDark().getUserAgentStylesheet();
      case DARK_ALTERNATIVE -> new Dracula().getUserAgentStylesheet();
    };
  }

  public Color getDefaultTextColor() {
    return switch (this) {
      case LIGHT_DEFAULT -> Color.web("#24292FFF");
      case DARK_DEFAULT -> Color.web("#C9D1D9FF");
      case LIGHT_COOL, LIGHT_HC -> Color.web("#2E3440FF");
      case DARK_COOL, DARK_HC -> Color.web("#ECEFF4FF");
      case DARK_ALTERNATIVE -> Color.web("#F8F8F2FF");
    };
  }

  /**
   * Return a displayable object that describes the given object at the requested level of detail.
   * Should return a JavaFX Node. At worst, return a string description.
   *
   * @param object
   * @param detail
   * @return
   */
  public static Object getDisplayObject(Object object, Detail detail) {

    var scope = KlabIDEController.scope();
    if (object instanceof Semantics concept && scope != null) {
      if (detail == Detail.CARD) {
        return new ObservableCard(Observable.promote(concept), true);
      } else {
        var kim =
            scope
                .getService(ResourcesService.class)
                .retrieve(concept.getUrn(), KimObservable.class, scope);
        if (kim != null) {
          // TODO investigate caching, this stuff may be done often
          var formatted = kim.format(new KimStyle.KimStylingAppender(scope));
          if (formatted != null) {
            if (detail == Detail.ONE_LINER) {
              var txt = formatted.render(BBCodeRenderer.INSTANCE);
              var ret = BBCodeParser.createFormattedText(txt);
              ret.setMaxWidth(Region.USE_COMPUTED_SIZE);
              ret.setPrefHeight(32);
              ret.setTextAlignment(TextAlignment.LEFT);
              return ret;
            }
          }
        }
      }
    } else if (object instanceof Activity activity) {
      if (detail == Detail.CARD) {
        return new ActivityCard(activity, KlabIDEController.instance().getFocalScope(), true);
      } else if (detail == Detail.BADGE) {
        return new ActivityCard(activity, KlabIDEController.instance().getFocalScope(), false);
      }
    } else if (object instanceof Observation observation) {
      if (detail == Detail.CARD) {
        return new ObservationCard(observation, KlabIDEController.instance().getFocalScope(), true);
      } else if (detail == Detail.BADGE) {
        return new ObservationCard(
            observation, KlabIDEController.instance().getFocalScope(), false);
      }
    } else if (object instanceof Cohort cohort) {
      if (detail == Detail.CARD) {
        return new CohortCard(cohort, KlabIDEController.instance().getFocalScope(), true);
      } else if (detail == Detail.BADGE) {
        return new CohortCard(cohort, KlabIDEController.instance().getFocalScope(), false);
      }
    }

    return getLabel(object);
  }

  public static String getDescription(Observation asset) {
    // TODO temporary
    return "Description: " + getLabel(asset);
  }
}
