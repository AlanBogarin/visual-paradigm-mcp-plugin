package com.brunnen.vp.usecase.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vp.plugin.ApplicationManager;
import com.vp.plugin.DiagramManager;
import com.vp.plugin.ProjectManager;
import com.vp.plugin.diagram.IConnectorUIModel;
import com.vp.plugin.diagram.IDiagramElement;
import com.vp.plugin.diagram.IDiagramUIModel;
import com.vp.plugin.diagram.IInteractionDiagramUIModel;
import com.vp.plugin.diagram.IShapeTypeConstants;
import com.vp.plugin.diagram.IShapeUIModel;
import com.vp.plugin.diagram.shape.IActivityPartitionHeaderUIModel;
import com.vp.plugin.diagram.shape.IActivitySwimlane2CompartmentUIModel;
import com.vp.plugin.diagram.shape.IActivitySwimlane2NewUIModel;
import com.vp.plugin.diagram.shape.IClassUIModel;
import com.vp.plugin.model.IActivitySwimlane2;
import com.vp.plugin.model.IAssociation;
import com.vp.plugin.model.IAssociationEnd;
import com.vp.plugin.model.IClass;
import com.vp.plugin.model.IControlFlow;
import com.vp.plugin.model.IFrame;
import com.vp.plugin.model.IGeneralization;
import com.vp.plugin.model.IInteractionLifeLine;
import com.vp.plugin.model.IMessage;
import com.vp.plugin.model.IModelElement;
import com.vp.plugin.model.IProject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks native model APIs, EDT confinement, validation ordering and rollback. */
class UmlMcpToolsServiceTest {
  @TempDir Path directory;
  private DiagramManager diagrams;
  private IDiagramUIModel diagram;
  private UmlMcpToolsService service;
  private final List<IModelElement> factoryModels = new ArrayList<>();
  private final List<IShapeUIModel> views = new ArrayList<>();
  private final List<IConnectorUIModel> connectors = new ArrayList<>();

  @BeforeEach
  void setup() {
    ApplicationManager app = mock(ApplicationManager.class);
    ProjectManager projects = mock(ProjectManager.class);
    IProject project = mock(IProject.class);
    diagrams = mock(DiagramManager.class);
    diagram = mock(IDiagramUIModel.class);
    when(app.getProjectManager()).thenReturn(projects);
    when(projects.getProject()).thenReturn(project);
    when(app.getDiagramManager()).thenReturn(diagrams);
    when(project.toDiagramArray()).thenReturn(new IDiagramUIModel[0]);
    when(diagrams.createDiagram(anyString())).thenReturn(diagram);
    when(diagram.getId()).thenReturn("native-diagram");
    when(diagrams.createDiagramElement(any(IDiagramUIModel.class), any(IModelElement.class)))
        .thenAnswer(
            call -> {
              assertTrue(SwingUtilities.isEventDispatchThread());
              IModelElement model = call.getArgument(1);
              return view(
                  model instanceof IActivitySwimlane2
                      ? IActivitySwimlane2NewUIModel.class
                      : model instanceof IClass ? IClassUIModel.class : IShapeUIModel.class);
            });
    when(diagrams.createDiagramElement(any(IDiagramUIModel.class), anyString()))
        .thenAnswer(
            call ->
                view(
                    IShapeTypeConstants.SHAPE_TYPE_ACTIVITY_PARTITION_HEADER.equals(
                            call.getArgument(1))
                        ? IActivityPartitionHeaderUIModel.class
                        : IActivitySwimlane2CompartmentUIModel.class));
    when(diagrams.createConnector(
            any(IDiagramUIModel.class),
            any(IModelElement.class),
            any(IDiagramElement.class),
            any(IDiagramElement.class),
            any()))
        .thenAnswer(
            call -> {
              Class<? extends IConnectorUIModel> connectorType =
                  call.getArgument(1) instanceof IMessage
                      ? com.vp.plugin.diagram.connector.IMessageUIModel.class
                      : IConnectorUIModel.class;
              IConnectorUIModel connector = mock(connectorType, RETURNS_DEEP_STUBS);
              connectors.add(connector);
              return connector;
            });
    UmlMcpToolsService.NativeFactory factory =
        type -> {
          assertTrue(SwingUtilities.isEventDispatchThread());
          try {
            Class<?> modelType = Class.forName("com.vp.plugin.model.I" + type);
            IModelElement value = (IModelElement) mock(modelType, RETURNS_DEEP_STUBS);
            factoryModels.add(value);
            if (value instanceof IAssociation) {
              when(((IAssociation) value).getFromEnd()).thenReturn(mock(IAssociationEnd.class));
              when(((IAssociation) value).getToEnd()).thenReturn(mock(IAssociationEnd.class));
            }
            return value;
          } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
          }
        };
    service = new UmlMcpToolsService(app, factory);
  }

  private IShapeUIModel view(Class<? extends IShapeUIModel> type) {
    IShapeUIModel shape = mock(type, RETURNS_DEEP_STUBS);
    when(shape.getId()).thenReturn("view-" + views.size());
    views.add(shape);
    return shape;
  }

  private JsonObject input(String file) throws Exception {
    JsonObject input = UmlReferenceExamplesTest.example(file).getAsJsonObject("spec");
    input.addProperty("output", directory.resolve(file + ".png").toString());
    return input;
  }

  @Test
  void createsNativeClassMembersAndMultiplicity() throws Exception {
    JsonObject result =
        JsonParser.parseString(service.createDiagram("class", input("class-articles")))
            .getAsJsonObject();
    assertEquals("native-uml", result.get("modelMode").getAsString());
    List<IClass> classes = new ArrayList<>();
    for (IModelElement model : factoryModels) {
      if (model instanceof IClass) {
        classes.add((IClass) model);
      }
    }
    assertEquals(5, classes.size());
    for (IShapeUIModel shape : views) {
      verify(shape).setRequestResetCaption(true);
      verify(shape).setRequestResetCaptionSize(true);
      verify((IClassUIModel) shape).setDisplayAsRobustnessAnalysisIcon(false);
    }
    verify(classes.get(0), org.mockito.Mockito.times(8)).createAttribute();
    verify(classes.get(0), org.mockito.Mockito.times(9)).createOperation();
    verify(classes.get(4).createOperation(), org.mockito.Mockito.times(5)).setReturnType("boolean");
    long associations = factoryModels.stream().filter(m -> m instanceof IAssociation).count();
    assertEquals(3, associations);
    IAssociation association =
        (IAssociation)
            factoryModels.stream().filter(m -> m instanceof IAssociation).findFirst().orElseThrow();
    verify((IAssociationEnd) association.getFromEnd()).setMultiplicity("1");
    verify((IAssociationEnd) association.getToEnd()).setMultiplicity("0..*");
    assertTrue(Files.size(directory.resolve("class-articles.png")) > 1000);
  }

  @Test
  void usesNativeControlFlowsAndGuards() throws Exception {
    service.createDiagram("activity", input("activity-pos"));
    List<IControlFlow> flows = new ArrayList<>();
    for (IModelElement model : factoryModels) {
      if (model instanceof IControlFlow) {
        flows.add((IControlFlow) model);
      }
    }
    assertEquals(19, flows.size());
    verify(flows.get(4)).setGuard("[no]");
    assertFalse(factoryModels.stream().anyMatch(m -> m instanceof IAssociation));
    assertEquals(
        3, views.stream().filter(v -> v instanceof IActivityPartitionHeaderUIModel).count());
    assertEquals(
        3, views.stream().filter(v -> v instanceof IActivitySwimlane2CompartmentUIModel).count());
    IActivitySwimlane2NewUIModel lane = (IActivitySwimlane2NewUIModel) views.get(0);
    verify(lane).setVerticalPartitionIds(new String[] {"view-1", "view-3", "view-5"});
    verify(lane).setCompartmentIds(new String[] {"view-2", "view-4", "view-6"});
    // All setBounds calls take diagram coordinates. Wrong header offsets make VP
    // patch the lane layout on opening and shift its already-positioned actions.
    verify(views.get(1)).setBounds(40, 75, 460, 42);
    verify(views.get(3)).setBounds(500, 75, 460, 42);
    verify(views.get(4)).setBounds(500, 117, 460, 1601);
    verify(views.get(10), org.mockito.Mockito.times(2)).setBounds(610, 395, 240, 62);
    verify(views.get(11).getCaptionUIModel())
        .setSide(com.vp.plugin.diagram.ICaptionUIModel.SIDE_CENTER);
    for (IShapeUIModel v : views) {
      if (v instanceof IActivityPartitionHeaderUIModel) {
        verify(v).setRequestResetCaption(true);
        verify(v).setRequestResetCaptionSize(true);
      }
    }
  }

  @Test
  void usesNativeMessagesAndLifecycleActions() throws Exception {
    IInteractionDiagramUIModel sequence = mock(IInteractionDiagramUIModel.class);
    when(sequence.getRootFrame(true)).thenReturn(mock(IFrame.class));
    when(diagrams.createDiagram(anyString())).thenReturn(sequence);
    service.createDiagram("sequence", input("sequence-lifecycle"));
    List<IMessage> messages = new ArrayList<>();
    for (IModelElement model : factoryModels) {
      if (model instanceof IMessage) {
        messages.add((IMessage) model);
      }
    }
    assertEquals(7, messages.size());
    verify(messages.get(1)).setType(IMessage.TYPE_CREATE_MESSAGE);
    verify(messages.get(2)).setAsynchronous(true);
    verify(messages.get(3)).setType(IMessage.TYPE_RECURSIVE_MESSAGE);
    verify(messages.get(4)).setSequenceNumber("1.4");
    verify(sequence).setRequestRecalculateSequenceNumbers(false);
    verify(sequence).setShowMessageName(true);
    verify((IInteractionLifeLine) node("worker")).setStopped(true);
    for (IConnectorUIModel connector : connectors) {
      verify(connector).setRequestResetCaption(true);
      verify(connector).setRequestResetCaptionSize(true);
      verify(connector.getCaptionUIModel()).setVisible(true);
      verify((com.vp.plugin.diagram.connector.IMessageUIModel) connector)
          .setShowMessageName(
              com.vp.plugin.diagram.connector.IMessageUIModel.SHOW_MESSAGE_NAME_YES);
    }
  }

  @Test
  void ordinarySelfCallsUseSelfMessageRatherThanRecursiveExecution() throws Exception {
    service.createDiagram("sequence", input("sup-new"));
    List<IMessage> messages = new ArrayList<>();
    for (IModelElement model : factoryModels) {
      if (model instanceof IMessage) {
        messages.add((IMessage) model);
      }
    }
    verify(messages.get(1)).setType(IMessage.TYPE_SELF_MESSAGE);
    verify(messages.get(4)).setType(IMessage.TYPE_SELF_MESSAGE);
  }

  @Test
  void generalizationUsesVisualParadigmBaseToSpecializedConvention() throws Exception {
    service.createDiagram("usecase", input("usecase-relationships"));
    List<IGeneralization> generalizations = new ArrayList<>();
    for (IModelElement model : factoryModels) {
      if (model instanceof IGeneralization) {
        generalizations.add((IGeneralization) model);
      }
    }
    assertEquals(2, generalizations.size());
    IModelElement base = node("validate");
    verify(generalizations.get(0)).setFrom(base);
    verify(generalizations.get(0)).setTo(node("password"));
    verify(generalizations.get(1)).setFrom(base);
    verify(generalizations.get(1)).setTo(node("retina"));
  }

  private IModelElement node(String id) {
    return factoryModels.stream()
        .filter(
            model ->
                org.mockito.Mockito.mockingDetails(model).getInvocations().stream()
                    .anyMatch(
                        call ->
                            call.getMethod().getName().equals("setDescription")
                                && ("MCP_NODE:" + id).equals(call.getArgument(0))))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void rejectsBadLayoutsBeforeAnyNativeFactoryCall() throws Exception {
    JsonObject input = input("class-articles");
    input.getAsJsonArray("nodes").get(0).getAsJsonObject().addProperty("h", 20);
    assertThrows(IllegalArgumentException.class, () -> service.createDiagram("class", input));
    assertTrue(factoryModels.isEmpty());
    verify(diagrams, never()).createDiagram(anyString());
  }

  @Test
  void rollsBackNewNativeModelsAndDoesNotPublishFailedExport() throws Exception {
    doThrow(new IllegalStateException("OpenAPI failed")).when(diagrams).openDiagram(diagram);
    assertThrows(
        IllegalStateException.class,
        () -> service.createDiagram("activity", input("activity-airline")));
    for (IModelElement model : factoryModels) {
      verify(model).delete();
    }
    verify(diagram).delete();
    assertFalse(Files.exists(directory.resolve("activity-airline.png")));
    try (java.util.stream.Stream<Path> files = Files.list(directory)) {
      assertEquals(0, files.count());
    }
  }
}
