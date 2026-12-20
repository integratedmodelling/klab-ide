package org.integratedmodelling.klab.ide.components;

import java.util.Locale;
import org.integratedmodelling.klab.api.data.Metadata;
import org.integratedmodelling.klab.api.data.Version;
import org.integratedmodelling.klab.api.geometry.Geometry;
import org.integratedmodelling.klab.api.knowledge.Artifact;
import org.integratedmodelling.klab.api.knowledge.Resource;
import org.integratedmodelling.klab.api.knowledge.observation.impl.ObservationImpl;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.resources.impl.ResourceImpl;
import org.integratedmodelling.klab.api.services.runtime.DataflowExport;
import org.integratedmodelling.klab.api.utils.Utils;

/** Local publication and replacement. Remote publication is the Resource editor's workflow. */
final class DataflowPublication {
  private DataflowPublication() {}

  /** Keep the authoritative identity even if the twin or the default Resources service changes. */
  record Published(String serviceId, String urn) {
    ResourcesService service(UserScope user) {
      return user == null ? null : user.getServices(ResourcesService.class).stream()
          .filter(candidate -> serviceId.equals(candidate.serviceId()))
          .filter(DataflowPublication::available).findFirst().orElse(null);
    }

    String update(ResourcesService service, UserScope user, DataflowExport snapshot) {
      if (!available(service) || !serviceId.equals(service.serviceId()))
        throw new IllegalStateException("The original local Resources service is unavailable");
      // Include parameters, attachments and metadata added since the first publication.
      var current = service.retrieve(urn, Resource.class, user);
      if (current == null || !urn.equals(current.getUrn()) || !"dataflow".equals(current.getAdapterType()))
        throw new IllegalStateException("Cannot find the published dataflow " + urn);
      var resource = ResourceEditor.copy(current);
      // Resources preserves older history and rebuilds the interface from the new source.
      resource.getHistory().clear();
      resource.getInputs().clear();
      resource.getOutputs().clear();
      resource.getMetadata().keySet().removeIf(key ->
          key.startsWith("reconstruction.") || key.startsWith("dataflow."));
      return store(service, user, snapshot, resource, ResourcesService.SubmissionMode.REPLACE);
    }
  }

  record Name(String namespace, String id) {
    Name {
      namespace = namespace.strip().toLowerCase(Locale.ROOT);
      id = id.strip().toLowerCase(Locale.ROOT);
    }

    boolean valid() {
      return validPart(namespace) && validPart(id);
    }

    private static boolean validPart(String value) {
      return value.matches("[a-z][a-z0-9_-]*(\\.[a-z][a-z0-9_-]*)*");
    }

    String urn(ResourcesService service, UserScope user) {
      // The Resource editor validates the first URN token against the catalog name.
      // The opaque service identifier belongs in the descriptor's serviceId field.
      var catalog = service.serviceName();
      if (catalog == null || catalog.isBlank()) throw new IllegalStateException("Local Resources has no catalog name");
      return catalog + ":"
          + Utils.Urns.sanitizeUrnComponent(user.getUser().getUsername()) + ":" + namespace + ":" + id;
    }
  }

  static Name defaults(DataflowExport snapshot) {
    String identity = ObservationImpl.logicalUrn(snapshot.submission());
    if (identity == null || identity.isBlank()) identity = snapshot.metadata().get("reconstruction.name");
    if (identity == null || identity.isBlank()) identity = "twin";
    int separator = identity.lastIndexOf(':');
    String namespace = separator > 0 ? identity.substring(0, separator) : "dataflows";
    String id = identity.substring(separator + 1);
    return new Name(Utils.Urns.sanitizeUrnComponent(namespace),
        Utils.Urns.sanitizeUrnComponent(id) + "_dataflow");
  }

  static boolean available(ResourcesService service) {
    if (service == null || !service.isLocal()) return false;
    var status = service.status();
    return status != null && status.isAvailable() && status.isOperational();
  }

  static ResourcesService local(UserScope user) {
    return user == null ? null : user.getServices(ResourcesService.class).stream()
        .filter(DataflowPublication::available).findFirst().orElse(null);
  }

  static String submit(ResourcesService service, UserScope user, DataflowExport snapshot, Name name) {
    if (!name.valid()) throw new IllegalArgumentException("Invalid namespace or resource ID");
    if (!available(service)) throw new IllegalStateException("Local Resources is unavailable");
    var resource = new ResourceImpl();
    resource.setUrn(name.urn(service, user));
    resource.setLocalName(name.id());
    resource.setAdapterType("dataflow");
    resource.setVersion(Version.create("1.0.0"));
    resource.setType(Artifact.Type.VALUE);
    resource.setGeometry(Geometry.UNIVERSAL);
    resource.getMetadata().put(Metadata.DC_LABEL, name.id());
    resource.getMetadata().put(Metadata.DC_DESCRIPTION, "Portable reconstruction of "
        + snapshot.metadata().getOrDefault("reconstruction.name", name.id()));
    return store(service, user, snapshot, resource, ResourcesService.SubmissionMode.ADD);
  }

  private static String store(ResourcesService service, UserScope user, DataflowExport snapshot,
      ResourceImpl resource, ResourcesService.SubmissionMode mode) {
    resource.setServiceId(service.serviceId());
    resource.setTimestamp(System.currentTimeMillis());
    resource.getParameters().put("source", snapshot.source());
    var metadata = resource.getMetadata();
    metadata.putAll(snapshot.metadata());
    if (metadata.get(Metadata.DC_CREATOR) != null)
      metadata.put(Metadata.DC_ORIGINATOR, metadata.get(Metadata.DC_CREATOR));
    metadata.put(Metadata.DC_CONTRIBUTOR, user.getUser().getUsername());
    // LocalImport validates the program and adds the adapter's semantic output metadata.
    var result = service.submit(resource, mode, user);
    ResourceEditor.ensureSubmissionSucceeded(result);
    if (result == null || result.stream().noneMatch(set -> set != null
        && set.getResources() != null && !set.getResources().isEmpty()))
      throw new IllegalStateException(mode == ResourcesService.SubmissionMode.ADD
          ? "No resource was created. Choose an unused namespace and ID."
          : "The local resource was not updated.");
    return ResourceEditor.authoritativeUrn(result);
  }
}
