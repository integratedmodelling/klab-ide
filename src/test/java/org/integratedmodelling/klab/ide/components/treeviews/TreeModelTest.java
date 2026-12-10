package org.integratedmodelling.klab.ide.components.treeviews;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.integratedmodelling.common.services.client.digitaltwin.ClientKnowledgeGraph;
import org.integratedmodelling.klab.api.data.RuntimeAsset;
import org.integratedmodelling.klab.api.digitaltwin.GraphModel;
import org.integratedmodelling.klab.api.knowledge.observation.impl.ObservationImpl;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.junit.jupiter.api.Test;

class TreeModelTest {
  @Test
  void loadedChildrenBelowPrefillDepthKeepTheirIdentityForSelection() {
    var parent = RuntimeAsset.CONTEXT_ASSET;
    var observation = new ObservationImpl();
    observation.setId(1);
    var relationship = GraphModel.Relationship.HAS_CHILD;
    var graph = new DefaultDirectedGraph<RuntimeAsset, ClientKnowledgeGraph.Relationship>(
        ClientKnowledgeGraph.Relationship.class);
    graph.addVertex(parent);
    graph.addVertex(observation);
    graph.addEdge(parent, observation, new ClientKnowledgeGraph.Relationship(
        relationship, parent.getId(), observation.getId(), Map.of()));

    var item = new TreeModel.AssetTreeItem(parent, graph, false,
        Set.of(RuntimeAsset.Type.OBSERVATION), Set.of(relationship),
        new AtomicReference<>(), null, -1, null);
    assertTrue(item.getLoadedChildren().isEmpty());

    var loaded = item.getChildren().getFirst();
    assertSame(observation, loaded.getValue());
    assertSame(loaded, item.getLoadedChildren().getFirst());
    assertSame(loaded, item.getChildren().getFirst());
  }

  @Test
  void agentsAreOnlyShownAfterExplicitSubmission() {
    var concept = new org.integratedmodelling.common.knowledge.ConceptImpl();
    concept.setType(java.util.Set.of(org.integratedmodelling.klab.api.knowledge.SemanticType.AGENT));
    var observable = new org.integratedmodelling.common.knowledge.ObservableImpl();
    observable.setSemantics(concept);
    var agent = new ObservationImpl(); agent.setObservable(observable); agent.setId(99);
    assertFalse(TreeModel.visibleInObservationTree(agent));
    agent.getMetadata().put(org.integratedmodelling.klab.api.knowledge.DefaultObserver.AUTOMATIC, true);
    assertFalse(TreeModel.visibleInObservationTree(agent));
    agent.getMetadata().put(org.integratedmodelling.klab.api.knowledge.DefaultObserver.EXPLICIT, true);
    assertTrue(TreeModel.visibleInObservationTree(agent));
    concept.setType(java.util.Set.of(org.integratedmodelling.klab.api.knowledge.SemanticType.SUBJECT));
    agent.getMetadata().clear();
    assertTrue(TreeModel.visibleInObservationTree(agent));
  }


  @Test
  void unresolvedAndQueryAssetsAreNeverGraphAddressable() {
    var unresolved = new ObservationImpl();
    unresolved.setId(-1);
    var query = new ObservationImpl();
    query.setId(0);
    var resolved = new ObservationImpl();
    resolved.setId(1);

    assertFalse(TreeModel.isKnowledgeGraphAsset(unresolved));
    assertFalse(TreeModel.isKnowledgeGraphAsset(query));
    assertTrue(TreeModel.isKnowledgeGraphAsset(resolved));
    assertTrue(TreeModel.isKnowledgeGraphAsset(RuntimeAsset.CONTEXT_ASSET));
  }

  @Test
  void hierarchyAndMembershipAreOnlyTraversedFromTheirSource() {
    assertTrue(
        TreeModel.followsPreferredDirection(
            GraphModel.Relationship.HAS_CHILD, GraphModel.Relationship.Direction.OUTGOING));
    assertFalse(
        TreeModel.followsPreferredDirection(
            GraphModel.Relationship.HAS_CHILD, GraphModel.Relationship.Direction.INCOMING));
    assertTrue(
        TreeModel.followsPreferredDirection(
            GraphModel.Relationship.HAS_MEMBER, GraphModel.Relationship.Direction.OUTGOING));
    assertFalse(
        TreeModel.followsPreferredDirection(
            GraphModel.Relationship.HAS_MEMBER, GraphModel.Relationship.Direction.INCOMING));
  }

  @Test
  void passiveRelationshipsAreTraversedFromTheirTarget() {
    assertTrue(
        TreeModel.followsPreferredDirection(
            GraphModel.Relationship.AFFECTS, GraphModel.Relationship.Direction.INCOMING));
    assertFalse(
        TreeModel.followsPreferredDirection(
            GraphModel.Relationship.AFFECTS, GraphModel.Relationship.Direction.OUTGOING));
  }

  @Test
  void graphExplorationCanFollowBothPhysicalDirections() {
    assertTrue(
        TreeModel.includesTraversal(
            GraphModel.Relationship.HAS_MEMBER,
            GraphModel.Relationship.Direction.INCOMING,
            true));
    assertTrue(
        TreeModel.includesTraversal(
            GraphModel.Relationship.CONTEXTUALIZED_BY,
            GraphModel.Relationship.Direction.OUTGOING,
            true));
  }
}
