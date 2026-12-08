# Referencias para actualizar el MCP

Los seis archivos originales de esta carpeta definen el alcance de diagramas
que debe poder producir el MCP: casos de uso, actividades, secuencias y clases,
además de la especificación textual de casos de uso.

La extracción y el contraste con el código están en
[Requisitos del MCP](../docs/REFERENCE_REQUIREMENTS.md).

Los [datos estructurados](extracted/requirements.json) contienen:

- Inventario de fuentes con hash y referencias a páginas.
- Requisitos, cobertura actual y criterios de aceptación.
- Casos de uso de Bancos e Inicio de sesión.
- Mensajes de las tres vistas de secuencias de Proveedores.
- Las cinco clases de Artículos con sus miembros y relaciones.
- Actividades de pasajes, venta POS y resumen de clientes.
- Incidencias de los ejemplos que requieren interpretación.

Los JSON son datos de referencia para diseñar y probar la actualización;
**no se pueden enviar directamente a `createDocumentationDiagram` ni declaran
herramientas nuevas disponibles**. Los textos de dominio se mantienen en
español y las inferencias se identifican por separado de la evidencia.
