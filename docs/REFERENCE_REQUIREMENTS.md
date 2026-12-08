# Requisitos del MCP extraídos de las referencias

Nota de versión: la comparación de capacidades de esta extracción corresponde
al estado 0.2.0. La implementación posterior se documenta en
[Native UML](NATIVE_UML.md); el catálogo conserva su línea base como evidencia histórica.

Extracción: 2026-10-27. Se revisaron los seis archivos de `references/`: cinco
PDF con 65 páginas en total y una imagen de clases. Se extrajo el texto de los
PDF y se inspeccionaron visualmente las páginas con notación, diagramas y GUI;
varios elementos importantes están incrustados como imágenes y no aparecen
en el texto del PDF.

El resultado es una base para actualizar el MCP, no una declaración de soporte
ya implementado. Los datos reutilizables están en
[`requirements.json`](../references/extracted/requirements.json). Ese archivo
contiene el inventario con SHA-256, requisitos con evidencia por página,
ejemplos normalizados, advertencias y criterios de aceptación. **Su formato es
de extracción; no es un argumento válido de las herramientas actuales.**

## 1. Fuentes y alcance

Las páginas citadas son las posiciones físicas del PDF, empezando en 1.

| ID | Fuente local | Tamaño | Información relevante |
| --- | --- | --- | --- |
| ACT | [DIAGRAMA DE ACTIVIDADES](../references/DIAGRAMA%20DE%20ACTIVIDADES.pdf) | 13 páginas | pp. 3-8: símbolos y semántica; p. 10: pasajes con concurrencia; p. 11: mantenimiento de clientes; p. 12: venta POS |
| UC | [DIAGRAMA DE CASOS DE USO](../references/DIAGRAMA%20DE%20CASOS%20DE%20USO.pdf) | 33 páginas | pp. 6-17: actores, relaciones, límite y realización; p. 19: plantilla; pp. 20-31: inicio de sesión |
| SEQ | [DIAGRAMA DE SECUENCIAS](../references/DIAGRAMA%20DE%20SECUENCIAS.pdf) | 10 páginas | pp. 3-8: participantes, líneas de vida, activaciones, mensajes, recursividad y ciclo de vida |
| BANK | [Mantenimiento de Bancos](../references/EJEMPLO%20-%20DIAGRAMA%20DE%20CASOS%20DE%20USO%20%28CON%20ESPECIFICACION%20DE%20CASO%20DE%20USO%29%20-%20Mantenimiento%20de%20Bancos%20-%20CU.pdf) | 5 páginas | p. 1: grafo de casos de uso; pp. 1-4: especificación; pp. 4-5: pantallas |
| SUP | [Secuencias de proveedores](../references/EJEMPLO%20-%20DIAGRAMA%20DE%20SECUENCIAS.pdf) | 4 páginas | p. 1: vista general; p. 2: nuevo; p. 3: modificar; p. 4: eliminar |
| CLS | [Clases de artículos](../references/EJEMPLO%20-%20DIAGRAMA%20DE%20CLASES%20-%20Mantenimiento%20de%20Articulos%20%28Clase%29.png) | 2586 x 1795 px | Cinco clases, atributos, operaciones, asociaciones, dependencias y multiplicidades |

Son cuatro familias de diagramas: casos de uso, actividades, secuencias y
clases. Las especificaciones de casos de uso son un entregable adicional.
ER, Gantt, despliegue y componentes no están exigidos por este conjunto.
Las capturas de pantallas son evidencia vinculable a la especificación; no
implican construir la aplicación bancaria, ejecutar SQL o exportar sus datos.

Las fuentes demuestran contenidos y notación, pero no prescriben una API ni
exigen explícitamente modelos nativos de Visual Paradigm. Implementarlos como
modelos nativos editables, y verificarlos por lectura, es la recomendación de
este análisis para ampliar el plugin. Las prioridades y los contratos propuestos
también son decisiones de ingeniería, no instrucciones de los PDF.

## 2. Brechas respecto al código actual

La comparación usa el estado local de
[`McpServer`](../src/main/java/com/brunnen/vp/usecase/mcp/McpServer.java),
[`UseCaseMcpToolsService`](../src/main/java/com/brunnen/vp/usecase/mcp/UseCaseMcpToolsService.java),
[`DocumentationMcpToolsService`](../src/main/java/com/brunnen/vp/usecase/mcp/DocumentationMcpToolsService.java),
[`DocumentationRenderer`](../src/main/java/com/brunnen/vp/usecase/mcp/DocumentationRenderer.java)
y el [esquema de documentación](../src/main/resources/documentation-schema.json).
Es una inspección del código, no una prueba de la instalación que esté ejecutándose.

| Capacidad exigida | Estado local | Cambio necesario |
| --- | --- | --- |
| Actores, casos de uso y Association/Include/Extend | Modelos nativos disponibles | Conservar comportamiento y dirección UML de las relaciones |
| Generalización de casos de uso y especialización de roles | Sin herramienta | Añadir relación tipada; distinguir evidencia explícita de interpretación de roles |
| Límite del sistema y puntos/condiciones de extensión | Sin campos dedicados | Añadir contenedor y metadatos; no confundirlos con nombres |
| Especificación de caso de uso con ocho secciones | Ausente | Guardar y recuperar datos estructurados vinculados al caso de uso |
| Informe de especificación | `generateReport` enumera modelos y relaciones | Añadir un informe que incluya flujos, condiciones, tablas e interfaces |
| Actividades | El lienzo dibuja acciones, decisiones, inicio y fin | Crear diagrama de actividades, flujos de control, merge, fork, join y particiones nativos |
| Secuencias | Cajas y polilíneas de presentación | Crear participantes, mensajes tipados, activaciones y eventos de ciclo de vida nativos |
| Clases | Cajas con separadores de texto | Crear clases, atributos, operaciones, parámetros y extremos de asociación nativos |
| Estilos de conectores | PNG con línea continua/discontinua y flecha abierta opcional | Añadir puntas llena, abierta y triangular hueca; multiplicidad por extremo |
| Identidad y composición | Herramientas originales resuelven nombres; el lienzo usa ID local | Introducir IDs estables y referencias entre especificación, clases y escenarios |
| PNG y proyecto editable | Exportación del lienzo y guardado `.vpp` disponibles | Extender exportación a los modelos nuevos y comprobar equivalencia con lo guardado |

El lienzo actual crea un **diagrama de clases como superficie**, pero sus cajas
no son clases UML con miembros y sus conectores son asociaciones genéricas.
Usar `---`, escribir `1` o `0..*` en una etiqueta, o trazar una línea discontinua
no sustituye las propiedades semánticas correspondientes.

## 3. Casos de uso y especificaciones

### Notación y modelo

- Actor como rol externo; puede representar persona, dispositivo, otro sistema
  o evento temporal. Admitir varios actores por caso y varios casos por actor.
- Actores principales/secundarios como metadatos de la participación, según
  UC pp. 7-9; no son dos símbolos distintos.
- Caso de uso como óvalo y asociación de participación como línea continua.
- `include`: del caso base al incluido. `extend`: del caso que extiende al
  caso base. Ambos usan línea discontinua y estereotipo visible.
- Generalización: del especializado al general, con triángulo hueco apuntando
  al general. UC p. 17 muestra `Comprobar clave` y `Examinar retina` hacia
  `Validar Usuario`.
- Límite del sistema como rectángulo que contiene los casos de uso, con actores
  fuera (UC p. 16). UC p. 17 también muestra texto de punto de extensión.
- UC pp. 13-14 relaciona el caso de uso con su colaboración mediante realización.
  Mantener esa trazabilidad es una ampliación posterior al soporte básico.

### Plantilla textual obligatoria

La plantilla de UC p. 19 y el ejemplo BANK exigen:

| Sección | Datos que debe conservar el MCP |
| --- | --- |
| 1. Nombre | ID del caso y nombre visible |
| 2. Descripción básica | Objetivo y alcance funcional |
| 3. Actores relacionados | Referencias a actores y participación |
| 4. Precondición | Lista de condiciones previas |
| 5. Flujo de eventos | Uno o varios flujos básicos, pasos ordenados y flujos alternativos |
| 6. Postcondición | Resultados por éxito, fallo o cancelación |
| 7. Descripción de las tablas | Nombre y propósito; no inventar columnas ni claves |
| 8. Interfaz gráfica | Pantallas, campos, controles y referencia al recurso o página |

Un flujo alternativo necesita ID, disparador, paso(s) de origen, pasos y forma
de salida: volver a un paso, continuar una validación o terminar. No basta un
campo de texto único: BANK FA1 nace en dos flujos distintos; otros ejemplos
solo indican una fase, sin número de paso. Esos destinos deben poder quedar
explícitamente sin resolver, conservando la descripción original.

### Ejemplo de bancos

El grafo de BANK p. 1 tiene **un actor, cuatro casos y cuatro relaciones**:
`Auxiliar Administrativo` participa en `Mantenimiento de Bancos`;
`Nuevo Banco`, `Modificar Banco` y `Eliminar Banco` extienden a ese caso base.
`Consultar Bancos` existe como flujo textual, **no como quinto óvalo**.

Hay cuatro flujos básicos: A Nuevo (13 pasos), B Modificar (11), C Eliminar
(12) y D Consultar (15). Deben representarse cinco alternativas:

| Alternativa | Origen | Resultado o retorno |
| --- | --- | --- |
| FA1 Banco incompleto | A.9 o B.7 | Corregir y continuar validación; paso de retorno no especificado |
| FA2 Duplicado al crear | A.10 | Corregir y volver a A.8, o cancelar |
| FA3 Duplicado al modificar | B.8 | Corregir y volver a B.6, o cancelar; conservar el mismo nombre del registro es válido |
| FA4 Registro relacionado | C.5 | Impedir eliminación y terminar sin modificar datos |
| FA5 Búsqueda sin resultados | Durante D, sin paso exacto | Cambiar criterio y consultar otra vez |

Banco es obligatorio; Dirección y Teléfono son opcionales. Eliminar requiere
comprobar integridad referencial **antes** de confirmar y borrar. La consulta
incluye buscar, paginar, elegir cantidad de filas, Excel, PDF e impresión como
comportamientos del sistema documentado. Las tablas mencionadas son Bancos
y Usuarios; no se proporciona un esquema físico de base de datos.

El segundo ejemplo textual es `Iniciar sesión` (UC pp. 20-31): 13 pasos,
cinco alternativas, actores Administrador/Cajero/Auxiliar administrativo,
tablas Usuarios/Roles y una pantalla de acceso. Permite comprobar que el
formato sirve fuera de un mantenimiento CRUD.

## 4. Actividades

ACT pp. 5-8 distingue ocho elementos: inicial, final de actividad, acción,
flujo de control, decisión, merge, fork y join; además, particiones por
responsabilidad. Decisión y merge comparten rombo, pero no semántica.
Fork abre caminos concurrentes; join espera los caminos que sincroniza.
Una reunión de opciones excluyentes necesita merge.

Los flujos requieren condición/guarda independiente de la etiqueta visual,
con ramas como `[sí]`/`[no]`, retrocesos y cruces de carril. El formato debe
admitir varios finales: la venta POS termina por cancelación o por entrega
de comprobante. Los carriles no son actores dibujados como muñecos.

Los ejemplos estructurados del JSON incluyen:

| Ejemplo | Estructura que verifica |
| --- | --- |
| Pasajes, ACT p. 10 | Tres carriles (PASAJERO, VENDEDOR, AEROLÍNEA), fork de pago/reserva, join antes de emitir tiquete |
| Clientes, ACT p. 11 | Cuatro ramas CRUD, validaciones, cancelación, búsqueda, salida a lista y etiquetas repetidas |
| Venta POS, ACT p. 12 | Cajero/Sistema POS/Cliente, stock insuficiente, reintento de pago, dos finales y actualización de inventario |

El JSON conserva un resumen de clientes con una incidencia semántica;
pasajes y POS contienen nodos y conexiones explícitos. No se asignan IDs
compartidos a acciones distintas solo porque repitan texto.

## 5. Secuencias

Se necesitan participantes horizontales con cabecera y línea de vida vertical
discontinua, actor iniciador y activaciones con inicio/fin. El orden temporal
de los mensajes debe almacenarse separado de su numeración visible, que
puede ser jerárquica (`2.1.3`) y es una cadena, no un decimal.

SEQ pp. 5-8 exige mensajes sincrónicos (punta llena), asincrónicos (abierta),
retorno (discontinua), llamadas a sí mismo, activaciones anidadas, creación
de objetos y destrucción con X que termina la línea de vida. La creación se
ve en la figura de SEQ p. 8; no se deduce de que un mensaje diga «Abrir».

SUP muestra seis participantes: `Codificador`, `: iProveedores`, `: iNuevo`,
`: iModificar`, `: iEliminar` y `: oConexion`. Debe conservarse el rol del
actor del ejemplo, aunque otro dominio use «Auxiliar Administrativo».

- Nuevo: abrir, limpiar, conectar/cargar, abrir formulario, ingresar datos,
  buscar, validar y guardar, con retornos y llamadas propias.
- Modificar: seleccionar, abrir, mostrar, editar/buscar, validar y actualizar.
- Eliminar: seleccionar, abrir, mostrar, comprobar integridad, confirmar,
  eliminar y destruir participantes al cerrar.

La p. 1 es una vista general, y las pp. 2-4 son vistas por operación.
El JSON transcribe los mensajes de estas tres vistas y registra la diferencia
de orden de `MostrarRegistro()` entre la general y Eliminar. No hay que
fusionarlas ni renumerarlas automáticamente. Para resultados legibles se
recomienda un diagrama y una exportación por operación, conservando la vista
general como opción. No se observan fragmentos `alt`, `opt` o `loop`; no son
requisitos demostrados por estas referencias.

## 6. Clases

CLS exige cinco clases con tres compartimentos (nombre, atributos,
operaciones), visibilidad, tipos, parámetros y retornos. La transcripción
estructurada contiene **43 atributos y 34 operaciones**:

| Clase | Atributos | Operaciones |
| --- | --- | --- |
| GUI Articulos | 8 | 9 |
| GUI Nuevo Articulo | 10 | 9 |
| GUI Modificar Articulo | 10 | 8 |
| GUI Eliminar Articulo | 10 | 2 |
| conexion | 5 | 6 |

Las cuatro GUI usan miembros privados (`-`); `conexion` tiene atributos
privados y operaciones públicas (`+`). Los tipos visibles incluyen String,
Table, Button, ComboBox, integer, float, boolean y void. Deben conservarse
como tipos declarados, sin sustituirlos por tipos inferidos.

Hay **siete relaciones**: tres asociaciones desde GUI Articulos hacia las
GUI Nuevo/Modificar/Eliminar, con multiplicidad `1` en el primer extremo y
`0..*` en el segundo; cuatro dependencias discontinuas desde las GUI hacia
`conexion`. Deben admitirse nombres de relación y rutas con quiebres.
No aparecen herencia de clases, agregación ni composición en esta imagen.

Las firmas de conexión incluyen `conectar(): boolean`,
`cerrarConexion(): void`, `insertarRegistro(...)`, `modificarRegistro(...)`,
`eliminarRegistro(...)` y `cargarGrilla(...)`. El JSON mantiene sus parámetros
y tipos visibles, incluso el tipo anómalo `nombre` de `grilla`.

## 7. Incidencias que no deben convertirse en reglas del MCP

| ID | Evidencia | Tratamiento |
| --- | --- | --- |
| W01 | ACT p. 11 reúne alternativas CRUD en una barra gruesa | Conservar observación; advertir posible join incorrecto y proponer merge al modelar semánticamente |
| W02 | CLS: `tablaMarcas` dentro de GUI Articulos | Conservar literal; no renombrar a tablaArticulos sin una decisión explícita |
| W03 | CLS: `txtCodigoOriginalKeyPressed()` sin atributo equivalente | Registrar referencia conceptual sin inventar atributo |
| W04 | CLS: `cargarGrilla(grilla : nombre, ...)` | Conservar el tipo y señalar su ambigüedad |
| W05 | SEQ p. 9 enlaza `Secuencia Ej1.pdf` por rutas relativas | Archivo no suministrado; no se trata como evidencia revisada |
| W06 | SUP p. 4 sitúa MostrarRegistro después del clic Eliminar; p. 1 lo muestra tras abrir | Conservar las vistas por separado; advertir diferencia de orden |
| W07 | UC p. 31 usa Aceptar y el flujo p. 23 usa Ingresar | Conservar texto y captura como evidencias distintas |
| W08 | ACT p. 3 repite una pregunta de ingreso y rotula ambas salidas como ingreso | No usar ese detalle como oráculo de reglas de negocio |
| W09 | ACT p. 12 comparte trazos entre rechazo de pago, la caja de rechazo y el retorno, sin puntas claras | El grafo normaliza decisión -> informar rechazo -> solicitar pago; ambas conexiones se marcan como interpretación |

La agrupación de roles hacia Usuario en UC p. 20 sugiere generalización de
actores; se marca como interpretación, porque su notación es simplificada.
Del mismo modo, las categorías interfaz/conexión de los participantes de
SUP son interpretaciones de nombres; no hay estereotipos boundary/control/entity.

## 8. Contrato propuesto para la actualización

Esta sección es una recomendación de diseño, no una transcripción ni una API
ya disponible. Los nombres definitivos y su correspondencia con OpenAPI deben
comprobarse durante la implementación con la instalación de Visual Paradigm.

| Operación propuesta | Datos esenciales |
| --- | --- |
| `setUseCaseSpecification` / `getUseCaseSpecification` | ID de caso, ocho secciones, flujos y destinos de alternativas |
| `createActivityDiagram` | ID/nombre, particiones, nodos tipados, flujos con guardas |
| `createSequenceDiagram` | Participantes, eventos ordenados, tipo de mensaje, activaciones, creación/destrucción |
| `createClassDiagram` | Clases, atributos, operaciones/parámetros, asociaciones/dependencias, multiplicidad en cada extremo |
| Ampliación compatible de relaciones | `sourceId`, `targetId`, tipo, condición y punto de extensión cuando aplique |
| Lectura/validación/exportación | Grafo semántico, incidencias, PNG y proyecto editable, sin perder IDs |

Separar los datos del modelo de la presentación: posiciones, tamaños, rutas,
colores y tipografía no deben ser la única representación de la semántica.
Conservar las siete herramientas existentes. Mantener las garantías de
validación previa, operaciones OpenAPI en EDT, errores claros, no sobrescritura
y rollback limitado a lo recién creado. Una capacidad no disponible en la
edición instalada debe informarse expresamente; un dibujo de presentación
debe identificarse como tal.

Prioridad recomendada:

1. **P0:** modelo de datos y especificaciones de casos de uso; creación nativa
   básica de actividades, secuencias y clases; lectura para comprobar el modelo.
2. **P1:** generalización, límite del sistema, concurrencia/particiones,
   mensajes avanzados y ciclo de vida, multiplicidades, presentación/exportación
   y cobertura de todos los ejemplos. P1 también es necesario para cubrir el corpus completo.
3. **P2:** realización/colaboraciones y automatización de trazabilidad entre
   los distintos tipos. Son recomendaciones complementarias.

## 9. Criterios de aceptación

Estos son escenarios propuestos, todavía no ejecutados contra un MCP actualizado.

| ID | Comprobación |
| --- | --- |
| AC01 | Bancos reproduce 1 actor, 4 casos, 1 asociación y 3 Extend orientados hacia el caso base |
| AC02 | La especificación de Bancos conserva 8 secciones, 4 flujos de 13/11/12/15 pasos, 5 alternativas y 5 pantallas/vistas |
| AC03 | Inicio de sesión conserva 13 pasos y 5 alternativas; referencias no numeradas quedan explícitas |
| AC04 | La generalización de UC p. 17 apunta desde Comprobar clave/Examinar retina hacia Validar Usuario |
| AC05 | Pasajes sincroniza pago y reserva con fork/join en tres carriles antes de emitir tiquete |
| AC06 | POS conserva condiciones de stock/pago, cruces de carril, reintento y dos finales; informa la interpretación W09 |
| AC07 | Clientes conserva cuatro opciones y acciones distintas con el mismo nombre; informa la incidencia del join |
| AC08 | Proveedores produce vistas Nuevo/Modificar/Eliminar con mensajes en el orden extraído, retornos y llamadas propias |
| AC09 | Tipos de flecha distinguen llamada sincrónica, asincrónica y retorno; creación, recursividad y destrucción funcionan según SEQ |
| AC10 | Clases reproduce 5 clases, 43 atributos, 34 operaciones, 3 asociaciones y 4 dependencias, con multiplicidades por extremo |
| AC11 | Es posible leer los miembros, mensajes, flujos y relaciones desde modelos semánticos; una captura no basta |
| AC12 | Guardar/reabrir `.vpp` conserva los datos; exportar produce textos y conectores legibles sin recortes ni superposiciones |
| AC13 | Referencias inexistentes, tipos incompatibles y destinos inválidos se rechazan antes de crear modelos; las incidencias documentales se conservan |
| AC14 | Las siete herramientas actuales siguen descubriéndose y funcionando con sus argumentos existentes |

El catálogo JSON enlaza estos criterios con sus requisitos y fuentes.
La extracción no modifica el servidor ni instala una nueva versión del plugin.
