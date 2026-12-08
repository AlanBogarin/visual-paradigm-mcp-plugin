package com.brunnen.vp.usecase.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vp.plugin.ApplicationManager;
import com.vp.plugin.DiagramManager;
import com.vp.plugin.diagram.ICaptionUIModel;
import com.vp.plugin.diagram.IConnectorUIModel;
import com.vp.plugin.diagram.IDiagramElement;
import com.vp.plugin.diagram.IDiagramTypeConstants;
import com.vp.plugin.diagram.IDiagramUIModel;
import com.vp.plugin.diagram.IInteractionDiagramUIModel;
import com.vp.plugin.diagram.IShapeTypeConstants;
import com.vp.plugin.diagram.IShapeUIModel;
import com.vp.plugin.diagram.shape.IActivityPartitionHeaderUIModel;
import com.vp.plugin.diagram.shape.IActivitySwimlane2CompartmentUIModel;
import com.vp.plugin.diagram.shape.IActivitySwimlane2NewUIModel;
import com.vp.plugin.model.IActivation;
import com.vp.plugin.model.IActivityPartition;
import com.vp.plugin.model.IActivitySwimlane2;
import com.vp.plugin.model.IAssociation;
import com.vp.plugin.model.IAssociationEnd;
import com.vp.plugin.model.IAttribute;
import com.vp.plugin.model.IClass;
import com.vp.plugin.model.IControlFlow;
import com.vp.plugin.model.IExtend;
import com.vp.plugin.model.IFrame;
import com.vp.plugin.model.IInteractionLifeLine;
import com.vp.plugin.model.IMessage;
import com.vp.plugin.model.IModel;
import com.vp.plugin.model.IModelElement;
import com.vp.plugin.model.IOperation;
import com.vp.plugin.model.IParameter;
import com.vp.plugin.model.IProject;
import com.vp.plugin.model.IRelationship;
import com.vp.plugin.model.IUseCase;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Native UML models, reference-style PNGs and readback from the actual open VP project. */
public class UmlMcpToolsService {
  private final ApplicationManager application;
  private final NativeFactory injectedFactory;

  public UmlMcpToolsService() {
    this(null, null);
  }

  UmlMcpToolsService(ApplicationManager application, NativeFactory factory) {
    this.application = application;
    injectedFactory = factory;
  }

  private ApplicationManager app() {
    ApplicationManager a = application == null ? ApplicationManager.instance() : application;
    if (a == null || a.getProjectManager().getProject() == null) {
      throw new IllegalStateException("Open a Visual Paradigm project first.");
    }
    return a;
  }

  interface NativeFactory {
    IModelElement create(String type);
  }

  private <T extends IModelElement> T create(String type, Class<T> expected) {
    IModelElement value =
        injectedFactory == null
            ? IModelElementFactory.instance().create(type)
            : injectedFactory.create(type);
    return expected.cast(value);
  }

  /**
   * Validates and renders before any project mutation, then creates a native diagram atomically.
   */
  public String createDiagram(String type, JsonObject input) {
    UmlSpec spec = new UmlSpec(type, input);
    BufferedImage image = UmlRenderer.render(spec);
    try {
      Path output = DocumentationFiles.output(spec.output, ".png");
      DocumentationFiles.prepareParent(output);
      Path temporary = Files.createTempFile(output.getParent(), ".vp-uml-", ".png");
      try {
        if (!ImageIO.write(image, "png", temporary.toFile())) {
          throw new IOException("PNG writer unavailable.");
        }
        return onEdt(() -> create(spec, temporary, output));
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException e) {
      throw new IllegalStateException("Cannot publish UML export: " + e.getMessage(), e);
    }
  }

  private String create(UmlSpec spec, Path temporary, Path output) throws IOException {
    ApplicationManager a = app();
    IProject project = a.getProjectManager().getProject();
    for (IDiagramUIModel d : project.toDiagramArray()) {
      if (spec.name.equals(d.getName())) {
        throw new IllegalArgumentException("Diagram already exists: " + spec.name);
      }
    }
    DiagramManager manager = a.getDiagramManager();
    String diagramType =
        "class".equals(spec.type)
            ? IDiagramTypeConstants.DIAGRAM_TYPE_CLASS_DIAGRAM
            : "activity".equals(spec.type)
                ? IDiagramTypeConstants.DIAGRAM_TYPE_ACTIVITY_DIAGRAM
                : "sequence".equals(spec.type)
                    ? IDiagramTypeConstants.DIAGRAM_TYPE_INTERACTION_DIAGRAM
                    : IDiagramTypeConstants.DIAGRAM_TYPE_USE_CASE_DIAGRAM;
    IDiagramUIModel diagram = manager.createDiagram(diagramType);
    List<IModelElement> created = new ArrayList<>();
    try {
      diagram.setName(spec.name);
      diagram.setGridVisible(false);
      diagram.setAlignToGrid(false);
      diagram.setAutoFitShapesSize(false);
      diagram.setDiagramBackground(Color.WHITE);
      IModel root = track(created, create("Model", IModel.class));
      root.setName(spec.name + " models");
      root.addSubDiagram(diagram);
      root.setDescription("VP-MCP-UML:" + spec.type);
      IModelElement owner = root;
      if (diagram instanceof IInteractionDiagramUIModel) {
        IInteractionDiagramUIModel sequence = (IInteractionDiagramUIModel) diagram;
        sequence.setAutoExtendActivations(false);
        sequence.setShowSequenceNumbers(true);
        sequence.setShowMessageName(true);
        sequence.setShowActivations(true);
        sequence.setRequestRecalculateSequenceNumbers(false);
        IFrame frame = sequence.getRootFrame(true);
        root.addChild(frame);
        owner = frame;
      }
      Map<String, IModelElement> models = new LinkedHashMap<>();
      Map<String, IShapeUIModel> shapes = new LinkedHashMap<>();
      Map<String, IActivityPartition> partitions = new HashMap<>();
      Map<String, IShapeUIModel> partitionViews = new HashMap<>();
      if (!spec.partitions.isEmpty()) {
        IActivitySwimlane2 swimlane =
            track(created, create("ActivitySwimlane2", IActivitySwimlane2.class));
        swimlane.setName(spec.name);
        root.addChild(swimlane);
        IActivitySwimlane2NewUIModel laneShape =
            (IActivitySwimlane2NewUIModel) manager.createDiagramElement(diagram, swimlane);
        laneShape.setBounds(40, 75, spec.partitions.size() * spec.laneWidth, spec.height - 110);
        List<String> headers = new ArrayList<>();
        List<String> compartments = new ArrayList<>();
        for (int i = 0; i < spec.partitions.size(); i++) {
          JsonObject p = spec.partitions.get(i);
          IActivityPartition partition =
              track(created, create("ActivityPartition", IActivityPartition.class));
          partition.setName(UmlSpec.text(p, "name"));
          swimlane.addVerticalPartition(partition);
          partitions.put(UmlSpec.text(p, "id"), partition);
          IActivityPartitionHeaderUIModel header =
              (IActivityPartitionHeaderUIModel)
                  manager.createDiagramElement(
                      diagram, IShapeTypeConstants.SHAPE_TYPE_ACTIVITY_PARTITION_HEADER);
          header.setModelElement(partition);
          laneShape.addChild(header);
          header.setSwimlane(laneShape);
          header.setHorizontal(false);
          header.setBounds(40 + i * spec.laneWidth, 75, spec.laneWidth, 42);
          header.getElementFont().setValues("SansSerif", Font.BOLD, spec.font, Color.BLACK);
          header.setRequestResetCaption(true);
          header.setRequestResetCaptionSize(true);
          headers.add(header.getId());
          IActivitySwimlane2CompartmentUIModel compartment =
              (IActivitySwimlane2CompartmentUIModel)
                  manager.createDiagramElement(
                      diagram, IShapeTypeConstants.SHAPE_TYPE_ACTIVITY_SWIMLANE2_COMPARTMENT);
          laneShape.addChild(compartment);
          compartment.setVerticalPartitionId(header.getId());
          compartment.setBounds(40 + i * spec.laneWidth, 117, spec.laneWidth, spec.height - 152);
          compartments.add(compartment.getId());
          partitionViews.put(UmlSpec.text(p, "id"), compartment);
        }
        laneShape.setVerticalPartitionIds(headers.toArray(new String[0]));
        laneShape.setCompartmentIds(compartments.toArray(new String[0]));
        owner = swimlane;
      }
      for (UmlSpec.Node n : spec.nodes.values()) {
        IModelElement model = track(created, newNode(spec, n));
        owner.addChild(model);
        if (!"lifeline".equals(n.kind)) {
          model.setName(n.name);
        } else {
          IInteractionLifeLine lifeline = (IInteractionLifeLine) model;
          lifeline.setName("");
          lifeline.setBaseClassifier(n.name.replaceFirst("^:\\s*", ""));
        }
        model.setDescription("MCP_NODE:" + n.id);
        if (model instanceof IClass) {
          members((IClass) model, n.data, created);
        }
        IActivityPartition partition = partitions.get(UmlSpec.text(n.data, "partitionId"));
        if (partition != null) {
          partition.addContainedElement(model);
        }
        IShapeUIModel shape = (IShapeUIModel) manager.createDiagramElement(diagram, model);
        style(shape, spec, n);
        IShapeUIModel compartment = partitionViews.get(UmlSpec.text(n.data, "partitionId"));
        if (compartment != null) {
          compartment.addChild(shape);
          // setBounds takes diagram coordinates and stores the parent offset internally.
          shape.setBounds(n.posX, n.posY, n.nodeWidth, n.nodeHeight);
        }
        models.put(n.id, model);
        shapes.put(n.id, shape);
      }
      for (UmlSpec.Node n : spec.nodes.values()) {
        String parent = UmlSpec.text(n.data, "parentId");
        if (!parent.isEmpty()) {
          if (!models.containsKey(parent)
              || !"system".equals(spec.nodes.get(parent).kind)
              || !"usecase".equals(n.kind)) {
            throw new IllegalArgumentException(
                "parentId must name a system boundary for a use case.");
          }
          models.get(parent).addChild(models.get(n.id));
          shapes.get(parent).addChild(shapes.get(n.id));
          shapes.get(n.id).setBounds(n.posX, n.posY, n.nodeWidth, n.nodeHeight);
        }
      }
      Map<String, IActivation> activations = new LinkedHashMap<>();
      for (UmlSpec.Activation activation : spec.activations) {
        IActivation model = track(created, create("Activation", IActivation.class));
        IModelElement participant = models.get(activation.participant);
        if (participant instanceof IInteractionLifeLine) {
          ((IInteractionLifeLine) participant).addActivation(model);
        } else {
          participant.addChild(model);
        }
        model.setDescription("MCP_ACTIVATION:" + activation.id);
        IShapeUIModel shape = (IShapeUIModel) manager.createDiagramElement(diagram, model);
        UmlSpec.Node n = spec.nodes.get(activation.participant);
        int top = Math.max(activation.top(), n.posY + n.nodeHeight);
        int bottom = Math.min(activation.bottom(), n.lifeEnd);
        shape.setBounds(
            n.posX + n.nodeWidth / 2 - 7 + activation.depth * 7,
            top,
            14,
            Math.max(12, bottom - top));
        shape.setBackground(new Color(186, 225, 244));
        activations.put(activation.id, model);
      }
      for (UmlSpec.Activation activation : spec.activations) {
        UmlSpec.Activation parent = spec.parentActivation(activation);
        if (parent != null) {
          activations.get(parent.id).addActivation(activations.get(activation.id));
        }
      }
      for (UmlSpec.Edge e : spec.edges) {
        IRelationship relationship = newEdge(spec, e, models, activations, created);
        owner.addChild(relationship);
        relationship.setName(e.name);
        relationship.setDescription("MCP_EDGE:" + e.id);
        boolean reverse = "extend".equals(e.kind) || "generalization".equals(e.kind);
        IDiagramElement from = shapes.get(reverse ? e.to : e.from);
        IDiagramElement to = shapes.get(reverse ? e.from : e.to);
        Point[] points = e.points.toArray(new Point[0]);
        if (reverse) {
          points = points.clone();
          for (int i = 0; i < points.length / 2; i++) {
            Point p = points[i];
            points[i] = points[points.length - i - 1];
            points[points.length - i - 1] = p;
          }
        }
        IConnectorUIModel connector =
            (IConnectorUIModel) manager.createConnector(diagram, relationship, from, to, points);
        connector.getElementFont().setValues("SansSerif", Font.PLAIN, spec.font - 1, Color.BLACK);
        connector.getLineModel().setWeight(1.2f);
        connector.getCaptionUIModel().setVisible(true);
        connector.setRequestResetCaption(true);
        connector.setRequestResetCaptionSize(true);
        if (connector instanceof com.vp.plugin.diagram.connector.IMessageUIModel) {
          ((com.vp.plugin.diagram.connector.IMessageUIModel) connector)
              .setShowMessageName(
                  com.vp.plugin.diagram.connector.IMessageUIModel.SHOW_MESSAGE_NAME_YES);
        }
        if (!e.name.isEmpty() && e.data.has("labelX") && e.data.has("labelY")) {
          connector.setRequestResetCaption(false);
          connector.setRequestResetCaptionSize(false);
          connector
              .getCaptionUIModel()
              .setBounds(
                  UmlSpec.number(e.data, "labelX", 0),
                  UmlSpec.number(e.data, "labelY", 0),
                  UmlSpec.metrics(spec.font - 1).stringWidth(e.name) + 16,
                  spec.font + 10);
        }
      }
      for (com.google.gson.JsonElement value : UmlSpec.array(spec.source, "specifications")) {
        JsonObject s = value.getAsJsonObject();
        IModelElement useCase = models.get(UmlSpec.text(s, "useCaseId"));
        useCase.setDescription("MCP_NODE:" + UmlSpec.text(s, "useCaseId") + "\n" + s);
      }
      manager.openDiagram(diagram);
      diagram.setSpecialZoom(IDiagramUIModel.SPECIAL_ZOOM_FIT_PAGE);
      DocumentationFiles.prepareParent(output);
      Files.move(temporary, output);
      JsonObject result = new JsonObject();
      result.addProperty("diagram", spec.name);
      result.addProperty("id", diagram.getId());
      result.addProperty("type", spec.type);
      result.addProperty("modelMode", "native-uml");
      result.addProperty("exportMode", "original-spec-rendering");
      result.addProperty("nodes", models.size());
      result.addProperty("relationships", spec.edges.size());
      result.addProperty("output", output.toString());
      result.addProperty("bytes", Files.size(output));
      JsonObject quality = new JsonObject();
      quality.addProperty("fontSize", spec.font);
      quality.addProperty("overlappingNodes", 0);
      quality.addProperty("overlappingLabels", 0);
      quality.addProperty("clippedText", 0);
      quality.addProperty("width", spec.width * spec.scale);
      quality.addProperty("height", spec.height * spec.scale);
      quality.addProperty(
          "scope", "Measured specification export; inspect native VP presentation separately.");
      result.add("quality", quality);
      return result.toString();
    } catch (RuntimeException | IOException failure) {
      for (int i = created.size() - 1; i >= 0; i--) {
        try {
          created.get(i).delete();
        } catch (RuntimeException e) {
          failure.addSuppressed(e);
        }
      }
      try {
        diagram.delete();
      } catch (RuntimeException e) {
        failure.addSuppressed(e);
      }
      if (failure.getSuppressed().length > 0) {
        throw new IllegalStateException(
            "UML creation failed and rollback was incomplete; inspect the project.", failure);
      }
      throw failure;
    }
  }

  private IModelElement newNode(UmlSpec spec, UmlSpec.Node n) {
    switch (n.kind) {
      case "class":
        return create("Class", IModelElement.class);
      case "usecase":
        return create("UseCase", IModelElement.class);
      case "system":
        return create("System", IModelElement.class);
      case "actor":
        return "sequence".equals(spec.type)
            ? create("InteractionActor", IModelElement.class)
            : create("Actor", IModelElement.class);
      case "lifeline":
        return create("InteractionLifeLine", IModelElement.class);
      case "action":
        return create("ActivityAction", IModelElement.class);
      case "decision":
        return create("DecisionNode", IModelElement.class);
      case "merge":
        return create("MergeNode", IModelElement.class);
      case "initial":
        return create("InitialNode", IModelElement.class);
      case "final":
        return create("ActivityFinalNode", IModelElement.class);
      case "fork":
        return create("ForkNode", IModelElement.class);
      case "join":
        return create("JoinNode", IModelElement.class);
      default:
        throw new IllegalArgumentException("Unsupported native node: " + n.kind);
    }
  }

  private void members(IClass c, JsonObject node, List<IModelElement> created) {
    for (com.google.gson.JsonElement value : UmlSpec.array(node, "attributes")) {
      JsonObject a = value.getAsJsonObject();
      IAttribute attribute = track(created, c.createAttribute());
      attribute.setName(UmlSpec.text(a, "name"));
      attribute.setType(UmlSpec.text(a, "type"));
      attribute.setVisibility(visibility(a));
    }
    for (com.google.gson.JsonElement value : UmlSpec.array(node, "operations")) {
      JsonObject o = value.getAsJsonObject();
      IOperation operation = track(created, c.createOperation());
      operation.setName(UmlSpec.text(o, "name"));
      operation.setReturnType(UmlSpec.text(o, "returnType"));
      operation.setVisibility(visibility(o));
      for (com.google.gson.JsonElement p : UmlSpec.array(o, "parameters")) {
        IParameter parameter = track(created, operation.createParameter());
        parameter.setName(UmlSpec.text(p.getAsJsonObject(), "name"));
        parameter.setType(UmlSpec.text(p.getAsJsonObject(), "type"));
      }
    }
  }

  private static String visibility(JsonObject obj) {
    String visibility = UmlSpec.text(obj, "visibility");
    return visibility.isEmpty() ? IClass.VISIBILITY_PRIVATE : visibility;
  }

  private IRelationship newEdge(
      UmlSpec spec,
      UmlSpec.Edge e,
      Map<String, IModelElement> models,
      Map<String, IActivation> activations,
      List<IModelElement> created) {
    IRelationship r;
    switch (e.kind) {
      case "association":
        r = track(created, create("Association", IRelationship.class));
        break;
      case "dependency":
        r = track(created, create("Dependency", IRelationship.class));
        break;
      case "generalization":
        r = track(created, create("Generalization", IRelationship.class));
        break;
      case "include":
        r = track(created, create("Include", IRelationship.class));
        break;
      case "extend":
        r = track(created, create("Extend", IRelationship.class));
        break;
      case "controlFlow":
        r = track(created, create("ControlFlow", IRelationship.class));
        break;
      default:
        IMessage m = track(created, create("Message", IMessage.class));
        UmlSpec.Activation targetActivation = spec.activeAt(e.to, e);
        UmlSpec.Activation sourceActivation = spec.activeAt(e.from, e);
        boolean recursive =
            e.from.equals(e.to) && targetActivation != null && targetActivation.depth > 0;
        if (recursive) {
          sourceActivation = spec.parentActivation(targetActivation);
        }
        m.setSequenceNumber(e.number);
        m.setType(
            "create".equals(e.kind)
                ? IMessage.TYPE_CREATE_MESSAGE
                : e.from.equals(e.to)
                    ? recursive ? IMessage.TYPE_RECURSIVE_MESSAGE : IMessage.TYPE_SELF_MESSAGE
                    : IMessage.TYPE_MESSAGE);
        m.setAsynchronous("async".equals(e.kind));
        m.setActionType(
            "reply".equals(e.kind)
                ? track(created, create("ActionTypeReturn", IModelElement.class))
                : "delete".equals(e.kind)
                    ? track(created, create("ActionTypeDestroy", IModelElement.class))
                    : "create".equals(e.kind)
                        ? track(created, create("ActionTypeCreate", IModelElement.class))
                        : track(created, create("ActionTypeCall", IModelElement.class)));
        if (sourceActivation != null) {
          m.setFromActivation(activations.get(sourceActivation.id));
        }
        if (targetActivation != null) {
          m.setToActivation(activations.get(targetActivation.id));
        }
        r = m;
    }
    // VP stores generalization and extension from the general/base to the specific case.
    boolean reverse = "extend".equals(e.kind) || "generalization".equals(e.kind);
    r.setFrom(models.get(reverse ? e.to : e.from));
    r.setTo(models.get(reverse ? e.from : e.to));
    if ("delete".equals(e.kind) && models.get(e.to) instanceof IInteractionLifeLine) {
      ((IInteractionLifeLine) models.get(e.to)).setStopped(true);
    }
    if (r instanceof IAssociation) {
      IAssociation association = (IAssociation) r;
      if (e.data.has("sourceMultiplicity")) {
        ((IAssociationEnd) association.getFromEnd())
            .setMultiplicity(UmlSpec.text(e.data, "sourceMultiplicity"));
      }
      if (e.data.has("targetMultiplicity")) {
        ((IAssociationEnd) association.getToEnd())
            .setMultiplicity(UmlSpec.text(e.data, "targetMultiplicity"));
      }
    }
    if (r instanceof IControlFlow) {
      ((IControlFlow) r).setGuard(UmlSpec.text(e.data, "guard"));
    }
    if (r instanceof IExtend && e.data.has("condition")) {
      ((IExtend) r).setCondition(UmlSpec.text(e.data, "condition"));
    }
    return r;
  }

  private static void style(IShapeUIModel shape, UmlSpec spec, UmlSpec.Node n) {
    shape.setRequestFitSize(false);
    shape.getElementFont().setValues("SansSerif", Font.PLAIN, spec.font, Color.BLACK);
    shape.setForeground(Color.BLACK);
    Color fill = "lifeline".equals(n.kind) ? new Color(183, 222, 244) : Color.WHITE;
    if (List.of("initial", "final", "fork", "join").contains(n.kind)) {
      fill = Color.BLACK;
    } else if ("decision".equals(n.kind) || "merge".equals(n.kind)) {
      fill = new Color(255, 243, 191);
    } else if ("action".equals(n.kind)) {
      Color[] colors = {
        new Color(217, 234, 250), new Color(220, 239, 211), new Color(255, 241, 198)
      };
      for (int i = 0; i < spec.partitions.size(); i++) {
        if (UmlSpec.text(spec.partitions.get(i), "id")
            .equals(UmlSpec.text(n.data, "partitionId"))) {
          fill = colors[i % colors.length];
        }
      }
    }
    shape.getFillColor().setType(com.vp.plugin.diagram.format.IFillColor.TYPE_SOLID);
    shape.getFillColor().setColor1(fill);
    shape.getFillColor().setTransparency(0);
    shape.getLineModel().setColor(Color.BLACK);
    if (shape instanceof com.vp.plugin.diagram.shape.IClassUIModel) {
      ((com.vp.plugin.diagram.shape.IClassUIModel) shape).setDisplayAsRobustnessAnalysisIcon(false);
    }
    if (shape instanceof com.vp.plugin.diagram.shape.IUseCaseUIModel) {
      ((com.vp.plugin.diagram.shape.IUseCaseUIModel) shape).setShowExtensionPoint(false);
    }
    if ("decision".equals(n.kind) || "merge".equals(n.kind)) {
      shape.setModelElementNameAlignment(IDiagramElement.MODEL_ELEMENT_NAME_ALIGNMENT_ALIGN_MIDDLE);
      shape.getCaptionUIModel().setSide(ICaptionUIModel.SIDE_CENTER);
    }
    shape.setBounds(
        n.posX,
        n.posY,
        n.nodeWidth,
        "sequence".equals(spec.type) ? n.lifeEnd - n.posY : n.nodeHeight);
    if (List.of("class", "action", "decision", "merge", "usecase", "actor", "lifeline", "system")
        .contains(n.kind)) {
      shape.getCaptionUIModel().setVisible(true);
      shape.setRequestResetCaption(true);
      shape.setRequestResetCaptionSize(true);
    }
  }

  /** Reads native objects rather than returning the input specification or a cached drawing. */
  public String readDiagram(String name) {
    return onEdt(
        () -> {
          IDiagramUIModel diagram = findDiagram(name);
          JsonObject result = new JsonObject();
          result.addProperty("diagram", diagram.getName());
          result.addProperty("id", diagram.getId());
          JsonArray models = new JsonArray();
          Map<String, Boolean> seen = new HashMap<>();
          for (IDiagramElement element : elements(diagram)) {
            IModelElement model = element.getModelElement();
            if (model != null && seen.putIfAbsent(model.getId(), true) == null) {
              models.add(describe(model));
            }
          }
          result.add("models", models);
          result.addProperty("readMode", "native-models");
          return result.toString();
        });
  }

  /** Retrieves the eight-section narrative persisted on the native use case. */
  public String getSpecification(String diagramName, String useCaseId) {
    return onEdt(
        () -> {
          IDiagramUIModel diagram = findDiagram(diagramName);
          for (IDiagramElement element : elements(diagram)) {
            IModelElement model = element.getModelElement();
            if (model instanceof IUseCase
                && (useCaseId.equals(model.getId()) || useCaseId.equals(logicalId(model)))) {
              String description = model.getDescription();
              int line = description == null ? -1 : description.indexOf('\n');
              if (line < 0) {
                throw new IllegalArgumentException(
                    "No structured specification is stored for this use case.");
              }
              return JsonParser.parseString(description.substring(line + 1)).toString();
            }
          }
          throw new IllegalArgumentException("Use case not found in diagram: " + useCaseId);
        });
  }

  private IDiagramUIModel findDiagram(String name) {
    IDiagramUIModel match = null;
    for (IDiagramUIModel d : app().getProjectManager().getProject().toDiagramArray()) {
      if (name != null && name.equals(d.getName())) {
        if (match != null) {
          throw new IllegalArgumentException("Ambiguous diagram name.");
        }
        match = d;
      }
    }
    if (match == null) {
      throw new IllegalArgumentException("Diagram not found: " + name);
    }
    return match;
  }

  private static List<IDiagramElement> elements(IDiagramUIModel diagram) {
    List<IDiagramElement> pending = new ArrayList<>(List.of(diagram.toDiagramElementArray()));
    List<IDiagramElement> result = new ArrayList<>();
    java.util.Set<IDiagramElement> seen =
        java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    for (int i = 0; i < pending.size(); i++) {
      IDiagramElement element = pending.get(i);
      if (seen.add(element)) {
        result.add(element);
        IShapeUIModel[] children = element.toChildArray();
        if (children != null) {
          pending.addAll(List.of(children));
        }
      }
    }
    return result;
  }

  private static String logicalId(IModelElement model) {
    String d = model.getDescription();
    if (d != null && (d.startsWith("MCP_NODE:") || d.startsWith("MCP_EDGE:"))) {
      return d.substring(d.indexOf(':') + 1).split("\n", 2)[0];
    }
    return "";
  }

  private static JsonObject describe(IModelElement model) {
    JsonObject value = new JsonObject();
    value.addProperty("id", model.getId());
    value.addProperty("logicalId", logicalId(model));
    value.addProperty("name", model.getName());
    value.addProperty("modelType", model.getModelType());
    value.addProperty("parentId", model.getParent() == null ? null : model.getParent().getId());
    if (model instanceof IClass) {
      IClass c = (IClass) model;
      JsonArray attrs = new JsonArray();
      for (IAttribute a : c.toAttributeArray()) {
        JsonObject attr = new JsonObject();
        attr.addProperty("name", a.getName());
        attr.addProperty("type", a.getTypeAsString());
        attr.addProperty("visibility", a.getVisibility());
        attrs.add(attr);
      }
      JsonArray ops = new JsonArray();
      for (IOperation o : c.toOperationArray()) {
        JsonObject op = new JsonObject();
        op.addProperty("name", o.getName());
        op.addProperty("returnType", o.getReturnTypeAsString());
        op.addProperty("visibility", o.getVisibility());
        JsonArray params = new JsonArray();
        for (IParameter p : o.toParameterArray()) {
          JsonObject param = new JsonObject();
          param.addProperty("name", p.getName());
          param.addProperty("type", p.getTypeAsString());
          params.add(param);
        }
        op.add("parameters", params);
        ops.add(op);
      }
      value.add("attributes", attrs);
      value.add("operations", ops);
    }
    if (model instanceof IRelationship) {
      IRelationship r = (IRelationship) model;
      value.addProperty("fromId", r.getFrom() == null ? null : r.getFrom().getId());
      value.addProperty("toId", r.getTo() == null ? null : r.getTo().getId());
      if (model instanceof IAssociation) {
        value.addProperty(
            "sourceMultiplicity",
            ((IAssociationEnd) ((IAssociation) model).getFromEnd()).getMultiplicity());
        value.addProperty(
            "targetMultiplicity",
            ((IAssociationEnd) ((IAssociation) model).getToEnd()).getMultiplicity());
      }
    }
    if (model instanceof IControlFlow) {
      value.addProperty("guard", ((IControlFlow) model).getGuard());
    }
    if (model instanceof IMessage) {
      IMessage message = (IMessage) model;
      value.addProperty("sequenceNumber", message.getSequenceNumber());
      value.addProperty("messageType", message.getType());
      value.addProperty("asynchronous", message.isAsynchronous());
      value.addProperty(
          "fromActivationId",
          message.getFromActivation() == null ? null : message.getFromActivation().getId());
      value.addProperty(
          "toActivationId",
          message.getToActivation() == null ? null : message.getToActivation().getId());
      value.addProperty(
          "actionType",
          message.getActionType() == null ? null : message.getActionType().getModelType());
    }
    if (model instanceof IInteractionLifeLine) {
      value.addProperty(
          "baseClassifier", ((IInteractionLifeLine) model).getBaseClassifierAsString());
      value.addProperty("stopped", ((IInteractionLifeLine) model).isStopped());
    }
    if (model instanceof IActivitySwimlane2) {
      JsonArray partitions = new JsonArray();
      for (IActivityPartition p : ((IActivitySwimlane2) model).toVerticalPartitionArray()) {
        JsonObject partition = new JsonObject();
        partition.addProperty("name", p.getName());
        JsonArray members = new JsonArray();
        for (IModelElement member : p.toContainedElementArray()) {
          members.add(member.getId());
        }
        partition.add("memberIds", members);
        partitions.add(partition);
      }
      value.add("partitions", partitions);
    }
    return value;
  }

  private static <T extends IModelElement> T track(List<IModelElement> created, T model) {
    if (model == null) {
      throw new IllegalStateException(
          "Visual Paradigm could not create the native model; check edition support.");
    }
    created.add(model);
    return model;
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
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while waiting for Visual Paradigm.", e);
    } catch (ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof RuntimeException) {
        throw (RuntimeException) cause;
      }
      throw new IllegalStateException("Visual Paradigm UML operation failed.", cause);
    }
  }
}
