package org.integratedmodelling.klab.ide.components;

import java.util.Arrays;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.integratedmodelling.klab.api.scope.Persistence;
import org.integratedmodelling.klab.api.settings.DigitalTwinDefinition;

final class DigitalTwinSettingsPane extends VBox {
  private static final String DISABLED = "Disabled";
  private static final String DIRECT = "Digital twin";
  private static final String TEMPLATE = "Independent template";
  private static final String HIERARCHICAL = "Hierarchical template";
  private final Label modeHelp = new Label();
  private final ComboBox<String> mode = new ComboBox<>();
  private final ComboBox<String> behavior = new ComboBox<>();
  private final ComboBox<Persistence> persistence = new ComboBox<>();
  private final TextField name = new TextField();
  private final TextArea description = new TextArea();
  private final TextArea dependencies = new TextArea();
  private final TextField timeout = new TextField("60");
  private final TextArea users = new TextArea();
  private final TextArea groups = new TextArea();
  private final Button check = new Button("Check saved initialization");
  private final Label result = new Label();
  private final VBox fields;
  private final VBox persistenceField;
  private final VBox timeoutField;
  private final VBox grants;

  DigitalTwinSettingsPane(Runnable preview) {
    setSpacing(6);
    mode.getItems().setAll(DISABLED, DIRECT, TEMPLATE, HIERARCHICAL);
    modeHelp.setWrapText(true);
    mode.setValue(DISABLED);
    behavior.setEditable(true);
    persistence.getItems().setAll(Persistence.values());
    persistence.setConverter(new StringConverter<>() {
      @Override public String toString(Persistence policy) { return policy == null ? "" : policy.description; }
      @Override public Persistence fromString(String value) { return Persistence.fromDescription(value); }
    });
    persistence.setValue(Persistence.EXPLICIT_ACTION);
    description.setPrefRowCount(2);
    dependencies.setPrefRowCount(2);
    dependencies.setPromptText("Use spaces or commas between project URNs");
    users.setPrefRowCount(2);
    groups.setPrefRowCount(2);
    users.setPromptText("One user per line or comma-separated");
    groups.setPromptText("One group per line or comma-separated");
    result.setWrapText(true);
    check.setOnAction(event -> preview.run());
    persistenceField = field("Persistence", persistence);
    timeoutField = field("Idle timeout (minutes)", timeout);
    grants = new VBox(6, field("Users allowed to keep their twins", users),
        field("Groups allowed to keep their twins", groups));
    fields = new VBox(6, modeHelp, field("Display name", name), field("Description", description),
        field("Behavior URN", behavior), field("Dependency project URNs", dependencies),
        persistenceField, timeoutField, grants, check, result);
    getChildren().addAll(field("Digital twin deployment", mode), fields);
    mode.valueProperty().addListener((property, previous, current) -> modeChanged());
    persistence.valueProperty().addListener((property, previous, current) -> modeChanged());
    modeChanged();
  }

  void load(DigitalTwinDefinition definition, List<String> behaviorUrns) {
    behavior.getItems().setAll(behaviorUrns);
    dependencies.setText(definition == null ? "" : String.join("\n", definition.dependencies()));
    if (definition == null) {
      mode.setValue(DISABLED);
      return;
    }
    name.setText(definition.name());
    description.setText(definition.description());
    behavior.setValue(definition.behaviorUrn());
    behavior.getEditor().setText(definition.behaviorUrn());
    var template = definition.template();
    persistence.setValue(template == null ? definition.persistence() : Persistence.EXPLICIT_ACTION);
    Integer minutes = template == null ? definition.idleTimeoutMinutes() : template.idleTimeoutMinutes();
    timeout.setText(minutes == null ? "60" : minutes.toString());
    users.setText(template == null ? "" : String.join("\n", template.persistentUsers()));
    groups.setText(template == null ? "" : String.join("\n", template.persistentGroups()));
    mode.setValue(template == null ? DIRECT : template.hierarchical() ? HIERARCHICAL : TEMPLATE);
  }

  DigitalTwinDefinition definition() {
    if (DISABLED.equals(mode.getValue())) return null;
    var policy = persistence.getValue();
    var projects = Arrays.stream(dependencies.getText().split("[\\s,]+")).filter(s -> !s.isEmpty()).toList();
    if (isTemplate()) {
      return new DigitalTwinDefinition(name.getText(), description.getText(), behavior.getEditor().getText(),
          null, null, new DigitalTwinDefinition.Template(minutes(), principals(users), principals(groups),
              HIERARCHICAL.equals(mode.getValue())), null, projects);
    }
    return new DigitalTwinDefinition(name.getText(), description.getText(), behavior.getEditor().getText(),
        policy, usesTimeout(policy) ? minutes() : null, null, null, projects);
  }

  void previewStatus(String text, boolean pending) {
    result.setText(text);
    check.setDisable(pending);
  }

  private Integer minutes() {
    try {
      return Integer.valueOf(timeout.getText().strip());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Enter a positive idle timeout in whole minutes.");
    }
  }

  private static List<String> principals(TextArea field) {
    return Arrays.stream(field.getText().split("[\\r\\n,]")).map(String::strip).filter(s -> !s.isEmpty()).toList();
  }

  private boolean isTemplate() {
    return TEMPLATE.equals(mode.getValue()) || HIERARCHICAL.equals(mode.getValue());
  }

  private void modeChanged() {
    boolean template = isTemplate();
    modeHelp.setText(HIERARCHICAL.equals(mode.getValue())
        ? "Visitors can read current and future observations, values and events from the live parent. Sandbox changes stay private."
        : "Run initialization separately for each visitor.");
    modeHelp.setManaged(template);
    modeHelp.setVisible(template);
    show(fields, !DISABLED.equals(mode.getValue()));
    show(persistenceField, !template);
    show(timeoutField, template || usesTimeout(persistence.getValue()));
    show(grants, template);
  }

  private static boolean usesTimeout(Persistence policy) {
    return policy == Persistence.IDLE_TIMEOUT || policy == Persistence.REINITIALIZED_ON_TIMEOUT;
  }

  private static VBox field(String title, javafx.scene.control.Control control) {
    var label = new Label(title);
    label.setLabelFor(control);
    return new VBox(3, label, control);
  }

  private static void show(VBox node, boolean visible) {
    node.setManaged(visible);
    node.setVisible(visible);
  }
}
