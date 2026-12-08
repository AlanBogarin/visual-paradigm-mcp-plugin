# Validación de los ejemplos UML

MCP 0.3.0 instalado y probado con Visual Paradigm CE 18.1. Fecha: 28 de octubre de 2026.

- 47 pruebas automatizadas aprobadas; formato y Checkstyle aprobados.
- Nueve diagramas nativos creados mediante MCP y comparados con sus entradas.
- Los nueve modelos y la especificación de Bancos conservan sus datos tras cerrar y reabrir el VPP.
- 33 nodos de actividades conservan sus coordenadas; existen seis encabezados y seis compartimentos de carril.
- 85 etiquetas nativas tienen dimensiones válidas, incluidos los 48 mensajes de secuencia.
- Las nueve imágenes se revisaron visualmente contra las referencias: texto legible, distribución ordenada y notación correspondiente.

| Ejemplo | Tipo | Nodos | Relaciones | PNG |
| --- | --- | ---: | ---: | --- |
| activity-airline | activity | 14 | 14 | 2560 x 2506 |
| activity-pos | activity | 19 | 19 | 2920 x 3506 |
| class-articles | class | 5 | 7 | 4500 x 2680 |
| sequence-lifecycle | sequence | 3 | 7 | 2880 x 1840 |
| sup-delete | sequence | 6 | 15 | 4560 x 3120 |
| sup-edit | sequence | 6 | 11 | 4560 x 2480 |
| sup-new | sequence | 6 | 15 | 4560 x 3120 |
| usecase-banks | usecase | 5 | 4 | 2360 x 1400 |
| usecase-relationships | usecase | 6 | 5 | 2560 x 1660 |

Las imágenes son renderizados originales de la especificación y siguen el formato de las referencias. La vista nativa de VP puede variar en tipografía y ubicación de etiquetas. Los cambios manuales posteriores en VP no regeneran esos PNG.

El proyecto editable es `reference-examples.vpp`. Los datos y evidencias están en `manifest.json`, `*.native.json`, `reopen-validation.json` y `native-geometry-validation.json`.
