package com.brunnen.vp.usecase.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vp.plugin.ApplicationManager;
import com.vp.plugin.DiagramManager;
import com.vp.plugin.ProjectManager;
import com.vp.plugin.diagram.IConnectorUIModel;
import com.vp.plugin.diagram.IDiagramElement;
import com.vp.plugin.diagram.IDiagramUIModel;
import com.vp.plugin.diagram.IShapeUIModel;
import com.vp.plugin.model.IAssociation;
import com.vp.plugin.model.IModelElement;
import com.vp.plugin.model.IProject;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

/** Checks actual PNG output, safe file handling, OpenAPI calls and failure rollback. */
class DocumentationMcpToolsServiceTest {
  @TempDir Path directory;
  private ApplicationManager application;
  private ProjectManager projects;
  private DiagramManager diagrams;
  private IProject project;
  private IDiagramUIModel diagram;
  private DocumentationMcpToolsService.ModelFactory factory;
  private DocumentationMcpToolsService service;

  @BeforeEach
  void setup() {
    application = mock(ApplicationManager.class);
    projects = mock(ProjectManager.class);
    diagrams = mock(DiagramManager.class);
    project = mock(IProject.class);
    diagram = mock(IDiagramUIModel.class);
    factory = mock(DocumentationMcpToolsService.ModelFactory.class);
    service = new DocumentationMcpToolsService(application, factory);
    when(application.getProjectManager()).thenReturn(projects);
    when(application.getDiagramManager()).thenReturn(diagrams);
    when(projects.getProject()).thenReturn(project);
    when(project.toDiagramArray()).thenReturn(new IDiagramUIModel[0]);
    when(project.allLevelModelElementIterator()).thenAnswer(call -> Collections.emptyIterator());
    when(diagrams.createDiagram(anyString()))
        .thenAnswer(
            call -> {
              assertTrue(SwingUtilities.isEventDispatchThread());
              return diagram;
            });
    when(factory.create(anyString())).thenAnswer(call -> mock(IModelElement.class));
    when(factory.association()).thenAnswer(call -> mock(IAssociation.class));
    when(diagrams.createDiagramElement(eq(diagram), any(IModelElement.class)))
        .thenAnswer(
            call -> {
              IShapeUIModel shape = mock(IShapeUIModel.class, RETURNS_DEEP_STUBS);
              when(shape.getModelElement()).thenReturn(call.getArgument(1));
              return shape;
            });
    when(diagrams.createConnector(
            eq(diagram),
            any(IAssociation.class),
            any(IDiagramElement.class),
            any(IDiagramElement.class),
            any()))
        .thenAnswer(call -> mock(IConnectorUIModel.class, RETURNS_DEEP_STUBS));
  }

  private JsonObject spec(String name) {
    JsonObject spec =
        JsonParser.parseString(
                "{\"nodes\":[{\"id\":\"a\",\"text\":\"Customer — £\","
                    + "\"x\":20,\"y\":30,\"w\":130,\"h\":70,\"fill\":\"#DBEAFE\"},"
                    + "{\"id\":\"b\",\"kind\":\"action\",\"text\":\"Save order\","
                    + "\"x\":210,\"y\":30,"
                    + "\"w\":130,\"h\":70}],\"edges\":[{\"from\":\"a\",\"to\":\"b\"}],"
                    + "\"width\":360,\"height\":200}")
            .getAsJsonObject();
    spec.addProperty("name", name);
    spec.addProperty("output", directory.resolve(name + ".png").toString());
    return spec;
  }

  @Test
  void createsEditableModelsOnEdtAndExportsRealPng() throws Exception {
    JsonObject result =
        JsonParser.parseString(service.createDocumentationDiagram(spec("Orders")))
            .getAsJsonObject();
    assertEquals(2, result.get("nodes").getAsInt());
    assertEquals(1, result.get("edges").getAsInt());
    BufferedImage image = ImageIO.read(directory.resolve("Orders.png").toFile());
    assertEquals(720, image.getWidth());
    assertEquals(400, image.getHeight());
    assertEquals(Color.decode("#DBEAFE").getRGB(), image.getRGB(50, 70));
    verify(diagrams).openDiagram(diagram);
    verify(diagram, never()).delete();
    assertTrue(result.get("bytes").getAsLong() > 1000);
    assertEquals("documentation-canvas", result.get("exportMode").getAsString());
  }

  @Test
  void usesUniqueModelNamesAndPreservesRepeatedVisibleLabels() {
    service.createDocumentationDiagram(spec("Orders"));
    service.createDocumentationDiagram(spec("Invoices"));
    ArgumentCaptor<IModelElement> models = ArgumentCaptor.forClass(IModelElement.class);
    verify(diagrams, org.mockito.Mockito.times(4))
        .createDiagramElement(eq(diagram), models.capture());
    verify(models.getAllValues().get(0)).setName("Orders / a");
    verify(models.getAllValues().get(2)).setName("Invoices / a");
  }

  @Test
  void rejectsInvalidSpecsBeforeModelChanges() {
    String[] invalid = {
      "{\"width\":0}",
      "{\"height\":20000}",
      "{\"scale\":1.5}",
      "{\"width\":8192,\"height\":8192,\"scale\":4}",
      "{\"unknown\":true}",
      "{\"nodes\":[]}",
      "{\"nodes\":[{\"id\":\"same\"},{\"id\":\"same\"}]}",
      "{\"nodes\":[{\"id\":\"a\",\"kind\":\"invalid\"}]}",
      "{\"nodes\":[{\"id\":\"a\",\"fill\":\"red\"}]}",
      "{\"nodes\":[{\"id\":\"a\",\"bold\":\"true\"}]}",
      "{\"nodes\":[{\"id\":\"a\",\"x\":350}]}",
      "{\"nodes\":[{\"id\":\"a\",\"kind\":\"actor\",\"h\":70}]}",
      "{\"edges\":[{\"from\":\"a\",\"to\":\"missing\"}]}",
      "{\"edges\":[{\"from\":\"a\",\"to\":\"b\",\"points\":[[1,2]]}]}",
      "{\"edges\":[{\"from\":\"a\",\"to\":\"b\",\"points\":[[1,2],[900,2]]}]}"
    };
    for (String value : invalid) {
      JsonObject input = spec("Invalid");
      JsonParser.parseString(value)
          .getAsJsonObject()
          .entrySet()
          .forEach(entry -> input.add(entry.getKey(), entry.getValue()));
      assertThrows(
          IllegalArgumentException.class, () -> service.createDocumentationDiagram(input), value);
    }
    verifyNoInteractions(diagrams, factory);
  }

  @Test
  void rejectsExistingOutputWithoutModifyingIt() throws Exception {
    Path output = directory.resolve("Orders.png");
    Files.writeString(output, "keep this");
    assertThrows(
        IllegalArgumentException.class, () -> service.createDocumentationDiagram(spec("Orders")));
    assertEquals("keep this", Files.readString(output));
    verifyNoInteractions(diagrams, factory);
  }

  @Test
  void rejectsDuplicateDiagramAndModelNames() {
    when(diagram.getName()).thenReturn("Orders");
    when(project.toDiagramArray()).thenReturn(new IDiagramUIModel[] {diagram});
    assertThrows(
        IllegalArgumentException.class, () -> service.createDocumentationDiagram(spec("Orders")));
    when(project.toDiagramArray()).thenReturn(new IDiagramUIModel[0]);
    IModelElement model = mock(IModelElement.class);
    when(model.getName()).thenReturn("Orders / a");
    when(project.allLevelModelElementIterator()).thenReturn(List.of(model).iterator());
    assertThrows(
        IllegalArgumentException.class, () -> service.createDocumentationDiagram(spec("Orders")));
    verifyNoInteractions(diagrams, factory);
  }

  @Test
  void rollsBackOnlyNewModelsWhenOpenApiFails() throws Exception {
    doAnswer(
            call -> {
              throw new IllegalStateException("Cannot open diagram");
            })
        .when(diagrams)
        .openDiagram(diagram);
    assertThrows(
        IllegalStateException.class, () -> service.createDocumentationDiagram(spec("Orders")));
    verify(diagram).delete();
    ArgumentCaptor<IModelElement> models = ArgumentCaptor.forClass(IModelElement.class);
    verify(diagrams, org.mockito.Mockito.times(2))
        .createDiagramElement(eq(diagram), models.capture());
    for (IModelElement model : models.getAllValues()) {
      verify(model).delete();
    }
    assertFalse(Files.exists(directory.resolve("Orders.png")));
    try (java.util.stream.Stream<Path> files = Files.list(directory)) {
      assertEquals(0, files.count());
    }
  }

  @Test
  void savesOnEdtAndChecksActualProjectFile() throws Exception {
    Path output = directory.resolve("project.vpp");
    when(projects.saveProjectAs(any(File.class)))
        .thenAnswer(
            call -> {
              assertTrue(SwingUtilities.isEventDispatchThread());
              Files.writeString(call.<File>getArgument(0).toPath(), "test project");
              return true;
            });
    JsonObject result =
        JsonParser.parseString(service.saveDocumentationProject(output.toString()))
            .getAsJsonObject();
    assertTrue(result.get("saved").getAsBoolean());
    assertTrue(result.get("bytes").getAsLong() > 0);
    assertThrows(
        IllegalArgumentException.class, () -> service.saveDocumentationProject(output.toString()));
  }

  @Test
  void reportsFalseOrMissingProjectSave() {
    Path output = directory.resolve("project.vpp");
    assertThrows(
        IllegalStateException.class, () -> service.saveDocumentationProject(output.toString()));
    when(projects.saveProjectAs(any(File.class))).thenReturn(true);
    assertThrows(
        IllegalStateException.class, () -> service.saveDocumentationProject(output.toString()));
  }

  @Test
  void requiresAnOpenProjectForBothTools() {
    when(projects.getProject()).thenReturn(null);
    assertThrows(
        IllegalStateException.class, () -> service.createDocumentationDiagram(spec("Orders")));
    assertThrows(
        IllegalStateException.class,
        () -> service.saveDocumentationProject(directory.resolve("project.vpp").toString()));
    verifyNoInteractions(diagrams, factory);
  }

  @Test
  void enforcesAbsolutePathsExtensionsAndOptionalRoot() throws Exception {
    assertThrows(
        IllegalArgumentException.class, () -> DocumentationFiles.output("relative.png", ".png"));
    assertThrows(
        IllegalArgumentException.class,
        () -> DocumentationFiles.output(directory.resolve("wrong.exe").toString(), ".png"));
    String previous = System.getProperty("vp.mcp.outputDir");
    System.setProperty("vp.mcp.outputDir", directory.resolve("allowed").toString());
    try {
      assertThrows(
          IllegalArgumentException.class,
          () -> DocumentationFiles.output(directory.resolve("outside.png").toString(), ".png"));
      Path inside = directory.resolve("allowed/view.png");
      assertEquals(inside, DocumentationFiles.output(inside.toString(), ".png"));
    } finally {
      if (previous == null) {
        System.clearProperty("vp.mcp.outputDir");
      } else {
        System.setProperty("vp.mcp.outputDir", previous);
      }
    }
  }

  @Test
  void rendersEverySupportedShapeAndRoutedConnector() {
    JsonObject input = spec("All shapes");
    input.addProperty("width", 1200);
    input.addProperty("height", 500);
    JsonArray nodes = new JsonArray();
    String[] kinds = {"box", "actor", "usecase", "action", "decision", "start", "end", "note"};
    for (int index = 0; index < kinds.length; index++) {
      JsonObject node = new JsonObject();
      node.addProperty("id", "n" + index);
      node.addProperty("kind", kinds[index]);
      node.addProperty("text", index == 5 || index == 6 ? "" : "Editable\n---\n" + kinds[index]);
      node.addProperty("x", 20 + index * 145);
      node.addProperty("y", 150);
      node.addProperty("w", 130);
      node.addProperty("h", 180);
      nodes.add(node);
    }
    input.add("nodes", nodes);
    input.add(
        "edges",
        JsonParser.parseString(
            "[{\"from\":\"n0\",\"to\":\"n7\","
                + "\"dashed\":true,\"text\":\"Routed message\","
                + "\"points\":[[50,100],[1100,100],[1100,150]]}]"));
    BufferedImage image = DocumentationRenderer.render(new DocumentationSpec(input));
    assertEquals(2400, image.getWidth());
    assertEquals(1000, image.getHeight());
  }

  @Test
  void failsBeforeMutationWhenTextCannotFit() {
    JsonObject input = spec("Too small");
    input.getAsJsonArray("nodes").get(0).getAsJsonObject().addProperty("text", "Text ".repeat(400));
    assertThrows(IllegalArgumentException.class, () -> service.createDocumentationDiagram(input));
    verifyNoInteractions(diagrams, factory);
  }
}
