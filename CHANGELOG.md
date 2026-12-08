# Changelog

## 0.3.0 — Native UML diagrams

- Add native class, activity, sequence and complete use case creation tools with full discovery schemas; expose thirteen tools on the existing endpoint.
- Create actual class members, parameters, association ends, activity partitions/control flows, lifelines, activations and typed messages.
- Preserve Visual Paradigm's internal base-to-specific endpoint convention for Extend and generalization while rendering the UML arrow direction.
- Persist eight-section use case specifications and expose native model readback and specification retrieval.
- Measure readable text without shrinking it, reject overlapping nodes/labels and export original PNGs following the reference layouts.
- Add nine runnable reference examples, native semantic verification, an HTML gallery, a specification report and optional VPP project snapshots.
- Apply native solid fill styles and hide automatic extension-point compartments in the reference-style use case view.
- Initialize native captions and create actual partition headers/compartments while retaining absolute coordinates for contained UML shapes.
- Initialize visible message labels, center decision captions and mark destroyed native lifelines as stopped.
- Add transaction, EDT, lifecycle, generalization direction, layout, schema and example regression tests.
- Add an optional offline Maven mode for builds using the local dependency cache.
- Refuse installation while Visual Paradigm is running, preventing replacement of a loaded JAR and duplicate workspace startup during updates.

## 0.2.0 — Documentation diagrams

- Integrate `createDocumentationDiagram` and `saveDocumentationProject` into the existing MCP server, bringing discovery to seven tools.
- Create editable VP documentation canvases with typed shapes, custom text, colors, connectors and explicit layout.
- Export original Java2D PNGs without a watermark, independently of CE's built-in image exporter. No existing image or watermark is altered.
- Preserve repeated visible labels using unique internal model names rather than automatic VP renaming.
- Validate the full specification, dimensions, references, colors and text fit before model creation; wrap and shrink PNG text, or report that it needs more space.
- Reject existing output files and diagrams, enforce absolute PNG/VPP paths, reject redirected paths and support optional `vp.mcp.outputDir` confinement.
- Clean temporary PNG files and attempt rollback of only newly created diagram/models on failure.
- Check project save success and require a nonempty VPP file.
- Close finite HTTP response connections so plugin unload does not leave persistent client handlers blocked on reads.
- Add nested discovery schemas, workflow/sequence/Gantt examples, a creation helper and documentation of native-model versus presentation limitations.
- Pass 35 automated tests, packaged Java 11 discovery and three visually inspected PNG examples. The integrated plugin has not been reloaded in the user's running VP application during this source update.

Pre-existing Maven warnings remain for the proprietary OpenAPI `system` dependency,
overlapping dependency metadata during shading and an expired certificate on a
transitive metadata repository. They do not prevent packaging; TLS validation is preserved.

## Unreleased — Java 11 / Windows / Codex fork

Based on [orgatex/visual-paradigm-mcp-plugin](https://github.com/orgatex/visual-paradigm-mcp-plugin),
upstream revision `26aff05`. Original provider attribution: Manoel Brunnen.

### Runtime and MCP

- Replace the Spring-based prototype with NanoHTTPD and Gson, compatible with Visual Paradigm's Java 11 runtime.
- Bundle and relocate runtime dependencies and register the packaged JAR in `plugin.xml`.
- Serve stateless Streamable HTTP at `http://127.0.0.1:8080/mcp`.
- Add JSON-RPC errors, input schemas, UTF-8 handling and HTTP Host/Origin validation.
- Implement the five tools using actual OpenAPI operations on the Swing event dispatch thread.
- Correct Visual Paradigm's Extend endpoint convention and report UML arrow direction consistently.
- Reuse existing, unambiguous actor/use case models between diagrams.
- Add actor and relationship captions and space the generated use cases.

### Installation and distribution

- Add Windows build and installation scripts with backups and optional Codex configuration.
- Document custom paths, ports, troubleshooting and manual fork publication.
- Add a shareable Codex configuration example and a read-only MCP check with optional diagram creation.
- Add a curated source export for manual upload without local configuration, caches, logs or project files.
- Include project and third-party license material in the distribution.

### Validation

- 21 automated tests passed on Windows using JDK 21 and Java 11 compilation targets.
- Formatting and Checkstyle checks passed through pre-commit.
- All five MCP tools were exercised against Visual Paradigm Community Edition 18.1, running its bundled Java 11.
- Linux and macOS installations have not been validated for this fork.

The full `verify` lifecycle includes additional static-analysis and coverage gates;
the validation above refers to `package`, the listed tests and pre-commit checks.
