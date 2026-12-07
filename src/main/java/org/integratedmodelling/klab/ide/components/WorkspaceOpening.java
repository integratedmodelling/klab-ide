package org.integratedmodelling.klab.ide.components;

import java.util.*;
import java.util.function.BooleanSupplier;
import org.integratedmodelling.klab.api.knowledge.KlabAsset;
import org.integratedmodelling.klab.api.knowledge.organization.Workspace;
import org.integratedmodelling.klab.api.scope.UserScope;
import org.integratedmodelling.klab.api.services.ResourcesService;
import org.integratedmodelling.klab.api.services.ResourcesService.ProjectEditingLock;
import org.integratedmodelling.klab.api.services.ResourcesService.ProjectLockAction;
import org.integratedmodelling.klab.api.services.ResourcesService.ProjectLockRequest;
import org.integratedmodelling.klab.modeler.model.NavigableWorkspace;

/** Service calls and navigable-model preparation only; no JavaFX nodes are created here. */
final class WorkspaceOpening {
  private WorkspaceOpening() {}

  static NavigableWorkspace retrieve(ResourcesService service, String urn, UserScope user) {
    var workspace = service.retrieve(urn, Workspace.class, user);
    if (workspace == null || !Objects.equals(urn, workspace.getUrn()))
      throw new IllegalStateException("Resources did not return the requested workspace: " + urn);
    return new NavigableWorkspace(workspace);
  }

  record Prepared(NavigableWorkspace workspace, Access access) {}

  static Prepared prepare(ResourcesService service, String urn, UserScope user,
      BooleanSupplier cancelled) {
    var workspace = retrieve(service, urn, user);
    var access = access(service, urn, workspace.getProjects().stream().map(project -> project.getUrn()).toList(),
        user, cancelled);
    return new Prepared(workspace, access);
  }

  record WorkflowTarget(KlabAsset.KnowledgeClass type, String urn) {}

  record Access(Map<WorkflowTarget, List<String>> workflowIds, Set<String> lockedProjects, List<String> failures,
                Map<String, ProjectEditingLock> projectLocks) {
  }

  static Access access(ResourcesService service, String workspace, List<String> projects, UserScope user,
      BooleanSupplier cancelled) {
    var locked = new HashSet<String>();
    var failures = new ArrayList<String>();
    if (cancelled.getAsBoolean()) return new Access(Map.of(), Set.of(), List.of(), Map.of());
    var workflowIds = new HashMap<WorkflowTarget, List<String>>();
    try {
      for (var flow : service.getFlows(false, user)) {
        var target = new WorkflowTarget(flow.getAssetType(), flow.getAssetUrn());
        workflowIds.computeIfAbsent(target, ignored -> new ArrayList<>()).add(flow.getId());
      }
    } catch (RuntimeException unavailable) {
      // Older services may not provide workflow discovery.
    }
    workflowIds.replaceAll((target, ids) -> ids.stream().distinct().sorted().toList());
    var projectLocks = new HashMap<String, ProjectEditingLock>();
    var action = service.isLocal() ? ProjectLockAction.ACQUIRE : ProjectLockAction.STATUS;
    for (var project : projects) {
      if (cancelled.getAsBoolean()) break;
      try {
        var lock = service.projectEditingLock(new ProjectLockRequest(workspace, project, action), user);
        if (lock != null) {
          projectLocks.put(project, lock);
          if (lock.editable()) locked.add(project);
        }
      } catch (RuntimeException error) {
        failures.add("Unable to prepare project " + project + ": " + error.getMessage());
      }
    }
    // Existing project locks are scope-owned and may predate this editor. Do not unlock them
    // merely because a late response is discarded; that would change another editor's access.
    return new Access(Map.copyOf(workflowIds), Set.copyOf(locked), List.copyOf(failures), Map.copyOf(projectLocks));
  }
}
