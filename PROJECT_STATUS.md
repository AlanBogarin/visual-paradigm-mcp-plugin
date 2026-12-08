# Project status

## Current version: 0.3.0 — 2026-10-28

The Java 11 MCP server exposes thirteen tools at `http://127.0.0.1:8080/mcp`.
The four reference families now have native UML creation tools: use cases,
activities, sequences and classes. Native readback and eight-section use case
specification retrieval are available alongside the original seven tools.

### Implementation and reference coverage

- Reviewed the six supplied references (65 PDF pages and one class image), with
  source evidence, normalized fixtures and ambiguities in `docs/REFERENCE_REQUIREMENTS.md`
  and `references/extracted/requirements.json`.
- Added nested discovery schemas, validation before mutation, readable measured
  PNG rendering, rollback and native model creation on the Swing event dispatch thread.
- Preserve class attributes/operations/parameters, multiplicities, guarded activity
  flows and partitions, numbered sequence messages/activations/object lifecycle,
  and use case relationships and structured narratives.
- Initialize native node and connector captions, center decision names, create
  actual partition headers/compartments and mark destroyed lifelines as stopped.
- Use VP's base-to-specific endpoint convention for Extend and generalization.
- Prevent Windows installation while VP is running, preserving loaded JARs and
  avoiding update/restart conflicts with the workspace owner.

### Validation and deployment

- `run.ps1 package -Offline`: 47 tests passed, no failures, errors or skipped tests.
- Google Java Format, Checkstyle and pre-commit checks passed.
- Installed the packaged JAR in Visual Paradigm CE 18.1 on Windows 11; the installed
  JAR hash matches the distribution. The application uses its bundled Java 11.
- The actual running endpoint discovers all thirteen tools.
- Created nine examples through MCP in a new project and verified native IDs,
  types, complete class signatures, endpoints, multiplicities, guards, partition
  membership, message numbers/types and stopped lifelines.
- Visually inspected all nine original PNGs against the reference layouts, plus
  representative native VP views. The PNGs retain 16-point text at scale 2.
- Closed and reopened the final VPP: all nine native diagrams and the complete
  Banks specification retained their semantic properties.
- Audited saved geometry: 33 activity nodes retain their expected coordinates,
  six partition headers and six compartments exist, and 85 named native captions
  have positive dimensions, including all 48 sequence messages.
- Confirmed one VP process owns the workspace; installer rejection with VP running
  was checked without changing the installed JAR.
- Final gallery and editable project: `output/uml/reference-final/index.html` and
  `output/uml/reference-final/reference-examples.vpp`. Validation JSONs are alongside them.
- Installable package: `target/visual-paradigm-mcp-plugin.zip`.

The PNGs render the input specification; later manual VP edits do not update them.
Native VP presentation can differ from the original PNG. Full `verify` coverage
and analysis gates, Linux and macOS are not claimed as validated. No commits,
pushes, remote changes or releases were performed.

## Historical snapshot: version 0.2.0

The embedded Java 11 server exposes seven tools over stateless Streamable HTTP at
`http://127.0.0.1:8080/mcp`: the five original use case tools plus
`createDocumentationDiagram` and `saveDocumentationProject`.

### Documentation integration — 2026-10-27

- Integrated the previously separate documentation extension into the existing
  plugin, with no additional listener, task-specific paths or automatic diagram deletion.
- Added complete nested JSON discovery schemas and validation before model creation.
- Added editable class-diagram documentation canvases with typed VP shapes,
  connectors, unique internal model names and separate visible captions.
- Added original PNG rendering with configurable scale, colors, wrapped text,
  compartment separators, routed connectors and final-segment arrow orientation.
- Added explicit project saves with OpenAPI result and nonempty-file verification.
- Rejected existing diagrams/files, invalid output extensions, symbolic links and
  detected path redirections; optional output confinement uses `vp.mcp.outputDir`.
- Added temporary-file cleanup and rollback attempts limited to newly created models.
- Added workflow, single-operation sequence and Gantt documentation examples, an
  invocation helper and guidance on native model/presentation differences.
- Closed finite HTTP response connections to avoid blocked persistent readers on unload.
- Updated the connection check to require all seven tools.

### Validation

- Windows 11; compiled with JDK 21 and release target 11.
- `run.ps1 package`: 35 tests passed, no failures or skipped tests.
- Tests cover real HTTP discovery/calls/errors/Unicode, actual PNG output, dimensions,
  specification rejection, duplicate names/files, EDT operations, saves and rollback.
- Packaged shaded JAR ran with Visual Paradigm CE 18.1's bundled Java 11.0.16.1.
- An isolated real HTTP listener discovered seven tools from the packaged JAR.
- Three example PNGs rendered with that Java runtime and were visually inspected:
  workflow 2000 x 800, sequence 2000 x 1200 and Gantt 2000 x 760 pixels.
- A temporary Windows junction was rejected by the output-path validator.
- Formatting, Checkstyle and pre-commit checks pass on changed/new public files.
- The installable ZIP includes the schema, new services, docs, examples and license
  notices; it does not bundle proprietary Visual Paradigm OpenAPI classes.

### Limits and deployment state

- The integrated plugin has not been installed/reloaded in the running user application.
  Save the current project, close VP, run `install-windows.ps1`, restart VP and reload
  the client's MCP connection. The existing installer backs up replaced plugin files.
- The earlier task-local documentation extension was exercised inside VP CE 18.1;
  the integrated services additionally have mocked OpenAPI tests and packaged runtime
  smoke checks. Those checks do not replace an in-application regression after reload.
- Documentation canvases illustrate UML/ER/sequences/Gantt; they are not native semantic
  sequence, ER or Gantt models. PNG presentation options can differ from native VP styling.
  Later manual VP edits do not update previously exported PNGs.
- The full `verify` lifecycle includes additional analysis/85% coverage gates and is
  not claimed as passing. Linux and macOS remain unvalidated.
- Pre-existing Maven warnings concern the proprietary OpenAPI `system` dependency,
  overlapping shaded metadata and an expired transitive metadata-repository certificate.
  Packaging succeeds without disabling TLS or suppressing those warnings.
- No commits, remote changes, pushes, releases or application-project edits are performed.

## Retained baseline behavior

- NanoHTTPD and Gson are bundled and relocated for VP's Java 11 runtime.
- JSON-RPC initialization, discovery, errors, UTF-8 and Host/Origin checks are retained.
- All actual VP operations run on the Swing event dispatch thread.
- Original use case modeling preserves VP's Extend endpoint convention, unambiguous
  actor/use case reuse, visible captions and actual-model reporting.
- The original five tools were previously exercised inside VP CE 18.1; the baseline
  had 21 automated tests before this integration.
- Windows installation/configuration helpers retain backups and optional client setup.
- Public documentation and code are in English; original provider attribution,
  Apache-2.0 license and third-party notices are preserved.
