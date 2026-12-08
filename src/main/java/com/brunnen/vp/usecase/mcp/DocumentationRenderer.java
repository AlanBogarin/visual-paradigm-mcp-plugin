package com.brunnen.vp.usecase.mcp;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Original Java2D presentation of a documentation canvas, independent of CE's image exporter. */
final class DocumentationRenderer {
  private DocumentationRenderer() {}

  static BufferedImage render(DocumentationSpec spec) {
    BufferedImage image =
        new BufferedImage(
            spec.width * spec.scale, spec.height * spec.scale, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      graphics.scale(spec.scale, spec.scale);
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      graphics.setColor(Color.WHITE);
      graphics.fillRect(0, 0, spec.width, spec.height);
      for (DocumentationSpec.Edge edge : spec.edges) {
        edge(graphics, spec, edge);
      }
      for (DocumentationSpec.Node node : spec.nodes.values()) {
        node(graphics, node);
      }
    } finally {
      graphics.dispose();
    }
    return image;
  }

  private static void edge(
      Graphics2D graphics, DocumentationSpec spec, DocumentationSpec.Edge edge) {
    List<Point2D> points = new ArrayList<>(edge.points);
    if (points.isEmpty()) {
      DocumentationSpec.Node from = spec.nodes.get(edge.from);
      DocumentationSpec.Node to = spec.nodes.get(edge.to);
      double dx = to.posX + to.width / 2.0 - from.posX - from.width / 2.0;
      double dy = to.posY + to.height / 2.0 - from.posY - from.height / 2.0;
      points.add(boundary(from, dx, dy));
      points.add(boundary(to, -dx, -dy));
    }
    Point2D first = points.get(0);
    Point2D last = points.get(points.size() - 1);
    Path2D line = new Path2D.Double();
    line.moveTo(first.getX(), first.getY());
    for (int index = 1; index < points.size(); index++) {
      Point2D point = points.get(index);
      line.lineTo(point.getX(), point.getY());
    }
    graphics.setColor(edge.color);
    graphics.setStroke(
        edge.dashed
            ? new BasicStroke(
                1.3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {6, 5}, 0)
            : new BasicStroke(1.3f));
    graphics.draw(line);
    graphics.setStroke(new BasicStroke(1.3f));
    if (edge.arrow) {
      Point2D previous = points.get(points.size() - 2);
      double angle = Math.atan2(last.getY() - previous.getY(), last.getX() - previous.getX());
      Path2D arrow = new Path2D.Double();
      arrow.moveTo(last.getX() - 9 * Math.cos(angle - .4), last.getY() - 9 * Math.sin(angle - .4));
      arrow.lineTo(last.getX(), last.getY());
      arrow.lineTo(last.getX() - 9 * Math.cos(angle + .4), last.getY() - 9 * Math.sin(angle + .4));
      graphics.draw(arrow);
    }
    if (!edge.text.isEmpty()) {
      graphics.setFont(new Font("SansSerif", Font.PLAIN, edge.font));
      FontMetrics metrics = graphics.getFontMetrics();
      int x =
          edge.labelX >= 0
              ? edge.labelX
              : (int) ((first.getX() + last.getX() - metrics.stringWidth(edge.text)) / 2);
      int y = edge.labelY >= 0 ? edge.labelY : (int) ((first.getY() + last.getY()) / 2) - 7;
      if (x < 0
          || y - metrics.getAscent() < 0
          || x + metrics.stringWidth(edge.text) > spec.width
          || y + metrics.getDescent() > spec.height) {
        throw new IllegalArgumentException("Edge label does not fit the canvas: " + edge.text);
      }
      graphics.setColor(Color.WHITE);
      graphics.fillRect(
          x - 2, y - metrics.getAscent(), metrics.stringWidth(edge.text) + 4, metrics.getHeight());
      graphics.setColor(edge.color);
      graphics.drawString(edge.text, x, y);
    }
  }

  private static Point2D boundary(DocumentationSpec.Node node, double dx, double dy) {
    double factor = 0;
    if (dx != 0 || dy != 0) {
      if ("usecase".equals(node.kind)) {
        factor =
            1
                / Math.sqrt(
                    4 * dx * dx / (node.width * node.width)
                        + 4 * dy * dy / (node.height * node.height));
      } else if ("decision".equals(node.kind)) {
        factor = 1 / (2 * Math.abs(dx) / node.width + 2 * Math.abs(dy) / node.height);
      } else {
        factor =
            Math.min(
                dx == 0 ? Double.POSITIVE_INFINITY : node.width / (2 * Math.abs(dx)),
                dy == 0 ? Double.POSITIVE_INFINITY : node.height / (2 * Math.abs(dy)));
      }
    }
    return new Point2D.Double(
        node.posX + node.width / 2.0 + dx * factor, node.posY + node.height / 2.0 + dy * factor);
  }

  private static void node(Graphics2D graphics, DocumentationSpec.Node node) {
    int x = node.posX;
    int y = node.posY;
    int width = node.width;
    int height = node.height;
    graphics.setStroke(new BasicStroke(1.3f));
    if ("start".equals(node.kind) || "end".equals(node.kind)) {
      graphics.setColor(node.stroke);
      graphics.fillOval(x + 2, y + 2, width - 4, height - 4);
      if ("end".equals(node.kind)) {
        graphics.setColor(Color.WHITE);
        graphics.setStroke(new BasicStroke(2));
        graphics.drawOval(x + 5, y + 5, width - 10, height - 10);
      }
      return;
    }
    if ("actor".equals(node.kind)) {
      int center = x + width / 2;
      graphics.setColor(node.stroke);
      graphics.drawOval(center - 10, y + 3, 20, 20);
      graphics.drawLine(center, y + 23, center, y + 56);
      graphics.drawLine(center - 22, y + 34, center + 22, y + 34);
      graphics.drawLine(center, y + 56, center - 20, y + 80);
      graphics.drawLine(center, y + 56, center + 20, y + 80);
      y += 82;
      height -= 82;
    } else {
      Shape border = border(node);
      graphics.setColor(node.fill);
      graphics.fill(border);
      if (!node.invisible) {
        graphics.setColor(node.stroke);
        graphics.draw(border);
      }
    }
    int padding =
        "usecase".equals(node.kind) || "decision".equals(node.kind) ? Math.max(8, width / 6) : 8;
    drawText(graphics, node, x + padding, y, width - 2 * padding, height);
  }

  private static Shape border(DocumentationSpec.Node node) {
    switch (node.kind) {
      case "usecase":
        return new Ellipse2D.Double(node.posX, node.posY, node.width, node.height);
      case "action":
        return new RoundRectangle2D.Double(node.posX, node.posY, node.width, node.height, 18, 18);
      case "decision":
        Path2D diamond = new Path2D.Double();
        diamond.moveTo(node.posX + node.width / 2.0, node.posY);
        diamond.lineTo(node.posX + node.width, node.posY + node.height / 2.0);
        diamond.lineTo(node.posX + node.width / 2.0, node.posY + node.height);
        diamond.lineTo(node.posX, node.posY + node.height / 2.0);
        diamond.closePath();
        return diamond;
      case "note":
        Path2D note = new Path2D.Double();
        note.moveTo(node.posX, node.posY);
        note.lineTo(node.posX + node.width - 10, node.posY);
        note.lineTo(node.posX + node.width, node.posY + 10);
        note.lineTo(node.posX + node.width, node.posY + node.height);
        note.lineTo(node.posX, node.posY + node.height);
        note.closePath();
        return note;
      default:
        return new Rectangle2D.Double(node.posX, node.posY, node.width, node.height);
    }
  }

  private static void drawText(
      Graphics2D graphics, DocumentationSpec.Node node, int x, int y, int width, int height) {
    if (node.text.isEmpty()) {
      return;
    }
    List<String> lines = List.of();
    FontMetrics metrics = null;
    int lineHeight = 0;
    for (int size = node.font; size >= 6; size--) {
      graphics.setFont(new Font("SansSerif", node.bold ? Font.BOLD : Font.PLAIN, size));
      metrics = graphics.getFontMetrics();
      lines = wrap(node.text, metrics, width);
      lineHeight = metrics.getHeight();
      if (lines.size() * lineHeight <= height - 4) {
        break;
      }
    }
    if (metrics == null || lines.size() * lineHeight > height - 4) {
      throw new IllegalArgumentException(
          "Text does not fit node " + node.id + "; enlarge or split it.");
    }
    int baseline = y + (height - lines.size() * lineHeight) / 2 + metrics.getAscent();
    graphics.setColor(node.color);
    for (String line : lines) {
      if ("---".equals(line)) {
        graphics.drawLine(x, baseline - lineHeight / 2, x + width, baseline - lineHeight / 2);
      } else {
        graphics.drawString(
            line, node.left ? x : x + (width - metrics.stringWidth(line)) / 2, baseline);
      }
      baseline += lineHeight;
    }
  }

  private static List<String> wrap(String text, FontMetrics metrics, int width) {
    List<String> lines = new ArrayList<>();
    for (String paragraph : text.split("\n", -1)) {
      if (paragraph.isEmpty() || "---".equals(paragraph)) {
        lines.add(paragraph);
        continue;
      }
      StringBuilder line = new StringBuilder();
      for (String word : paragraph.split(" +")) {
        if (line.length() > 0 && metrics.stringWidth(line + " " + word) > width) {
          lines.add(line.toString());
          line.setLength(0);
        }
        if (line.length() > 0) {
          line.append(' ');
        }
        for (int index = 0; index < word.length(); ) {
          int codePoint = word.codePointAt(index);
          String character = new String(Character.toChars(codePoint));
          if (metrics.stringWidth(line + character) > width) {
            if (line.length() == 0) {
              throw new IllegalArgumentException("Node is too narrow for its text.");
            }
            lines.add(line.toString());
            line.setLength(0);
          }
          line.append(character);
          index += Character.charCount(codePoint);
        }
      }
      lines.add(line.toString());
    }
    return lines;
  }
}
