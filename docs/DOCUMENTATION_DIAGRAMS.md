# Documentation canvases and exports

Version 0.2.0 integrates the documentation extension into the existing MCP server
at `http://127.0.0.1:8080/mcp`. No second listener, additional plugin or task-specific
directory is needed. The five use case tools remain available.

## Create and export

Call `createDocumentationDiagram` with a `spec` object. The tool validates the whole
specification and renders its PNG before creating models. It then creates an editable
class-diagram canvas through Visual Paradigm OpenAPI, adds its shapes and connectors,
opens the diagram and publishes the PNG. It returns JSON text containing `diagram`,
`id`, `nodes`, `edges`, `output`, `bytes` and `exportMode` (`documentation-canvas`).

```json
{
  "spec": {
    "name": "Order workflow",
    "output": "C:/Diagrams/order-workflow.png",
    "width": 800,
    "height": 300,
    "scale": 2,
    "nodes": [
      {"id": "entry", "kind": "action", "text": "Enter order", "x": 40, "y": 100, "w": 200, "h": 80},
      {"id": "save", "kind": "action", "text": "Save order", "x": 480, "y": 100, "w": 200, "h": 80}
    ],
    "edges": [{"from": "entry", "to": "save", "text": "Valid data"}]
  }
}
```

Coordinates use canvas units; this example exports a 1600 x 600 pixel PNG. Paths
refer to the machine running Visual Paradigm. Parent directories are created.

## Specification

`tools/list` includes the complete nested JSON schema. Its bundled source is
[`documentation-schema.json`](../src/main/resources/documentation-schema.json).

| Property | Meaning and defaults |
| --- | --- |
| `name`, `output`, `nodes` | Required nonempty diagram name, new absolute `.png` path and nonempty node array |
| `width`, `height`, `scale` | Defaults 1100, 700, 2; canvas dimensions 64–8192 and scale 1–4; at most 32 million output pixels |
| `edges` | Optional connector array; at most 1500 edges and 500 nodes |

Each node has a unique `id`. Supported `kind` values are `box` (default), `actor`,
`usecase`, `action`, `decision`, `start`, `end` and `note`.

| Node property | Meaning and defaults |
| --- | --- |
| `text` | Visible text, including Unicode, explicit newlines and `---` compartment separators; default empty |
| `x`, `y`, `w`, `h` | Defaults 20, 20, 200, 70; actor height defaults to 120 and must be at least 100 |
| `font`, `bold`, `left` | Font size 14, normal weight, centered text; `left` aligns text to the left |
| `fill`, `stroke`, `color` | `#RRGGBB` colors, default `#FFFFFF`, `#334155`, `#111827` |
| `invisible` | Hide the border; the fill and text remain visible |

Text in the PNG wraps and shrinks down to size 6 when needed. If it cannot fit,
the call fails before model creation. Explicitly size nodes for readable text.
Use empty text for start/end markers. All nodes must fit inside the canvas.

Edges require `from` and `to` node IDs. Optional properties are `text`, `font`
(default 12), `color` (`#475569`), `dashed` (false), `arrow` (true), `labelX`,
`labelY` and `points`. Label coordinates specify its left edge and baseline.
`points` is an array of at least two `[x,y]` coordinates, including both endpoints;
without it, a straight connector meets the shape boundaries. Arrow orientation
uses the last segment. Unknown fields, wrong types and invalid references fail.

## Native project and presentation boundaries

The PNG is an original Java2D rendering of the validated documentation specification.
It does not use a CE screenshot or alter, crop, cover or remove a watermark.

The editable VP view uses a class-diagram canvas, typed shapes where supported
and association connectors. Internal node model names use `diagram name / node id`;
visible text is stored separately on each shape. This preserves repeated visible
labels without relying on VP's automatic model renaming.

These documentation views can illustrate classes, sequences, architecture, workflows,
data relationships and schedules. They are presentation drawings: they do not create
native sequence messages, class attributes, ER constraints or Gantt tasks. Use the
original five tools for semantic use case models and Include/Extend relationships.

Version 0.3.0 also provides dedicated [native UML tools](NATIVE_UML.md) for
semantic classes, activities and sequences, plus complete use case graphs.
The documentation canvas remains available for presentation drawings.

PNG-only presentation features include dashed lines, arrowheads, explicit connector
label positioning and automatic text wrapping/shrinking. Native VP layout and styling
can differ. The PNG represents the creation specification; later manual edits to the
VP project do not update it. The tool does not export arbitrary existing diagrams.

For a sequence, create a separate specification, diagram and PNG for each operation
or section. Keep messages numbered and ordered vertically. Do not compress an entire
application's sequences into one image.

## Save the editable project

```json
{"path": "C:/Diagrams/order-project.vpp"}
```

Pass these arguments to `saveDocumentationProject`. This saves the entire currently
open project, including any existing unsaved changes, and changes its current save
location. A successful result contains `saved: true`, `path` and a positive `bytes`
count. A false OpenAPI result, missing file or zero-length file is an error. Exporting
a PNG by itself does not save the project.

## File handling and failures

- Existing diagrams and model names are rejected, rather than deleted or replaced.
- Existing output files are rejected; use a fresh name for each PNG and VPP snapshot.
- Outputs must be absolute with the matching `.png` or `.vpp` extension. Symbolic
  links and detected redirected paths, including Windows junctions, are rejected.
- Optionally restrict both tools with the JVM option `-Dvp.mcp.outputDir=C:/Diagrams`.
  Without it, the explicitly supplied absolute output path determines the destination.
- PNG publication uses a temporary file and a non-replacing move. On creation failure,
  the service attempts to delete only the diagram/models it just created. An incomplete
  rollback is reported explicitly. Temporary exports are cleaned up.
- OpenAPI operations and project saves run on the Swing event dispatch thread.

The local server's existing Host/Origin checks, UTF-8 handling and 1 MiB request limit
also apply to these tools. As with the original tools, an open VP project is required.

## Runnable examples

With the updated plugin installed and a project open:

```powershell
.\examples\Test-McpConnection.ps1
.\examples\New-DocumentationExample.ps1 -Template workflow -OutputDirectory C:\Diagrams
.\examples\New-DocumentationExample.ps1 -Template sequence -OutputDirectory C:\Diagrams
.\examples\New-DocumentationExample.ps1 -Template gantt -OutputDirectory C:\Diagrams
```

The creation helper chooses unique diagram/output names and returns the tool result.
Add `-SaveProject` to save a new VPP snapshot after diagram creation. It writes only
when invoked; the connection check remains read-only unless its optional creation flag
is passed. Restart Visual Paradigm after installing the updated ZIP, then reload the
MCP connection in your client so it discovers all thirteen tools in version 0.3.0.
