package dev.nthings.site.diagram;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.elk.alg.layered.options.LayeredOptions;
import org.eclipse.elk.core.RecursiveGraphLayoutEngine;
import org.eclipse.elk.core.math.ElkPadding;
import org.eclipse.elk.core.options.CoreOptions;
import org.eclipse.elk.core.options.Direction;
import org.eclipse.elk.core.options.EdgeLabelPlacement;
import org.eclipse.elk.core.options.EdgeRouting;
import org.eclipse.elk.core.options.HierarchyHandling;
import org.eclipse.elk.core.util.BasicProgressMonitor;
import org.eclipse.elk.graph.ElkEdge;
import org.eclipse.elk.graph.ElkNode;
import org.eclipse.elk.graph.util.ElkGraphUtil;

/// Where everything in a [Graph] goes, from ELK's layered layout.
record Layout(
    double width,
    double height,
    Map<String, Box> nodes,
    Map<String, Box> groups,
    List<Wire> wires) {

  record Box(double x, double y, double width, double height) {}

  record Point(double x, double y) {}

  /// The route of `edge` and the top left corner of its label.
  record Wire(Graph.Edge edge, List<Point> route, Point label) {}

  static Layout of(Graph graph, boolean horizontal) {
    var root = ElkGraphUtil.createGraph();
    root.setProperty(CoreOptions.ALGORITHM, LayeredOptions.ALGORITHM_ID);
    root.setProperty(
        CoreOptions.DIRECTION,
        horizontal
            ? graph.reversed ? Direction.LEFT : Direction.RIGHT
            : graph.reversed ? Direction.UP : Direction.DOWN);
    root.setProperty(CoreOptions.EDGE_ROUTING, EdgeRouting.ORTHOGONAL);
    root.setProperty(CoreOptions.HIERARCHY_HANDLING, HierarchyHandling.INCLUDE_CHILDREN);
    root.setProperty(CoreOptions.PADDING, new ElkPadding(8));
    root.setProperty(CoreOptions.SPACING_NODE_NODE, 24.0);
    root.setProperty(LayeredOptions.SPACING_NODE_NODE_BETWEEN_LAYERS, 44.0);
    root.setProperty(LayeredOptions.SPACING_EDGE_NODE, 20.0);
    root.setProperty(LayeredOptions.SPACING_EDGE_EDGE, 14.0);
    root.setProperty(LayeredOptions.SPACING_EDGE_EDGE_BETWEEN_LAYERS, 14.0);
    root.setProperty(LayeredOptions.SPACING_EDGE_NODE_BETWEEN_LAYERS, 18.0);
    root.setProperty(CoreOptions.SPACING_EDGE_LABEL, 5.0);

    var groups = new HashMap<String, ElkNode>();
    graph.groups.forEach((id, label) -> {
      var group = ElkGraphUtil.createNode(root);
      group.setProperty(CoreOptions.PADDING, new ElkPadding(40, 18, 18, 18));
      groups.put(id, group);
    });
    var nodes = new HashMap<String, ElkNode>();
    for (var node : graph.nodes.values()) {
      var parent = node.group == null ? root : groups.getOrDefault(node.group, root);
      var placed = ElkGraphUtil.createNode(parent);
      var lines = node.lines();
      switch (node.shape) {
        case START, END -> placed.setDimensions(18, 18);
        case DECISION ->
            placed.setDimensions(
                Math.ceil(Lettering.width(lines)) + 52, lines.size() * Lettering.LINE + 22);
        case BOX, NOTE ->
            placed.setDimensions(
                Math.ceil(Lettering.width(lines)) + 28, lines.size() * Lettering.LINE + 18);
      }
      nodes.put(node.id, placed);
    }
    var edges = new HashMap<Graph.Edge, ElkEdge>();
    for (var edge : graph.edges) {
      var wire = ElkGraphUtil.createSimpleEdge(nodes.get(edge.from()), nodes.get(edge.to()));
      if (!edge.label().isEmpty()) {
        var lines = List.of(edge.label().split("\n"));
        var label = ElkGraphUtil.createLabel(edge.label(), wire);
        label.setDimensions(Math.ceil(Lettering.width(lines)) + 8, lines.size() * Lettering.LINE);
        label.setProperty(CoreOptions.EDGE_LABELS_PLACEMENT, EdgeLabelPlacement.CENTER);
        label.setProperty(CoreOptions.EDGE_LABELS_INLINE, horizontal);
      }
      edges.put(edge, wire);
    }
    new RecursiveGraphLayoutEngine().layout(root, new BasicProgressMonitor());

    var boxes = new HashMap<String, Box>();
    nodes.forEach((id, node) -> boxes.put(id, box(node)));
    var frames = new HashMap<String, Box>();
    groups.forEach((id, group) -> frames.put(id, box(group)));
    var wires = new ArrayList<Wire>();
    for (var edge : graph.edges) {
      var wire = edges.get(edge);
      var origin = origin(wire.getContainingNode());
      var section = wire.getSections().getFirst();
      var route = new ArrayList<Point>();
      route.add(new Point(origin.x() + section.getStartX(), origin.y() + section.getStartY()));
      section
          .getBendPoints()
          .forEach(
              bend -> route.add(new Point(origin.x() + bend.getX(), origin.y() + bend.getY())));
      route.add(new Point(origin.x() + section.getEndX(), origin.y() + section.getEndY()));
      var label =
          wire.getLabels().isEmpty()
              ? origin
              : new Point(
                  origin.x() + wire.getLabels().getFirst().getX(),
                  origin.y() + wire.getLabels().getFirst().getY());
      wires.add(new Wire(edge, route, label));
    }
    return new Layout(root.getWidth(), root.getHeight(), boxes, frames, wires);
  }

  private static Box box(ElkNode node) {
    var origin = origin(node.getParent());
    return new Box(
        origin.x() + node.getX(), origin.y() + node.getY(), node.getWidth(), node.getHeight());
  }

  /// The position of the inside of `container` in the drawing.
  private static Point origin(ElkNode container) {
    var x = 0.0;
    var y = 0.0;
    for (var node = container; node != null && node.getParent() != null; node = node.getParent()) {
      x += node.getX();
      y += node.getY();
    }
    return new Point(x, y);
  }
}
