package org.integratedmodelling.klab.ide.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.integratedmodelling.klab.api.collections.DomainObject;
import org.integratedmodelling.klab.api.documentation.FixtureDocumentation;
import static org.integratedmodelling.klab.api.documentation.FixtureDocumentation.*;

class AgentDocumentationViewTest {

  @Test
  void mockDocumentsAgentsAndTheirVerbsUsingTheServiceBeanShape() {
    var documentation = documentation();

    assertEquals(FixtureDocumentation.CATALOG, documentation.type());
    assertEquals(2, documentation.getChildren().size());
    assertTrue(
        documentation.getChildren().stream()
            .allMatch(agent -> AgentDocumentationModel.AGENT.equals(agent.type())));
    assertTrue(
        documentation.getChildren().stream()
            .flatMap(agent -> agent.getChildren().stream())
            .allMatch(
                verb ->
                    FixtureDocumentation.Kind.VERB.type().equals(verb.type())
                        && verb.get(AgentDocumentationModel.MARKDOWN) != null
                        && verb.get(AgentDocumentationModel.SYNTAX) != null));
  }

  @Test
  void searchMatchesAgentAndVerbMetadataCaseInsensitively() {
    var documentation = documentation();
    var runtime = documentation.getChildren().getFirst();
    var observe = runtime.getChildren().getFirst();

    assertTrue(AgentDocumentationModel.matches("RUNTIME", runtime));
    assertTrue(AgentDocumentationModel.matches("contextualize", observe));
    assertTrue(AgentDocumentationModel.matches("within geometry", observe));
    assertFalse(AgentDocumentationModel.matches("unrelated", observe));
  }
  private static DomainObject documentation() {
    var observe =
        DomainObject.create(
            DomainObject.TYPE,
            Kind.VERB.type(),
            DomainObject.NAME,
            "observe",
            DomainObject.LABEL,
            "Observe",
            DomainObject.URN,
            "klab.runtime.observe",
            DomainObject.DESCRIPTION,
            "Submit an observable and return the resulting observation.",
            SYNTAX,
            "observe observable [within geometry]",
            "aliases",
            "resolve contextualize",
            "since",
            "1.0",
            MARKDOWN,
            "## observe\nSubmits an observable to the current context.\n\n"
                + "### Parameters\n- `observable`: observable URN or declaration\n"
                + "- `within`: optional geometry\n\n### Returns\n\nThe resolved observation.");
    var emit =
        DomainObject.create(
            DomainObject.TYPE,
            Kind.VERB.type(),
            DomainObject.NAME,
            "emit",
            DomainObject.LABEL,
            "Emit event",
            DomainObject.URN,
            "klab.runtime.emit",
            DomainObject.DESCRIPTION,
            "Send an event through the agent communication channel.",
            SYNTAX,
            "emit event [with payload]",
            "aliases",
            "send publish",
            "since",
            "1.0",
            MARKDOWN,
            "## emit\n\nPublishes an event from the active agent.\n\n"
                + "### Example\n\n```kactors\nemit observation_ready with result\n```");
    var runtimeAgent =
        DomainObject.create(
            DomainObject.TYPE,
            Kind.AGENT.type(),
            DomainObject.NAME,
            "Runtime agent",
            DomainObject.LABEL,
            "Runtime",
            DomainObject.URN,
            "klab.runtime",
            DomainObject.DESCRIPTION,
            "Core verbs available to behaviors running in a runtime scope.",
            "serviceId",
            "runtime",
            "javaClass",
            "org.integratedmodelling.klab.runtime.RuntimeAgent",
            observe,
            emit);

    var log =
        DomainObject.create(
            DomainObject.TYPE,
            Kind.VERB.type(),
            DomainObject.NAME,
            "log",
            DomainObject.LABEL,
            "Log message",
            DomainObject.URN,
            "klab.system.log",
            DomainObject.DESCRIPTION,
            "Write a structured message to the execution log.",
            SYNTAX,
            "log message [as level]",
            "aliases",
            "info warn error",
            "since",
            "1.0",
            MARKDOWN,
            "## log\nWrites a message using the requested severity.\n"
                + "Supported levels are `debug`, `info`, `warning`, and `error`.");
    var systemAgent =
        DomainObject.create(
            DomainObject.TYPE,
            Kind.AGENT.type(),
            DomainObject.NAME,
            "System agent",
            DomainObject.LABEL,
            "System",
            DomainObject.URN,
            "klab.system",
            DomainObject.DESCRIPTION,
            "General system and diagnostic verbs.",
            "serviceId",
            "runtime",
            "javaClass",
            "org.integratedmodelling.klab.runtime.SystemAgent",
            log);

    return DomainObject.create(
        DomainObject.TYPE,
        CATALOG,
        DomainObject.NAME,
        "Agent documentation",
        DomainObject.DESCRIPTION,
        "Documentation advertised by connected services",
        runtimeAgent,
        systemAgent);
  }
}
