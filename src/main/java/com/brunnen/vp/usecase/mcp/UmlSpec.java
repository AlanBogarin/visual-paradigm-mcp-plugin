package com.brunnen.vp.usecase.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Validated semantic UML input and measured layout, independent of the VP runtime. */
final class UmlSpec {
  final String type;
  final String name;
  final String title;
  final String output;
  final JsonObject source;
  final int font;
  final int scale;
  final int laneWidth;
  int width;
  int height;
  final Map<String, Node> nodes = new LinkedHashMap<>();
  final List<Edge> edges = new ArrayList<>();
  final List<JsonObject> partitions = new ArrayList<>();
  final List<Activation> activations = new ArrayList<>();
  final List<String> warnings = new ArrayList<>();

  UmlSpec(String type, JsonObject input) {
    validate(input, schema(type), "spec");
    this.type = type;
    source = input.deepCopy();
    name = text(input, "name");
    title = input.has("title") ? text(input, "title") : name;
    output = text(input, "output");
    font = number(input, "fontSize", 16);
    scale = number(input, "scale", 2);
    laneWidth = number(input, "laneWidth", 400);
    for (JsonElement p : array(input, "partitions")) {
      JsonObject partition = p.getAsJsonObject();
      if (partitions.stream().anyMatch(v -> text(v, "id").equals(text(partition, "id")))) {
        throw new IllegalArgumentException("Duplicate partition id.");
      }
      partitions.add(partition);
    }
    int index = 0;
    for (JsonElement value : array(input, "nodes")) {
      Node n = new Node(value.getAsJsonObject(), index++);
      if (nodes.putIfAbsent(n.id, n) != null) {
        throw new IllegalArgumentException("Duplicate node id: " + n.id);
      }
    }
    index = 0;
    Set<String> edgeIds = new HashSet<>();
    for (JsonElement value : array(input, "edges")) {
      Edge e = new Edge(value.getAsJsonObject(), index++);
      if (!edgeIds.add(e.id) || !nodes.containsKey(e.from) || !nodes.containsKey(e.to)) {
        throw new IllegalArgumentException("Duplicate edge id or missing endpoint: " + e.id);
      }
      validateEdge(e);
      edges.add(e);
    }
    if ("sequence".equals(type)) {
      sequenceLayout(input);
    }
    int maxW = 600;
    int maxH = 400;
    for (Node n : nodes.values()) {
      maxW = Math.max(maxW, n.posX + n.nodeWidth + 80);
      maxH = Math.max(maxH, n.lifeEnd > 0 ? n.lifeEnd + 80 : n.posY + n.nodeHeight + 80);
    }
    for (Edge e : edges) {
      route(e);
      for (Point p : e.points) {
        maxW = Math.max(maxW, p.x + 80);
        maxH = Math.max(maxH, p.y + 80);
      }
    }
    if (!partitions.isEmpty()) {
      maxW = Math.max(maxW, 80 + partitions.size() * laneWidth);
    }
    width = number(input, "width", maxW);
    height = number(input, "height", maxH);
    if (width > 8192 || height > 8192 || (long) width * height * scale * scale > 32000000) {
      throw new IllegalArgumentException(
          "Canvas exceeds 8192 units or 32 million pixels; split the diagram.");
    }
    checkLayout();
    validateSpecifications();
  }

  static JsonObject schema(String type) {
    try (InputStream stream = UmlSpec.class.getResourceAsStream("/uml-schemas.json")) {
      if (stream == null) {
        throw new IllegalStateException("Missing UML schemas.");
      }
      JsonObject schemas =
          JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
              .getAsJsonObject();
      if (!schemas.has(type)) {
        throw new IllegalArgumentException("Unknown UML type: " + type);
      }
      return schemas.getAsJsonObject(type);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Cannot read UML schema.", e);
    }
  }

  private static void validate(JsonElement value, JsonObject schema, String path) {
    if (value == null || value.isJsonNull()) {
      throw new IllegalArgumentException(path + " must not be null.");
    }
    String type = schema.get("type").getAsString();
    boolean valid =
        "object".equals(type)
            ? value.isJsonObject()
            : "array".equals(type)
                ? value.isJsonArray()
                : "string".equals(type)
                    ? value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                    : "boolean".equals(type)
                        ? value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()
                        : value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    if (!valid) {
      throw new IllegalArgumentException(path + " must be " + type);
    }
    if (schema.has("enum") && !schema.getAsJsonArray("enum").contains(value)) {
      throw new IllegalArgumentException(path + " has an unsupported value: " + value);
    }
    if ("object".equals(type)) {
      JsonObject obj = value.getAsJsonObject();
      for (JsonElement required : array(schema, "required")) {
        if (!obj.has(required.getAsString())) {
          throw new IllegalArgumentException(path + " requires " + required.getAsString());
        }
      }
      JsonObject properties = schema.getAsJsonObject("properties");
      for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
        if (!properties.has(entry.getKey())) {
          throw new IllegalArgumentException("Unknown property: " + path + "." + entry.getKey());
        }
        validate(
            entry.getValue(),
            properties.getAsJsonObject(entry.getKey()),
            path + "." + entry.getKey());
      }
    } else if ("array".equals(type)) {
      int size = value.getAsJsonArray().size();
      if (size < number(schema, "minItems", 0) || size > number(schema, "maxItems", 10000)) {
        throw new IllegalArgumentException(path + " has an invalid number of items.");
      }
      for (JsonElement item : value.getAsJsonArray()) {
        validate(item, schema.getAsJsonObject("items"), path + "[]");
      }
    } else if ("string".equals(type)) {
      String s = value.getAsString();
      if (s.trim().length() < number(schema, "minLength", 0)
          || s.length() > number(schema, "maxLength", 16000)
          || (schema.has("pattern") && !s.matches(text(schema, "pattern")))) {
        throw new IllegalArgumentException(path + " is empty, too long or malformed.");
      }
    } else if ("integer".equals(type)) {
      try {
        int n = value.getAsBigDecimal().intValueExact();
        if (n < number(schema, "minimum", 0) || n > number(schema, "maximum", 8192)) {
          throw new ArithmeticException();
        }
      } catch (ArithmeticException e) {
        throw new IllegalArgumentException(path + " is outside its integer range.", e);
      }
    }
  }

  private void validateEdge(Edge e) {
    Node from = nodes.get(e.from);
    Node to = nodes.get(e.to);
    if ("class".equals(type)
            && !Set.of("association", "dependency", "generalization").contains(e.kind)
        || "activity".equals(type) && !"controlFlow".equals(e.kind)
        || "sequence".equals(type)
            && !Set.of("call", "async", "reply", "create", "delete").contains(e.kind)
        || "usecase".equals(type)
            && !Set.of("association", "include", "extend", "generalization").contains(e.kind)) {
      throw new IllegalArgumentException("Invalid relationship type for " + type + ": " + e.kind);
    }
    if ("usecase".equals(type)) {
      boolean valid =
          "association".equals(e.kind)
              ? "actor".equals(from.kind) && "usecase".equals(to.kind)
              : "generalization".equals(e.kind)
                  ? from.kind.equals(to.kind) && !"system".equals(from.kind)
                  : "usecase".equals(from.kind) && "usecase".equals(to.kind);
      if (!valid || from == to) {
        throw new IllegalArgumentException("Invalid use case relationship endpoints.");
      }
    }
    if ("activity".equals(type) && ("final".equals(from.kind) || "initial".equals(to.kind))) {
      throw new IllegalArgumentException(
          "Initial nodes cannot receive flows; final nodes cannot send flows.");
    }
  }

  private void sequenceLayout(JsonObject input) {
    Set<String> destroyed = new HashSet<>();
    Set<String> unborn = new HashSet<>();
    for (Edge e : edges) {
      if ("create".equals(e.kind) && !unborn.add(e.to)) {
        throw new IllegalArgumentException("A participant can be created only once.");
      }
    }
    for (Node n : nodes.values()) {
      n.lifeEnd = 280 + edges.size() * 80;
    }
    for (Edge e : edges) {
      if (destroyed.contains(e.from)
          || destroyed.contains(e.to)
          || unborn.contains(e.from)
          || unborn.contains(e.to) && !"create".equals(e.kind)) {
        throw new IllegalArgumentException("Message occurs outside participant lifetime: " + e.id);
      }
      if ("create".equals(e.kind)) {
        if (!"lifeline".equals(nodes.get(e.to).kind) || e.from.equals(e.to)) {
          throw new IllegalArgumentException("Create needs a different target lifeline.");
        }
        unborn.remove(e.to);
        nodes.get(e.to).posY = e.messageY - 30;
      }
      if ("delete".equals(e.kind)) {
        destroyed.add(e.to);
        nodes.get(e.to).lifeEnd = e.messageY + (e.from.equals(e.to) ? 26 : 0);
      }
    }
    Set<String> ids = new HashSet<>();
    for (JsonElement v : array(input, "activations")) {
      JsonObject a = v.getAsJsonObject();
      Activation activation =
          new Activation(
              text(a, "id"),
              text(a, "participantId"),
              number(a, "start", 1),
              number(a, "end", 1),
              number(a, "depth", 0));
      if (!ids.add(activation.id)
          || !nodes.containsKey(activation.participant)
          || activation.start > activation.end
          || activation.end > edges.size()) {
        throw new IllegalArgumentException("Invalid activation: " + activation.id);
      }
      Node n = nodes.get(activation.participant);
      if (activation.top() < n.posY + n.nodeHeight || activation.bottom() > n.lifeEnd + 20) {
        throw new IllegalArgumentException("Activation is outside participant lifetime.");
      }
      activations.add(activation);
    }
    for (Activation activation : activations) {
      if (activation.depth > 0 && parentActivation(activation) == null) {
        throw new IllegalArgumentException(
            "Nested activation needs a containing parent: " + activation.id);
      }
    }
    if (activations.isEmpty()) {
      for (Node n : nodes.values()) {
        int first = edges.size();
        int last = 0;
        for (Edge e : edges) {
          if (e.from.equals(n.id) || e.to.equals(n.id)) {
            first = Math.min(first, e.index + 1);
            last = Math.max(last, e.index + 1);
          }
        }
        if (last > 0 && !"actor".equals(n.kind)) {
          activations.add(new Activation("auto-" + n.id, n.id, first, last, 0));
        }
      }
    }
  }

  private void route(Edge e) {
    if (!e.points.isEmpty()) {
      return;
    }
    Node a = nodes.get(e.from);
    Node b = nodes.get(e.to);
    if ("sequence".equals(type)) {
      int x1 = a.posX + a.nodeWidth / 2;
      int x2 = b.posX + b.nodeWidth / 2;
      if (e.from.equals(e.to)) {
        e.points.add(new Point(x1 + 8, e.messageY));
        e.points.add(new Point(x1 + 90, e.messageY));
        e.points.add(new Point(x1 + 90, e.messageY + 26));
        e.points.add(new Point(x1 + 8, e.messageY + 26));
      } else {
        e.points.add(new Point(x1, e.messageY));
        e.points.add(new Point("create".equals(e.kind) ? b.posX : x2, e.messageY));
      }
    } else {
      Point start = a.boundary(b.posX + b.nodeWidth / 2, b.posY + b.nodeHeight / 2);
      Point end = b.boundary(a.posX + a.nodeWidth / 2, a.posY + a.nodeHeight / 2);
      e.points.add(start);
      if ("activity".equals(type) && start.x != end.x && start.y != end.y) {
        e.points.add(new Point(start.x, (start.y + end.y) / 2));
        e.points.add(new Point(end.x, (start.y + end.y) / 2));
      }
      e.points.add(end);
    }
  }

  Activation parentActivation(Activation child) {
    Activation parent = null;
    for (Activation candidate : activations) {
      if (candidate.participant.equals(child.participant)
          && candidate.depth == child.depth - 1
          && candidate.start <= child.start
          && candidate.end >= child.end) {
        if (parent != null) {
          throw new IllegalArgumentException("Ambiguous activation parent: " + child.id);
        }
        parent = candidate;
      }
    }
    return parent;
  }

  Activation activeAt(String participant, Edge edge) {
    Activation selected = null;
    for (Activation candidate : activations) {
      if (candidate.participant.equals(participant)
          && candidate.start <= edge.index + 1
          && candidate.end >= edge.index + 1
          && (selected == null || candidate.depth > selected.depth)) {
        selected = candidate;
      }
    }
    return selected;
  }

  private void checkLayout() {
    List<Node> shapes = new ArrayList<>(nodes.values());
    for (int i = 0; i < shapes.size(); i++) {
      Node a = shapes.get(i);
      String parent = text(a.data, "parentId");
      if (!parent.isEmpty()) {
        Node container = nodes.get(parent);
        if (container == null
            || !"system".equals(container.kind)
            || !"usecase".equals(a.kind)
            || !container.bounds().contains(a.bounds())) {
          throw new IllegalArgumentException("Use case must fit inside its system parent: " + a.id);
        }
      }
      if (a.posX < 20
          || a.posY < 65
          || a.posX + a.nodeWidth > width - 20
          || a.posY + a.nodeHeight > height - 20) {
        throw new IllegalArgumentException("Node outside canvas/title margin: " + a.id);
      }
      if (!"system".equals(a.kind)) {
        for (int j = i + 1; j < shapes.size(); j++) {
          Node b = shapes.get(j);
          if (!"system".equals(b.kind) && a.bounds().intersects(b.bounds())) {
            throw new IllegalArgumentException("Nodes overlap: " + a.id + " / " + b.id);
          }
        }
      }
    }
    for (Edge e : edges) {
      for (Point p : e.points) {
        if (p.x < 10 || p.y < 65 || p.x > width - 10 || p.y > height - 10) {
          throw new IllegalArgumentException("Connector outside canvas: " + e.id);
        }
      }
    }
  }

  private void validateSpecifications() {
    Set<String> ids = new HashSet<>();
    for (JsonElement value : array(source, "specifications")) {
      JsonObject s = value.getAsJsonObject();
      String id = text(s, "useCaseId");
      if (!ids.add(id) || !nodes.containsKey(id) || !"usecase".equals(nodes.get(id).kind)) {
        throw new IllegalArgumentException("Specification must reference a unique use case.");
      }
      Set<String> steps = new HashSet<>();
      Set<String> flows = new HashSet<>();
      for (JsonElement f : array(s, "basicFlows")) {
        JsonObject flow = f.getAsJsonObject();
        if (!flows.add(text(flow, "id"))) {
          throw new IllegalArgumentException("Duplicate basic flow id.");
        }
        for (JsonElement p : array(flow, "steps")) {
          if (!steps.add(text(p.getAsJsonObject(), "id"))) {
            throw new IllegalArgumentException("Duplicate specification step id.");
          }
        }
      }
      for (JsonElement a : array(s, "alternativeFlows")) {
        JsonObject alternative = a.getAsJsonObject();
        for (JsonElement r : array(alternative, "originStepIds")) {
          if (!steps.contains(r.getAsString())) {
            throw new IllegalArgumentException("Alternative origin step does not exist.");
          }
        }
        if (alternative.has("returnStepId") && !steps.contains(text(alternative, "returnStepId"))) {
          throw new IllegalArgumentException("Alternative return step does not exist.");
        }
      }
    }
  }

  static JsonArray array(JsonObject obj, String key) {
    return obj.has(key) ? obj.getAsJsonArray(key) : new JsonArray();
  }

  static String text(JsonObject obj, String key) {
    return obj.has(key) ? obj.get(key).getAsString() : "";
  }

  static int number(JsonObject obj, String key, int fallback) {
    return obj.has(key) ? obj.get(key).getAsInt() : fallback;
  }

  static List<String> wrap(String text, int width, int size) {
    FontMetrics metrics = metrics(size);
    List<String> lines = new ArrayList<>();
    for (String paragraph : text.split("\n", -1)) {
      StringBuilder line = new StringBuilder();
      for (String word : paragraph.split(" ")) {
        if (metrics.stringWidth(word) > width) {
          throw new IllegalArgumentException(
              "Text token does not fit; increase node width: " + word);
        }
        if (line.length() > 0 && metrics.stringWidth(line + " " + word) > width) {
          lines.add(line.toString());
          line.setLength(0);
        }
        if (line.length() > 0) {
          line.append(' ');
        }
        line.append(word);
      }
      lines.add(line.toString());
    }
    return lines;
  }

  static FontMetrics metrics(int size) {
    java.awt.Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
    try {
      g.setRenderingHint(
          java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
          java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(
          java.awt.RenderingHints.KEY_FRACTIONALMETRICS,
          java.awt.RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      return g.getFontMetrics(new Font("SansSerif", Font.PLAIN, size));
    } finally {
      g.dispose();
    }
  }

  static String member(JsonObject obj, boolean operation) {
    String visibility = text(obj, "visibility");
    String prefix =
        "public".equals(visibility)
            ? "+"
            : "protected".equals(visibility) ? "#" : "package".equals(visibility) ? "~" : "-";
    StringBuilder b = new StringBuilder(prefix).append(text(obj, "name"));
    if (operation) {
      List<String> params = new ArrayList<>();
      for (JsonElement p : array(obj, "parameters")) {
        params.add(text(p.getAsJsonObject(), "name") + " : " + text(p.getAsJsonObject(), "type"));
      }
      b.append('(').append(String.join(", ", params)).append(')');
    }
    return b.append(" : ").append(text(obj, operation ? "returnType" : "type")).toString();
  }

  final class Node {
    final JsonObject data;
    final String id;
    final String name;
    final String kind;
    final List<String> attributes = new ArrayList<>();
    final List<String> operations = new ArrayList<>();
    final List<String> lines;
    int posX;
    int posY;
    int nodeWidth;
    int nodeHeight;
    int lifeEnd;

    Node(JsonObject data, int index) {
      this.data = data;
      id = text(data, "id");
      name = text(data, "name");
      kind = data.has("kind") ? text(data, "kind") : type;
      nodeWidth =
          number(
              data,
              "w",
              "class".equals(kind)
                  ? 580
                  : "actor".equals(kind) ? 160 : "usecase".equals(kind) ? 250 : 240);
      if ("initial".equals(kind) || "final".equals(kind) || "merge".equals(kind)) {
        nodeWidth = 28;
      } else if ("fork".equals(kind) || "join".equals(kind)) {
        nodeWidth = number(data, "w", 180);
      } else if ("sequence".equals(type)) {
        nodeWidth = number(data, "w", 190);
      }
      lines =
          wrap(
              name,
              nodeWidth - ("decision".equals(kind) || "usecase".equals(kind) ? 65 : 24),
              font);
      for (JsonElement a : array(data, "attributes")) {
        attributes.addAll(wrap(member(a.getAsJsonObject(), false), nodeWidth - 24, font));
      }
      for (JsonElement o : array(data, "operations")) {
        operations.addAll(wrap(member(o.getAsJsonObject(), true), nodeWidth - 24, font));
      }
      int needed =
          "class".equals(kind)
              ? 58 + (attributes.size() + operations.size()) * (font + 7)
              : "actor".equals(kind)
                  ? 100 + lines.size() * (font + 4)
                  : "decision".equals(kind)
                      ? Math.max(100, lines.size() * (font + 4) + 40)
                      : Math.max(62, lines.size() * (font + 4) + 24);
      if ("initial".equals(kind) || "final".equals(kind) || "merge".equals(kind)) {
        needed = 28;
      } else if ("fork".equals(kind) || "join".equals(kind)) {
        needed = 10;
      }
      nodeHeight = number(data, "h", needed);
      if (nodeHeight < needed) {
        throw new IllegalArgumentException(
            "Node is too short for readable text: " + id + "; needs " + needed);
      }
      int columns = "class".equals(type) ? 3 : 2;
      posX = number(data, "x", 70 + index % columns * 730);
      posY = number(data, "y", 100 + index / columns * 800);
      if ("activity".equals(type)) {
        int lane = 0;
        String partitionId = text(data, "partitionId");
        if (!partitions.isEmpty()) {
          lane = -1;
          for (int i = 0; i < partitions.size(); i++) {
            if (partitionId.equals(text(partitions.get(i), "id"))) {
              lane = i;
            }
          }
          if (lane < 0) {
            throw new IllegalArgumentException("Missing partition: " + partitionId);
          }
        }
        posX = number(data, "x", 40 + lane * laneWidth + (laneWidth - nodeWidth) / 2);
        posY = number(data, "y", 145 + number(data, "row", index) * 125);
      } else if ("sequence".equals(type)) {
        posX = number(data, "x", 55 + index * 360);
        posY = 80;
        nodeHeight = "actor".equals(kind) ? needed : 60;
      }
    }

    Rectangle bounds() {
      return new Rectangle(posX, posY, nodeWidth, nodeHeight);
    }

    Point boundary(int tx, int ty) {
      if ("actor".equals(kind)) {
        return new Point(posX + nodeWidth / 2 + (tx >= posX + nodeWidth / 2 ? 25 : -25), posY + 40);
      }
      double dx = tx - posX - nodeWidth / 2.0;
      double dy = ty - posY - nodeHeight / 2.0;
      double factor =
          dx == 0 && dy == 0
              ? 0
              : "usecase".equals(kind)
                  ? 1
                      / Math.sqrt(
                          4 * dx * dx / (nodeWidth * nodeWidth)
                              + 4 * dy * dy / (nodeHeight * nodeHeight))
                  : "decision".equals(kind) || "merge".equals(kind)
                      ? 1 / (2 * Math.abs(dx) / nodeWidth + 2 * Math.abs(dy) / nodeHeight)
                      : Math.min(
                          dx == 0 ? Double.POSITIVE_INFINITY : nodeWidth / (2 * Math.abs(dx)),
                          dy == 0 ? Double.POSITIVE_INFINITY : nodeHeight / (2 * Math.abs(dy)));
      return new Point(
          (int) (posX + nodeWidth / 2.0 + dx * factor),
          (int) (posY + nodeHeight / 2.0 + dy * factor));
    }
  }

  static final class Edge {
    final JsonObject data;
    final String id;
    final String from;
    final String to;
    final String kind;
    final String name;
    final String number;
    final int index;
    final int messageY;
    final List<Point> points = new ArrayList<>();

    Edge(JsonObject data, int index) {
      this.data = data;
      this.index = index;
      id = text(data, "id");
      from = text(data, "from");
      to = text(data, "to");
      kind = text(data, "kind");
      name = text(data, "name");
      number = data.has("number") ? text(data, "number") : Integer.toString(index + 1);
      messageY = 280 + index * 80;
      for (JsonElement p : array(data, "points")) {
        JsonArray xy = p.getAsJsonArray();
        if (xy.size() != 2) {
          throw new IllegalArgumentException("Point must contain x and y.");
        }
        points.add(new Point(xy.get(0).getAsInt(), xy.get(1).getAsInt()));
      }
    }
  }

  static final class Activation {
    final String id;
    final String participant;
    final int start;
    final int end;
    final int depth;

    Activation(String id, String participant, int start, int end, int depth) {
      this.id = id;
      this.participant = participant;
      this.start = start;
      this.end = end;
      this.depth = depth;
    }

    int top() {
      return 280 + (start - 1) * 80;
    }

    int bottom() {
      return 300 + (end - 1) * 80;
    }
  }
}
