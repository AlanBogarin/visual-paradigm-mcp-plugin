# Native UML diagrams and reference examples

Version 0.3.0 adds native Visual Paradigm models for the four diagram families
in `references/`, alongside the original seven tools. The server exposes
thirteen tools at the same `/mcp` endpoint.

| Tool | Native model and content |
| --- | --- |
| `createUseCaseModel(spec)` | Complete use case graph: actors, cases, system boundaries, Association, Include, Extend and generalization; optional structured specifications |
| `createActivityDiagram(spec)` | Activity actions, initial/final nodes, decisions, merges, fork/join, guarded control flows and responsibility partitions |
| `createSequenceDiagram(spec)` | Interaction actors/lifelines, activations and ordered call, async, reply, create and delete messages |
| `createClassDiagram(spec)` | Classes with typed attributes, visibility, operations, ordered parameters, return types, associations, dependencies and multiplicities |
| `readUmlDiagram(diagramName)` | Actual native types, members, endpoints, guards, message properties and partition membership, including nested shapes |
| `getUseCaseSpecification(diagramName, useCaseId)` | Structured narrative persisted in the native use case description; accepts logical or VP model ID |

All creation tools accept one `spec` object. The complete nested schemas are
published in `tools/list` and bundled in
[`uml-schemas.json`](../src/main/resources/uml-schemas.json).
The executable inputs under [`examples/uml`](../examples/uml) contain
`{"tool": "...", "spec": {...}}`; send **only** `{"spec": ...}` as the tool
arguments. Fill the template's empty `output` with a new absolute `.png` path.

## Common format

Required fields are `name`, `output` and a nonempty `nodes` array. Each node
requires `id`, `kind` and `name`; an empty name is appropriate for control
markers. Edges require their own `id`, `from`, `to` and `kind`, with optional
`name`. IDs are local to the diagram and independent of visible captions.

```json
{
  "spec": {
    "name": "Customer classes",
    "output": "C:/Diagrams/customer-classes.png",
    "nodes": [
      {
        "id": "customer",
        "kind": "class",
        "name": "Customer",
        "attributes": [{"name": "name", "type": "String", "visibility": "private"}],
        "operations": [{"name": "save", "returnType": "boolean", "visibility": "public", "parameters": []}]
      }
    ]
  }
}
```

`fontSize` defaults to 16 and accepts 12-28; `scale` defaults to 2 and accepts
1-4. The renderer never shrinks text. Width and height are measured automatically
unless supplied; canvas dimensions must stay within 8192 units and 32 million
output pixels. Nodes accept optional `x`, `y`, `w`, `h` for deliberate layouts.
Class compartment height grows with the complete member list, including wrapped
parameter lists. Insufficient explicit sizes fail before project mutation.
Optional `title` sets the visible PNG heading independently of the unique
project diagram name; the example runner preserves the reference headings.

Edges accept optional polyline `points` (`[[x,y], ...]`) and `labelX`, `labelY`
for routing and positioning. Label coordinates identify the **top left** in
these tools, unlike the documentation canvas's baseline coordinate. The label
must fit the canvas and avoid node and other label bounds.

## Type-specific data

### Classes

Use `kind: "class"`. Attributes have `name`, `type`, optional `visibility`;
operations have `name`, `returnType`, optional `visibility` and `parameters`
containing `name`/`type`. Visibility is private by default, with public,
protected and package alternatives. Relation kinds are `association`,
`dependency` and `generalization`. Association `sourceMultiplicity` and
`targetMultiplicity` are properties of the native association ends.

The Artículos example preserves all five classes, 43 attributes, 34 operations,
three associations and four dependencies. Literal source anomalies such as
`tablaMarcas` and the type `nombre` remain visible; see the reference analysis.

### Activities

Node kinds are `action`, `initial`, `final`, `decision`, `merge`, `fork` and
`join`. Add `partitions: [{"id": "cashier", "name": "Cajero"}]`, and give
each node its `partitionId`. `row` selects a vertical layout row; `laneWidth`
defaults to 400. Use `x`/`y` to place parallel actions within one lane.
Control edges use `kind: "controlFlow"` and optional `guard`, such as `[sí]`.
Initial nodes cannot receive flows and activity finals cannot send them.

The Pasajes example demonstrates genuine parallel branches and synchronization.
POS demonstrates stock/payment guards, cancellation, a payment retry and two
finals. Its ambiguous rejection connection is normalized explicitly as documented
in source warning W09; it is not treated as a verbatim graph transcription.

### Sequences

Use ordered nodes with kinds `actor` or `lifeline`. Lifeline captions can use
the reference form `: iProveedores`. Their position is horizontal; message
order follows the **edge array**, independently of the visible string `number`.

Message kinds are `call`, `async`, `reply`, `create`, `delete`. Equal `from`
and `to` creates a self-message loop; a nested activation at that message
selects native recursive execution. Creation starts the target lifeline
at the message; destruction ends it with an X. Messages before creation or
after destruction are rejected. One operation per view keeps labels readable.

Optional `activations` contain `id`, `participantId`, `start`, `end`, `depth`.
Start/end are one-based message positions, not numeric conversions of message
labels. `depth` supports nested execution. If omitted, the tool creates a
continuous activation from the first to last event of each used object.
Supply explicit intervals for distinct calls, as in the Proveedores examples.

### Use cases and narrative

Use node kinds `actor`, `usecase`, `system`. A use case's `parentId` references
its system boundary and its bounds must fit that boundary. Relation kinds are
`association` (actor to case), `include`, `extend` (extending case to base), and
`generalization` between matching actor/case kinds. Extend and generalization map to VP's reversed
internal endpoint convention; the original PNG keeps the UML arrow direction.
An optional extension `condition` is stored on the native relation.

`specifications` links each narrative through `useCaseId`. Its eight sections
are the node name, `description`, `actors`, `preconditions`, `basicFlows` plus
`alternativeFlows`, `postconditions`, `tables` and `interfaces`. Basic steps
have stable IDs; alternatives can identify multiple `originStepIds`, an
unresolved `originPhase`, `returnStepId` and textual `outcome`. Unknown step
references fail validation. The Banks example retains all four basic flows
(13/11/12/15 steps), five alternatives and five interface views.

## Create and verify the examples in Visual Paradigm

Build and install the package, restart Visual Paradigm and open a project.
Save and close the existing session before installing. The installer refuses to
replace a loaded plugin. Open Visual Paradigm once after installation; reuse any
instance that already owns the workspace.
The following helper requires PowerShell 7. Use a fresh output directory:

```powershell
.\run.ps1 package -Offline
.\install-windows.ps1
.\examples\Test-McpConnection.ps1
.\examples\New-UmlExamples.ps1 -OutputDirectory C:\Diagrams\ReferenceRun -SaveProject
```

Omit `-Offline` if Maven needs to download dependencies. The examples helper
creates nine diagrams and PNGs, reads their native models back and verifies
logical IDs, class member counts, relationship endpoints, guards, sequence
numbers and multiplicities. It writes each input and native readback, the
stored Banks specification and an eight-section Markdown report, `manifest.json`
and a local `index.html` gallery. `-SaveProject` saves the entire open project
to a new `reference-examples.vpp`. Names receive a unique run prefix.

Use `-Templates class-articles,sup-new` for a subset. Templates can be regenerated
from the reviewed extraction with `python examples/Build-UmlReferenceInputs.py`
in the source repository; packaged users can use the already-generated JSONs.

## Verification and presentation boundaries

Validation and measured PNG rendering finish before creating models. Native
operations run on the Swing event dispatch thread. Failed creation attempts
roll back newly-created models and the diagram; incomplete rollback is reported.
Existing diagrams/files are never replaced. Output path confinement and link
checks are shared with the documentation tools.

Creation returns `modelMode: "native-uml"`, the PNG path, counts and a `quality`
object. Zero overlap/clipping counts refer to measured **node/text bounds in
the original specification export**, not a general UML correctness proof or an
assessment of every line intersection. Visual QA of the output remains necessary.

The PNG is an original rendering of the creation specification, not a Visual
Paradigm screenshot. Native VP styling and text metrics may differ. Subsequent
manual edits do not update an earlier PNG. Native models remain editable in
the `.vpp`; the JSON readback checks their actual semantics. Existing arbitrary
VP diagrams are readable but cannot be re-exported through these creation tools.
Edition-specific OpenAPI failures are reported instead of silently substituting
presentation rectangles.

The OpenAPI sequence implementation was checked against the installed Java 11
API and the [official sequence creation example](https://knowhow.visual-paradigm.com/openapi/sequence-diagram/).

Native generalization endpoints and shape fill settings were also checked against
the [official class example](https://knowhow.visual-paradigm.com/openapi/class-diagram/)
and [fill-color guide](https://knowhow.visual-paradigm.com/openapi/background-color/).
Native shapes request caption initialization as described in the
[caption placement example](https://knowhow.visual-paradigm.com/openapi/caption-placement/).
Activity lanes use native partition header and compartment views as well as
semantic partition membership. OpenAPI bounds use diagram coordinates for both
partition views and contained UML shapes; VP stores their parent offsets internally.
Native sequence names and captions are explicitly enabled. Destroy messages also
mark their target lifeline as stopped so that VP displays the destruction marker,
consistent with its [sequence notation guide](https://www.visual-paradigm.com/learning/handbooks/software-design-handbook/sequence-diagram.jsp).
