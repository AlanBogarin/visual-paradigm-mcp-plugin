package com.brunnen.vp.usecase.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Color;
import java.awt.Point;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Validated documentation canvas; parsing never changes a Visual Paradigm project. */
final class DocumentationSpec {
  final String name;
  final String output;
  final int width;
  final int height;
  final int scale;
  final Map<String, Node> nodes = new LinkedHashMap<>();
  final List<Edge> edges = new ArrayList<>();

  DocumentationSpec(JsonObject spec) {
    if (spec == null) {
      throw new IllegalArgumentException("spec must be an object.");
    }
    keys(spec, "name", "output", "width", "height", "scale", "nodes", "edges");
    name = text(spec, "name", null, 200);
    output = text(spec, "output", null, 4096);
    width = integer(spec, "width", 1100, 64, 8192);
    height = integer(spec, "height", 700, 64, 8192);
    scale = integer(spec, "scale", 2, 1, 4);
    if ((long) width * height * scale * scale > 32000000) {
      throw new IllegalArgumentException("Export exceeds the 32 million pixel limit.");
    }
    for (JsonElement value : array(spec, "nodes", true, 500)) {
      Node node = new Node(object(value, "node"));
      if (nodes.putIfAbsent(node.id, node) != null) {
        throw new IllegalArgumentException("Duplicate node id: " + node.id);
      }
      if (node.posX + node.width > width || node.posY + node.height > height) {
        throw new IllegalArgumentException("Node is outside the canvas: " + node.id);
      }
    }
    for (JsonElement value : array(spec, "edges", false, 1500)) {
      Edge edge = new Edge(object(value, "edge"));
      if (!nodes.containsKey(edge.from) || !nodes.containsKey(edge.to)) {
        throw new IllegalArgumentException("Every edge endpoint must name an existing node.");
      }
      for (Point point : edge.points) {
        if (point.x > width || point.y > height) {
          throw new IllegalArgumentException("Edge point is outside the canvas.");
        }
      }
      if (edge.labelX > width || edge.labelY > height) {
        throw new IllegalArgumentException("Edge label is outside the canvas.");
      }
      edges.add(edge);
    }
  }

  static JsonObject object(JsonElement value, String name) {
    if (value == null || !value.isJsonObject()) {
      throw new IllegalArgumentException(name + " must be an object.");
    }
    return value.getAsJsonObject();
  }

  private static void keys(JsonObject object, String... allowed) {
    Set<String> names = Set.of(allowed);
    for (String key : object.keySet()) {
      if (!names.contains(key)) {
        throw new IllegalArgumentException("Unknown property: " + key);
      }
    }
  }

  private static String text(JsonObject object, String key, String fallback, int limit) {
    if (!object.has(key) && fallback != null) {
      return fallback;
    }
    JsonElement value = object.get(key);
    if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
      throw new IllegalArgumentException(key + " must be a string.");
    }
    String result = value.getAsString();
    if (result.length() > limit || (fallback == null && result.trim().isEmpty())) {
      throw new IllegalArgumentException(key + " is empty or too long.");
    }
    return result;
  }

  private static int integer(JsonObject object, String key, int fallback, int min, int max) {
    if (!object.has(key)) {
      return fallback;
    }
    return integer(object.get(key), key, min, max);
  }

  private static int integer(JsonElement value, String key, int min, int max) {
    try {
      if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
        throw new ArithmeticException("Not a number");
      }
      int result = value.getAsBigDecimal().intValueExact();
      if (result < min || result > max) {
        throw new ArithmeticException("Out of range");
      }
      return result;
    } catch (ArithmeticException | NumberFormatException e) {
      throw new IllegalArgumentException(key + " must be an integer from " + min + " to " + max, e);
    }
  }

  private static boolean bool(JsonObject object, String key, boolean fallback) {
    if (!object.has(key)) {
      return fallback;
    }
    JsonElement value = object.get(key);
    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
      throw new IllegalArgumentException(key + " must be a boolean.");
    }
    return value.getAsBoolean();
  }

  private static Color color(JsonObject object, String key, String fallback) {
    String value = text(object, key, fallback, 7);
    if (!value.matches("#[0-9a-fA-F]{6}")) {
      throw new IllegalArgumentException(key + " must use #RRGGBB.");
    }
    return Color.decode(value);
  }

  private static JsonArray array(JsonObject object, String key, boolean required, int max) {
    if (!required && !object.has(key)) {
      return new JsonArray();
    }
    JsonElement value = object.get(key);
    if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() > max) {
      throw new IllegalArgumentException(key + " must be an array with at most " + max + " items.");
    }
    if (required && value.getAsJsonArray().isEmpty()) {
      throw new IllegalArgumentException(key + " must not be empty.");
    }
    return value.getAsJsonArray();
  }

  /** A shape and its presentation in the documentation canvas. */
  static final class Node {
    final String id;
    final String text;
    final String kind;
    final int posX;
    final int posY;
    final int width;
    final int height;
    final int font;
    final Color fill;
    final Color stroke;
    final Color color;
    final boolean bold;
    final boolean left;
    final boolean invisible;

    Node(JsonObject node) {
      keys(
          node,
          "id",
          "text",
          "kind",
          "x",
          "y",
          "w",
          "h",
          "font",
          "fill",
          "stroke",
          "color",
          "bold",
          "left",
          "invisible");
      id = text(node, "id", null, 100);
      text = text(node, "text", "", 16000);
      kind = text(node, "kind", "box", 20);
      if (!Set.of("box", "actor", "usecase", "action", "decision", "start", "end", "note")
          .contains(kind)) {
        throw new IllegalArgumentException("Unsupported node kind: " + kind);
      }
      posX = integer(node, "x", 20, 0, 8192);
      posY = integer(node, "y", 20, 0, 8192);
      width = integer(node, "w", 200, 12, 8192);
      height =
          integer(
              node, "h", "actor".equals(kind) ? 120 : 70, "actor".equals(kind) ? 100 : 12, 8192);
      font = integer(node, "font", 14, 6, 96);
      fill = color(node, "fill", "#FFFFFF");
      stroke = color(node, "stroke", "#334155");
      color = color(node, "color", "#111827");
      bold = bool(node, "bold", false);
      left = bool(node, "left", false);
      invisible = bool(node, "invisible", false);
    }
  }

  /** A directed presentation connector; it is not a UML sequence message. */
  static final class Edge {
    final String from;
    final String to;
    final String text;
    final int font;
    final Color color;
    final boolean dashed;
    final boolean arrow;
    final int labelX;
    final int labelY;
    final List<Point> points = new ArrayList<>();

    Edge(JsonObject edge) {
      keys(
          edge, "from", "to", "text", "font", "color", "dashed", "arrow", "points", "labelX",
          "labelY");
      from = text(edge, "from", null, 100);
      to = text(edge, "to", null, 100);
      text = text(edge, "text", "", 1000);
      font = integer(edge, "font", 12, 6, 96);
      color = color(edge, "color", "#475569");
      dashed = bool(edge, "dashed", false);
      arrow = bool(edge, "arrow", true);
      labelX = integer(edge, "labelX", -1, 0, 8192);
      labelY = integer(edge, "labelY", -1, 0, 8192);
      for (JsonElement value : array(edge, "points", false, 100)) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 2) {
          throw new IllegalArgumentException("Each point must be [x, y].");
        }
        JsonArray xy = value.getAsJsonArray();
        points.add(new Point(integer(xy.get(0), "x", 0, 8192), integer(xy.get(1), "y", 0, 8192)));
      }
      if (edge.has("points") && points.size() < 2) {
        throw new IllegalArgumentException("points must contain at least two points.");
      }
    }
  }
}
