package com.brunnen.vp.usecase.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Reference fixtures exercise the real schema, layout and PNG renderer without VP. */
class UmlReferenceExamplesTest {
  static JsonObject example(String name) throws Exception {
    return JsonParser.parseString(Files.readString(Path.of("examples/uml/" + name + ".json")))
        .getAsJsonObject();
  }

  static String type(JsonObject example) {
    switch (example.get("tool").getAsString()) {
      case "createClassDiagram":
        return "class";
      case "createActivityDiagram":
        return "activity";
      case "createSequenceDiagram":
        return "sequence";
      default:
        return "usecase";
    }
  }

  @Test
  void rendersAllReferenceViewsAtReadableSizes() throws Exception {
    Path previews = Path.of("target/uml-previews");
    Files.createDirectories(previews);
    try (java.util.stream.Stream<Path> paths = Files.list(Path.of("examples/uml"))) {
      List<Path> examples =
          paths
              .filter(p -> p.toString().endsWith(".json"))
              .sorted()
              .collect(java.util.stream.Collectors.toList());
      assertEquals(9, examples.size());
      for (Path path : examples) {
        JsonObject example = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        JsonObject input = example.getAsJsonObject("spec").deepCopy();
        input.addProperty(
            "output",
            previews
                .resolve(path.getFileName().toString().replace(".json", ".png"))
                .toAbsolutePath()
                .toString());
        UmlSpec spec = new UmlSpec(type(example), input);
        BufferedImage image = UmlRenderer.render(spec);
        assertTrue(spec.font >= 16, path.toString());
        assertEquals(spec.width * 2, image.getWidth());
        assertEquals(spec.height * 2, image.getHeight());
        assertTrue(
            ImageIO.write(image, "png", Path.of(input.get("output").getAsString()).toFile()));
      }
    }
  }

  @Test
  void preservesCompleteArticleMembersAndMultiplicities() throws Exception {
    JsonObject input = example("class-articles").getAsJsonObject("spec");
    input.addProperty("output", "/tmp/articles.png");
    UmlSpec spec = new UmlSpec("class", input);
    assertEquals(5, spec.nodes.size());
    assertEquals(
        43,
        spec.nodes.values().stream()
            .mapToInt(n -> UmlSpec.array(n.data, "attributes").size())
            .sum());
    assertEquals(
        34,
        spec.nodes.values().stream()
            .mapToInt(n -> UmlSpec.array(n.data, "operations").size())
            .sum());
    assertEquals(3, spec.edges.stream().filter(e -> "association".equals(e.kind)).count());
    assertEquals(4, spec.edges.stream().filter(e -> "dependency".equals(e.kind)).count());
    assertTrue(
        spec.nodes.get("connection").operations.stream()
            .anyMatch(s -> s.contains("grilla : nombre")));
  }

  @Test
  void bankSpecificationKeepsFourFlowsAndAlternativeReferences() throws Exception {
    JsonObject input = example("usecase-banks").getAsJsonObject("spec");
    input.addProperty("output", "/tmp/banks.png");
    UmlSpec spec = new UmlSpec("usecase", input);
    JsonObject narrative = UmlSpec.array(spec.source, "specifications").get(0).getAsJsonObject();
    assertEquals(4, narrative.getAsJsonArray("basicFlows").size());
    assertEquals(5, narrative.getAsJsonArray("alternativeFlows").size());
    assertEquals(
        2,
        narrative
            .getAsJsonArray("alternativeFlows")
            .get(0)
            .getAsJsonObject()
            .getAsJsonArray("originStepIds")
            .size());
    assertFalse(
        narrative.getAsJsonArray("alternativeFlows").get(4).getAsJsonObject().has("returnStepId"));
    narrative
        .getAsJsonArray("alternativeFlows")
        .get(0)
        .getAsJsonObject()
        .addProperty("returnStepId", "missing");
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("usecase", spec.source));
  }

  @Test
  void rejectsInvalidLifetimesNodeOverlapAndClippedText() throws Exception {
    JsonObject input = example("sequence-lifecycle").getAsJsonObject("spec");
    input.addProperty("output", "/tmp/lifecycle.png");
    JsonArray edges = input.getAsJsonArray("edges");
    JsonObject after = edges.get(2).getAsJsonObject().deepCopy();
    after.addProperty("id", "after-delete");
    edges.add(after);
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("sequence", input));
    JsonObject classes = example("class-articles").getAsJsonObject("spec");
    classes.addProperty("output", "/tmp/articles.png");
    classes.getAsJsonArray("nodes").get(1).getAsJsonObject().addProperty("x", 70);
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("class", classes));
    JsonObject small = example("class-articles").getAsJsonObject("spec");
    small.addProperty("output", "/tmp/small.png");
    small.getAsJsonArray("nodes").get(0).getAsJsonObject().addProperty("h", 40);
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("class", small));
  }

  @Test
  void rejectsUnknownPropertiesWrongTypesAndDanglingEndpoints() throws Exception {
    JsonObject base = example("activity-airline").getAsJsonObject("spec");
    base.addProperty("output", "/tmp/activity.png");
    JsonObject unknown = base.deepCopy();
    unknown.addProperty("typo", true);
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("activity", unknown));
    JsonObject wrong = base.deepCopy();
    wrong.addProperty("scale", 1.2);
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("activity", wrong));
    JsonObject dangling = base.deepCopy();
    dangling.getAsJsonArray("edges").get(0).getAsJsonObject().addProperty("to", "missing");
    assertThrows(IllegalArgumentException.class, () -> new UmlSpec("activity", dangling));
    JsonObject labels = example("usecase-banks").getAsJsonObject("spec");
    labels.addProperty("output", "/tmp/labels.png");
    labels.getAsJsonArray("edges").get(1).getAsJsonObject().addProperty("labelX", 400);
    labels.getAsJsonArray("edges").get(1).getAsJsonObject().addProperty("labelY", 320);
    UmlSpec layout = new UmlSpec("usecase", labels);
    assertThrows(IllegalArgumentException.class, () -> UmlRenderer.render(layout));
  }
}
