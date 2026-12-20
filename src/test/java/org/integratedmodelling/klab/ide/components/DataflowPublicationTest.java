package org.integratedmodelling.klab.ide.components;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import org.integratedmodelling.klab.api.data.Metadata;
import org.integratedmodelling.klab.api.data.Version;
import org.integratedmodelling.klab.api.knowledge.Resource;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.resources.ResourceSet;
import org.integratedmodelling.klab.api.services.resources.impl.ResourceImpl;
import org.integratedmodelling.klab.api.services.runtime.DataflowExport;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DataflowPublicationTest {
  private final DataflowExport snapshot = new DataflowExport(
      "dataflow demo version 1.0 mode replay;", "old:individuals:test.tanzania:Ruaha",
      Map.of(Metadata.DC_CREATOR, "alice", Metadata.DC_SOURCE, "old",
          "reconstruction.activities", "6", "reconstruction.snapshot", "opaque"));

  @Test void defaultsUseTheSubmittedIdentityAndExcludeGraphCoordinates() {
    var name = DataflowPublication.defaults(snapshot);
    assertEquals("test.tanzania", name.namespace());
    assertEquals("ruaha_dataflow", name.id());
    assertTrue(name.valid());
    assertFalse(new DataflowPublication.Name("bad:name", "x").valid());
    assertFalse(new DataflowPublication.Name("demo", "a#output=b").valid());
    assertEquals(new DataflowPublication.Name("dataflows", "test_area_dataflow"),
        DataflowPublication.defaults(new DataflowExport("source", null, Map.of("reconstruction.name", "Test Area"))));
  }

  @Test void localOnlyCreatePreservesOriginalOwnershipAndUsesAuthoritativeResult() {
    var user = mock(UserScope.class, RETURNS_DEEP_STUBS);
    when(user.getUser().getUsername()).thenReturn("bob");
    var local = mock(ResourcesService.class, RETURNS_DEEP_STUBS);
    var remote = mock(ResourcesService.class);
    when(user.getServices(ResourcesService.class)).thenReturn(List.of(remote, local));
    when(local.serviceId()).thenReturn("instance-id");
    when(local.serviceName()).thenReturn("resources.one");
    when(local.isLocal()).thenReturn(true);
    when(local.status().isAvailable()).thenReturn(true);
    assertNull(DataflowPublication.local(user));
    var name = DataflowPublication.defaults(snapshot);
    assertThrows(IllegalStateException.class, () -> DataflowPublication.submit(remote, user, snapshot, name));
    verify(remote, never()).submit(any(), any(), any());
    when(local.status().isOperational()).thenReturn(true);
    assertSame(local, DataflowPublication.local(user));
    var set = new ResourceSet();
    var created = new ResourceSet.Resource();
    created.setResourceUrn("resources.one:bob:test.tanzania:accepted");
    set.getResources().add(created);
    when(local.submit(any(Resource.class), eq(ResourcesService.SubmissionMode.ADD), same(user)))
        .thenReturn(List.of(set)).thenReturn(List.of(ResourceSet.empty()));
    assertEquals(created.getResourceUrn(), DataflowPublication.submit(local, user, snapshot, name));
    var capture = ArgumentCaptor.forClass(Resource.class);
    verify(local).submit(capture.capture(), eq(ResourcesService.SubmissionMode.ADD), same(user));
    var resource = capture.getValue();
    assertEquals("resources.one:bob:test.tanzania:ruaha_dataflow", resource.getUrn());
    assertEquals("instance-id", resource.getServiceId());
    assertEquals("dataflow", resource.getAdapterType());
    assertEquals(snapshot.source(), resource.getParameters().get("source"));
    snapshot.metadata().forEach((key, value) -> assertEquals(value, resource.getMetadata().get(key)));
    assertEquals("alice", resource.getMetadata().get(Metadata.DC_ORIGINATOR));
    assertEquals("bob", resource.getMetadata().get(Metadata.DC_CONTRIBUTOR));
    assertThrows(IllegalStateException.class, () -> DataflowPublication.submit(local, user, snapshot, name));
    when(local.status().isAvailable()).thenReturn(false);
    assertNull(DataflowPublication.local(user));
    assertThrows(IllegalStateException.class, () -> DataflowPublication.submit(local, user, snapshot, name));
    verify(local, times(2)).submit(any(), any(), any());
  }

  @Test void replacementUsesOriginalCatalogAndRetainsCurationOnFailureAndRetry() {
    var user = mock(UserScope.class, RETURNS_DEEP_STUBS);
    when(user.getUser().getUsername()).thenReturn("bob");
    var local = mock(ResourcesService.class, RETURNS_DEEP_STUBS);
    when(local.serviceId()).thenReturn("original");
    when(local.isLocal()).thenReturn(true);
    when(local.status().isAvailable()).thenReturn(true);
    when(local.status().isOperational()).thenReturn(true);
    var other = mock(ResourcesService.class, RETURNS_DEEP_STUBS);
    when(other.serviceId()).thenReturn("different");
    when(other.isLocal()).thenReturn(true);
    when(other.status().isAvailable()).thenReturn(true);
    when(other.status().isOperational()).thenReturn(true);
    when(user.getServices(ResourcesService.class)).thenReturn(List.of(other, local));
    var target = new DataflowPublication.Published("original", "resources.one:bob:custom:accepted");
    assertSame(local, target.service(user));
    assertThrows(IllegalStateException.class, () -> target.update(other, user, snapshot));
    verify(other, never()).submit(any(), any(), any());
    var current = new ResourceImpl();
    current.setUrn(target.urn());
    current.setLocalName("accepted");
    current.setAdapterType("dataflow");
    current.setVersion(Version.create("1.0.0"));
    current.getParameters().put("source", "original");
    current.getParameters().put("output", "slope");
    current.getParameters().put("slope_detail", 5);
    current.getMetadata().put(Metadata.DC_LABEL, "Curated");
    current.getMetadata().put("reconstruction.root.9.urn", "stale");
    current.getMetadata().put("dataflow.output.before.observable", "old");
    doReturn(current).when(local).retrieve(target.urn(), Resource.class, user);
    var result = new ResourceSet();
    var stored = new ResourceSet.Resource();
    stored.setResourceUrn(target.urn());
    result.getResources().add(stored);
    when(local.submit(any(Resource.class), eq(ResourcesService.SubmissionMode.REPLACE), same(user)))
        .thenReturn(List.of(ResourceSet.empty())).thenReturn(List.of(result));
    assertThrows(IllegalStateException.class, () -> target.update(local, user, snapshot));
    assertEquals("original", current.getParameters().get("source"));
    assertEquals(target.urn(), target.update(local, user, snapshot));
    var capture = ArgumentCaptor.forClass(Resource.class);
    verify(local, times(2)).submit(capture.capture(), eq(ResourcesService.SubmissionMode.REPLACE), same(user));
    var updated = capture.getValue();
    assertEquals(current.getVersion(), updated.getVersion());
    assertEquals(target.urn(), updated.getUrn());
    assertEquals("accepted", updated.getLocalName());
    assertEquals("Curated", updated.getMetadata().get(Metadata.DC_LABEL));
    assertFalse(updated.getMetadata().containsKey("reconstruction.root.9.urn"));
    assertFalse(updated.getMetadata().containsKey("dataflow.output.before.observable"));
    assertEquals("6", updated.getMetadata().get("reconstruction.activities"));
    assertEquals(snapshot.source(), updated.getParameters().get("source"));
    assertEquals("slope", updated.getParameters().get("output"));
    assertEquals(5, updated.getParameters().get("slope_detail"));
    when(local.status().isAvailable()).thenReturn(false);
    assertNull(target.service(user));
  }
}
