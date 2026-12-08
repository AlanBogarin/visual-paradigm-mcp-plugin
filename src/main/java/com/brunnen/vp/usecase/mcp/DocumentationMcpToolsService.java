package com.brunnen.vp.usecase.mcp;

import com.google.gson.JsonObject;
import com.vp.plugin.ApplicationManager;
import com.vp.plugin.DiagramManager;
import com.vp.plugin.diagram.IConnectorUIModel;
import com.vp.plugin.diagram.IDiagramElement;
import com.vp.plugin.diagram.IDiagramTypeConstants;
import com.vp.plugin.diagram.IDiagramUIModel;
import com.vp.plugin.diagram.IShapeUIModel;
import com.vp.plugin.model.IAssociation;
import com.vp.plugin.model.IModelElement;
import com.vp.plugin.model.IProject;
import com.vp.plugin.model.factory.IModelElementFactory;
import java.awt.Color;
import java.awt.Font;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Editable VP documentation canvases with original PNG exports and explicit project saves. */
public class DocumentationMcpToolsService {
  private final ApplicationManager application;
  private final ModelFactory factory;

  /** Resolves the installed OpenAPI lazily, after Visual Paradigm has loaded the plugin. */
  public DocumentationMcpToolsService() {
    this(
        null,
        new ModelFactory() {
          @Override
          public IModelElement create(String kind) {
            IModelElementFactory models = IModelElementFactory.instance();
            switch (kind) {
              case "actor":
                return models.createActor();
              case "usecase":
                return models.createUseCase();
              case "action":
                return models.createActionState();
              case "decision":
                return models.createDecisionNode();
              case "start":
                return models.createInitialNode();
              case "end":
                return models.createActivityFinalNode();
              case "note":
                return models.createNOTE();
              default:
                return models.createRectangle();
            }
          }

          @Override
          public IAssociation association() {
            return IModelElementFactory.instance().createAssociation();
          }
        });
  }

  DocumentationMcpToolsService(ApplicationManager application, ModelFactory factory) {
    this.application = application;
    this.factory = factory;
  }

  interface ModelFactory {
    IModelElement create(String kind);

    IAssociation association();
  }

  /**
   * Validates, creates an editable documentation view, then publishes its PNG without overwrite.
   */
  public String createDocumentationDiagram(JsonObject specification) {
    DocumentationSpec spec = new DocumentationSpec(specification);
    try {
      Path output = DocumentationFiles.output(spec.output, ".png");
      BufferedImage image = DocumentationRenderer.render(spec);
      DocumentationFiles.prepareParent(output);
      Path temporary = Files.createTempFile(output.getParent(), ".vp-mcp-", ".png");
      try {
        if (!ImageIO.write(image, "png", temporary.toFile())) {
          throw new IOException("PNG writer is unavailable.");
        }
        return onEdt(() -> create(spec, temporary, output));
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException e) {
      throw new IllegalStateException("Cannot export documentation diagram: " + e.getMessage(), e);
    }
  }

  /** Saves the entire current project to a new absolute .vpp path and checks the OpenAPI result. */
  public String saveDocumentationProject(String value) {
    return onEdt(
        () -> {
          ApplicationManager app = application();
          project(app);
          Path output = DocumentationFiles.output(value, ".vpp");
          DocumentationFiles.prepareParent(output);
          if (!app.getProjectManager().saveProjectAs(output.toFile())) {
            throw new IllegalStateException("Visual Paradigm did not save the project.");
          }
          if (!Files.isRegularFile(output) || Files.size(output) == 0) {
            throw new IllegalStateException(
                "Visual Paradigm reported success but no nonempty .vpp exists.");
          }
          JsonObject result = new JsonObject();
          result.addProperty("saved", true);
          result.addProperty("path", output.toString());
          result.addProperty("bytes", Files.size(output));
          return result.toString();
        });
  }

  private String create(DocumentationSpec spec, Path temporary, Path output) throws IOException {
    ApplicationManager app = application();
    IProject project = project(app);
    for (IDiagramUIModel diagram : project.toDiagramArray()) {
      if (spec.name.equals(diagram.getName())) {
        throw new IllegalArgumentException("Diagram already exists: " + spec.name);
      }
    }
    Iterator<?> existing = project.allLevelModelElementIterator();
    while (existing.hasNext()) {
      IModelElement model = (IModelElement) existing.next();
      for (DocumentationSpec.Node node : spec.nodes.values()) {
        if (modelName(spec, node).equals(model.getName())) {
          throw new IllegalArgumentException("Model already exists: " + model.getName());
        }
      }
    }
    DiagramManager diagrams = app.getDiagramManager();
    IDiagramUIModel diagram =
        diagrams.createDiagram(IDiagramTypeConstants.DIAGRAM_TYPE_CLASS_DIAGRAM);
    List<IModelElement> created = new ArrayList<>();
    try {
      diagram.setName(spec.name);
      diagram.setGridVisible(false);
      diagram.setAlignToGrid(false);
      diagram.setAutoFitShapesSize(false);
      diagram.setDiagramBackground(Color.WHITE);
      Map<String, IDiagramElement> shapes = new HashMap<>();
      for (DocumentationSpec.Node node : spec.nodes.values()) {
        IModelElement model = factory.create(node.kind);
        created.add(model);
        model.setName(modelName(spec, node));
        IShapeUIModel shape = (IShapeUIModel) diagrams.createDiagramElement(diagram, model);
        shape.setBounds(node.posX, node.posY, node.width, node.height);
        shape.setRequestFitSize(false);
        shape.setRequestResetCaptionFitWidth(false);
        shape.setBackground(node.fill);
        shape.setForeground(node.stroke);
        shape
            .getElementFont()
            .setValues("SansSerif", node.bold ? Font.BOLD : Font.PLAIN, node.font, node.color);
        shape.getLineModel().setWeight(1.2f);
        shape.setModelElementNameAlignment(
            IDiagramElement.MODEL_ELEMENT_NAME_ALIGNMENT_ALIGN_MIDDLE);
        shape.setCustomText(node.text);
        if (node.invisible) {
          shape.getLineModel().setTransparency(100);
        }
        shapes.put(node.id, shape);
      }
      for (DocumentationSpec.Edge edge : spec.edges) {
        IAssociation association = factory.association();
        created.add(association);
        association.setName(edge.text);
        IDiagramElement from = shapes.get(edge.from);
        IDiagramElement to = shapes.get(edge.to);
        association.setFrom(from.getModelElement());
        association.setTo(to.getModelElement());
        IConnectorUIModel connector =
            (IConnectorUIModel)
                diagrams.createConnector(
                    diagram,
                    association,
                    from,
                    to,
                    edge.points.isEmpty() ? null : edge.points.toArray(new Point[0]));
        connector.setConnectorStyle(IConnectorUIModel.CS_OBLIQUE);
        connector.getElementFont().setValues("SansSerif", Font.PLAIN, edge.font, edge.color);
        connector.getLineModel().setColor(edge.color);
        connector.getLineModel().setWeight(1.3f);
      }
      diagrams.openDiagram(diagram);
      DocumentationFiles.prepareParent(output);
      long bytes = Files.size(temporary);
      Files.move(temporary, output);
      JsonObject result = new JsonObject();
      result.addProperty("diagram", spec.name);
      result.addProperty("id", diagram.getId());
      result.addProperty("nodes", shapes.size());
      result.addProperty("edges", spec.edges.size());
      result.addProperty("output", output.toString());
      result.addProperty("bytes", bytes);
      result.addProperty("exportMode", "documentation-canvas");
      return result.toString();
    } catch (RuntimeException | IOException e) {
      rollback(diagram, created, e);
      throw e;
    }
  }

  private static String modelName(DocumentationSpec spec, DocumentationSpec.Node node) {
    return spec.name + " / " + node.id;
  }

  private static void rollback(
      IDiagramUIModel diagram, List<IModelElement> created, Exception failure) {
    try {
      diagram.delete();
    } catch (RuntimeException e) {
      failure.addSuppressed(e);
    }
    for (int index = created.size() - 1; index >= 0; index--) {
      try {
        created.get(index).delete();
      } catch (RuntimeException e) {
        failure.addSuppressed(e);
      }
    }
    if (failure.getSuppressed().length > 0) {
      throw new IllegalStateException(
          "Diagram creation failed and rollback was incomplete; "
              + "inspect the current project before saving.",
          failure);
    }
  }

  private ApplicationManager application() {
    ApplicationManager result = application == null ? ApplicationManager.instance() : application;
    if (result == null) {
      throw new IllegalStateException("Visual Paradigm is not ready. Open a project first.");
    }
    return result;
  }

  private static IProject project(ApplicationManager app) {
    IProject project = app.getProjectManager().getProject();
    if (project == null) {
      throw new IllegalStateException(
          "No project is open. Open a project in Visual Paradigm first.");
    }
    return project;
  }

  private static <T> T onEdt(Callable<T> operation) {
    FutureTask<T> task = new FutureTask<>(operation);
    if (SwingUtilities.isEventDispatchThread()) {
      task.run();
    } else {
      SwingUtilities.invokeLater(task);
    }
    try {
      return task.get();
    } catch (InterruptedException e) {
      task.cancel(false);
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while waiting for Visual Paradigm.", e);
    } catch (ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof RuntimeException) {
        throw (RuntimeException) cause;
      }
      throw new IllegalStateException(
          "Visual Paradigm operation failed: " + cause.getMessage(), cause);
    }
  }
}
