package com.brunnen.vp.usecase.mcp;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Original, measured UML exports following the supplied reference notation. */
final class UmlRenderer {
  private static final Color INK = new Color(25, 25, 25);
  private static final Color[] LANES = {
    new Color(217, 234, 250), new Color(220, 239, 211), new Color(255, 241, 198)
  };

  private UmlRenderer() {}

  static BufferedImage render(UmlSpec spec) {
    BufferedImage image =
        new BufferedImage(
            spec.width * spec.scale, spec.height * spec.scale, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      g.scale(spec.scale, spec.scale);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, spec.width, spec.height);
      g.setFont(new Font("SansSerif", Font.BOLD, spec.font + 6));
      g.setColor(INK);
      if (g.getFontMetrics().stringWidth(spec.title) > spec.width - 60) {
        throw new IllegalArgumentException(
            "Title does not fit; shorten name or increase canvas width.");
      }
      g.drawString(spec.title, (spec.width - g.getFontMetrics().stringWidth(spec.title)) / 2, 38);
      g.setStroke(new BasicStroke(1.5f));
      partitions(g, spec);
      for (UmlSpec.Node n : spec.nodes.values()) {
        if ("system".equals(n.kind)) {
          node(g, spec, n);
        }
      }
      if ("sequence".equals(spec.type)) {
        for (UmlSpec.Node n : spec.nodes.values()) {
          g.setColor(INK);
          g.setStroke(
              new BasicStroke(
                  1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {6, 5}, 0));
          g.drawLine(
              n.posX + n.nodeWidth / 2, n.posY + n.nodeHeight, n.posX + n.nodeWidth / 2, n.lifeEnd);
        }
        for (UmlSpec.Activation a : spec.activations) {
          UmlSpec.Node n = spec.nodes.get(a.participant);
          int x = n.posX + n.nodeWidth / 2 - 7 + a.depth * 7;
          int top = Math.max(a.top(), n.posY + n.nodeHeight);
          int bottom = Math.min(a.bottom(), n.lifeEnd);
          g.setStroke(new BasicStroke(1));
          g.setColor(new Color(186, 225, 244));
          g.fillRect(x, top, 14, Math.max(12, bottom - top));
          g.setColor(INK);
          g.drawRect(x, top, 14, Math.max(12, bottom - top));
        }
      }
      // Paths are below shapes; labels are painted last so connectors never cover text.
      for (UmlSpec.Edge e : spec.edges) {
        edge(g, spec, e);
      }
      for (UmlSpec.Node n : spec.nodes.values()) {
        if (!"system".equals(n.kind)) {
          node(g, spec, n);
        }
      }
      List<Rectangle> labels = new ArrayList<>();
      for (UmlSpec.Edge e : spec.edges) {
        label(g, spec, e, labels);
      }
      return image;
    } finally {
      g.dispose();
    }
  }

  private static void partitions(Graphics2D g, UmlSpec s) {
    for (int i = 0; i < s.partitions.size(); i++) {
      int x = 40 + i * s.laneWidth;
      g.setStroke(new BasicStroke(1.3f));
      g.setColor(LANES[i % LANES.length]);
      g.fillRect(x, 75, s.laneWidth, 42);
      g.setColor(INK);
      g.drawRect(x, 75, s.laneWidth, s.height - 110);
      g.drawLine(x, 117, x + s.laneWidth, 117);
      g.setFont(new Font("SansSerif", Font.BOLD, s.font));
      String title = UmlSpec.text(s.partitions.get(i), "name");
      if (g.getFontMetrics().stringWidth(title) > s.laneWidth - 20) {
        throw new IllegalArgumentException("Partition title does not fit: " + title);
      }
      g.drawString(title, x + (s.laneWidth - g.getFontMetrics().stringWidth(title)) / 2, 103);
    }
  }

  private static void node(Graphics2D g, UmlSpec s, UmlSpec.Node n) {
    int x = n.posX;
    int y = n.posY;
    int w = n.nodeWidth;
    int h = n.nodeHeight;
    g.setStroke(new BasicStroke(1.5f));
    g.setColor(INK);
    if ("initial".equals(n.kind) || "final".equals(n.kind)) {
      if ("final".equals(n.kind)) {
        g.drawOval(x, y, w, h);
        g.fillOval(x + 5, y + 5, w - 10, h - 10);
      } else {
        g.fillOval(x, y, w, h);
      }
      return;
    }
    if ("fork".equals(n.kind) || "join".equals(n.kind)) {
      g.fillRect(x, y, w, h);
      return;
    }
    if ("actor".equals(n.kind)) {
      int cx = x + w / 2;
      g.drawOval(cx - 12, y + 2, 24, 24);
      g.drawLine(cx, y + 26, cx, y + 62);
      g.drawLine(cx - 25, y + 40, cx + 25, y + 40);
      g.drawLine(cx, y + 62, cx - 23, y + 92);
      g.drawLine(cx, y + 62, cx + 23, y + 92);
      text(g, n.lines, x, y + 96, w, s.font, false, false);
      return;
    }
    Color fill = Color.WHITE;
    if ("lifeline".equals(n.kind)) {
      fill = new Color(183, 222, 244);
    } else if ("decision".equals(n.kind) || "merge".equals(n.kind)) {
      fill = new Color(255, 243, 191);
    } else if ("action".equals(n.kind)) {
      int lane = 0;
      for (int i = 0; i < s.partitions.size(); i++) {
        if (UmlSpec.text(s.partitions.get(i), "id").equals(UmlSpec.text(n.data, "partitionId"))) {
          lane = i;
        }
      }
      fill = LANES[lane % LANES.length];
    }
    g.setColor(fill);
    if ("usecase".equals(n.kind)) {
      g.fillOval(x, y, w, h);
      g.setColor(INK);
      g.drawOval(x, y, w, h);
    } else if ("decision".equals(n.kind) || "merge".equals(n.kind)) {
      Path2D p = new Path2D.Double();
      p.moveTo(x + w / 2.0, y);
      p.lineTo(x + w, y + h / 2.0);
      p.lineTo(x + w / 2.0, y + h);
      p.lineTo(x, y + h / 2.0);
      p.closePath();
      g.fill(p);
      g.setColor(INK);
      g.draw(p);
    } else if ("action".equals(n.kind)) {
      g.fillRoundRect(x, y, w, h, 18, 18);
      g.setColor(INK);
      g.drawRoundRect(x, y, w, h, 18, 18);
    } else {
      g.fillRect(x, y, w, h);
      g.setColor(INK);
      g.drawRect(x, y, w, h);
    }
    if ("class".equals(n.kind)) {
      text(g, n.lines, x + 8, y + 8, w - 16, s.font + 1, true, false);
      int separator = y + 36;
      g.drawLine(x, separator, x + w, separator);
      text(g, n.attributes, x + 12, separator + 7, w - 24, s.font, false, true);
      separator += 14 + n.attributes.size() * (s.font + 7);
      g.drawLine(x, separator, x + w, separator);
      text(g, n.operations, x + 12, separator + 7, w - 24, s.font, false, true);
    } else if ("system".equals(n.kind)) {
      text(g, n.lines, x + 12, y + 8, w - 24, s.font, true, true);
    } else {
      int top = y + (h - n.lines.size() * (s.font + 7)) / 2;
      text(g, n.lines, x, top, w, s.font, false, false);
    }
  }

  private static void text(
      Graphics2D g, List<String> lines, int x, int y, int w, int font, boolean bold, boolean left) {
    g.setFont(new Font("SansSerif", bold ? Font.BOLD : Font.PLAIN, font));
    g.setColor(INK);
    FontMetrics fm = g.getFontMetrics();
    for (String line : lines) {
      if (fm.stringWidth(line) > w) {
        throw new IllegalArgumentException("Text does not fit at readable font size: " + line);
      }
      g.drawString(line, left ? x : x + (w - fm.stringWidth(line)) / 2, y + fm.getAscent());
      y += font + 7;
    }
  }

  private static void edge(Graphics2D g, UmlSpec s, UmlSpec.Edge e) {
    boolean dashed = List.of("dependency", "include", "extend", "reply", "create").contains(e.kind);
    g.setColor(INK);
    g.setStroke(
        dashed
            ? new BasicStroke(
                1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {7, 5}, 0)
            : new BasicStroke(1.4f));
    Path2D p = new Path2D.Double();
    Point first = e.points.get(0);
    p.moveTo(first.x, first.y);
    for (int i = 1; i < e.points.size(); i++) {
      p.lineTo(e.points.get(i).x, e.points.get(i).y);
    }
    g.draw(p);
    g.setStroke(new BasicStroke(1.4f));
    Point end = e.points.get(e.points.size() - 1);
    Point before = e.points.get(e.points.size() - 2);
    if (!"association".equals(e.kind)) {
      arrow(
          g,
          before,
          end,
          "generalization".equals(e.kind)
              ? "triangle"
              : List.of("call", "controlFlow", "delete").contains(e.kind) ? "filled" : "open");
    }
    if ("delete".equals(e.kind)) {
      UmlSpec.Node n = s.nodes.get(e.to);
      int cx = n.posX + n.nodeWidth / 2;
      g.drawLine(cx - 8, n.lifeEnd - 8, cx + 8, n.lifeEnd + 8);
      g.drawLine(cx - 8, n.lifeEnd + 8, cx + 8, n.lifeEnd - 8);
    }
  }

  private static void arrow(Graphics2D g, Point a, Point b, String style) {
    double angle = Math.atan2(b.y - a.y, b.x - a.x);
    int len = "triangle".equals(style) ? 18 : 12;
    Path2D p = new Path2D.Double();
    p.moveTo(b.x - len * Math.cos(angle - .42), b.y - len * Math.sin(angle - .42));
    p.lineTo(b.x, b.y);
    p.lineTo(b.x - len * Math.cos(angle + .42), b.y - len * Math.sin(angle + .42));
    if (!"open".equals(style)) {
      p.closePath();
      g.setColor("triangle".equals(style) ? Color.WHITE : INK);
      g.fill(p);
    }
    g.setColor(INK);
    g.draw(p);
  }

  private static void label(Graphics2D g, UmlSpec s, UmlSpec.Edge e, List<Rectangle> labels) {
    String title = e.name;
    if ("include".equals(e.kind) || "extend".equals(e.kind)) {
      title = "«" + e.kind + "»" + (title.isEmpty() ? "" : "\n" + title);
    } else if ("controlFlow".equals(e.kind) && e.data.has("guard")) {
      title = UmlSpec.text(e.data, "guard");
    } else if ("sequence".equals(s.type)) {
      title = e.number + ": " + title;
    }
    Point first = e.points.get(0);
    Point last = e.points.get(e.points.size() - 1);
    int font = s.font - 1;
    int available = Math.max(180, Math.abs(last.x - first.x) - 30);
    if (first.x == last.x && "sequence".equals(s.type)) {
      available = 295;
    }
    List<String> lines = UmlSpec.wrap(title, available, font);
    int textWidth = 0;
    for (String line : lines) {
      textWidth = Math.max(textWidth, UmlSpec.metrics(font).stringWidth(line));
    }
    int x = UmlSpec.number(e.data, "labelX", (first.x + last.x - textWidth) / 2);
    int y = UmlSpec.number(e.data, "labelY", first.y - lines.size() * (font + 7) - 4);
    if (first.x == last.x && "sequence".equals(s.type)) {
      x = UmlSpec.number(e.data, "labelX", first.x + 104);
      y = UmlSpec.number(e.data, "labelY", first.y - 6);
    }
    if (!title.isEmpty()) {
      Rectangle box = new Rectangle(x - 3, y - 1, textWidth + 6, lines.size() * (font + 7));
      if (box.x < 5
          || box.y < 58
          || box.x + box.width > s.width - 5
          || box.y + box.height > s.height - 5) {
        throw new IllegalArgumentException("Connector label does not fit: " + e.id);
      }
      for (UmlSpec.Node n : s.nodes.values()) {
        if (!"system".equals(n.kind) && box.intersects(n.bounds())) {
          throw new IllegalArgumentException(
              "Connector label overlaps node " + n.id + ": " + e.id + "; use labelX/labelY.");
        }
      }
      for (Rectangle previous : labels) {
        if (box.intersects(previous)) {
          throw new IllegalArgumentException("Connector labels overlap: " + e.id);
        }
      }
      labels.add(box);
      g.setColor(Color.WHITE);
      g.fill(box);
      text(g, lines, x, y, textWidth + 1, font, false, true);
    }
    if (e.data.has("sourceMultiplicity")) {
      multiplicity(g, UmlSpec.text(e.data, "sourceMultiplicity"), first, font, false);
    }
    if (e.data.has("targetMultiplicity")) {
      multiplicity(g, UmlSpec.text(e.data, "targetMultiplicity"), last, font, true);
    }
  }

  private static void multiplicity(Graphics2D g, String value, Point p, int font, boolean target) {
    g.setFont(new Font("SansSerif", Font.PLAIN, font));
    g.setColor(INK);
    g.drawString(
        value, target ? p.x - g.getFontMetrics().stringWidth(value) - 10 : p.x + 10, p.y - 9);
  }
}
