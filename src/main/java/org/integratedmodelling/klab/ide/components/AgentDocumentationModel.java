package org.integratedmodelling.klab.ide.components;

import java.util.Locale;
import org.integratedmodelling.klab.api.collections.DomainObject;
import org.integratedmodelling.klab.api.documentation.FixtureDocumentation;

/** Toolkit-independent schema, search support, and mock source for agent documentation. */
public final class AgentDocumentationModel {

  public static final String AGENT = FixtureDocumentation.Kind.AGENT.type();
  public static final String DOCUMENTATION = "documentation";
  public static final String MARKDOWN = FixtureDocumentation.MARKDOWN;
  public static final String SYNTAX = FixtureDocumentation.SYNTAX;

  private AgentDocumentationModel() {}

  public static boolean matches(String query, DomainObject object) {
    if (object == null || query == null || query.isBlank()) {
      return false;
    }
    return searchableText(object).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
  }

  static DomainObject documentationNode(DomainObject verb) {
    return DomainObject.create(
        DomainObject.TYPE,
        DOCUMENTATION,
        DomainObject.NAME,
        verb.name(),
        MARKDOWN,
        verb.get(MARKDOWN, String.class),
        "searchText",
        searchableText(verb));
  }

  private static String searchableText(DomainObject object) {
    return String.join(
        " ",
        text(object.type()),
        text(object.name()),
        text(object.label()),
        text(object.urn()),
        text(object.description()),
        text(object.get(SYNTAX)),
        text(object.get(FixtureDocumentation.COMPONENT)),
        text(object.get(FixtureDocumentation.SERVICE_IDS)),
        text(object.get(MARKDOWN)),
        text(object.get("aliases")),
        text(object.get("searchText")));
  }

  private static String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }

}
