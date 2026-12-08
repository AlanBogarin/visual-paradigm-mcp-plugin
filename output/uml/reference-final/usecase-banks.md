# Caso de uso: Mantenimiento de Bancos

## 1. Nombre del caso de uso

Mantenimiento de Bancos

## 2. Descripción básica

Administrar bancos y consultar, buscar, paginar o exportar su información.

## 3. Actores relacionados

- Auxiliar Administrativo

## 4. Precondición

- Sesión iniciada.
- Acceso a Mantenimiento de Bancos habilitado.
- Sistema disponible.
- Banco seleccionado existente para modificar/eliminar.

## 5. Flujo de eventos

### A. Nuevo Banco

1. Acceder a Mantenimiento de Bancos.
2. Mostrar Bancos con registros existentes.
3. Seleccionar Nuevo banco.
4. Mostrar ventana Nuevo Banco.
5. Mostrar campos Banco, Dirección y Teléfono.
6. Ingresar nombre del banco.
7. Ingresar opcionalmente dirección y teléfono.
8. Seleccionar Guardar.
9. Verificar Banco obligatorio.
10. Verificar nombre no duplicado.
11. Registrar nuevo banco.
12. Informar operación correcta.
13. Actualizar lista de bancos.

### B. Modificar Banco

1. Localizar banco en la lista.
2. Seleccionar Modificar del banco.
3. Mostrar Editar banco con datos actuales.
4. Mostrar Banco, Dirección y Teléfono.
5. Modificar datos.
6. Seleccionar Actualizar.
7. Verificar Banco obligatorio.
8. Comprobar que el nombre no pertenece a otro banco.
9. Actualizar datos.
10. Informar modificación correcta.
11. Actualizar lista de bancos.

### C. Eliminar Banco

1. Localizar banco.
2. Seleccionar Eliminar del registro.
3. Mostrar Eliminar banco con Banco, Dirección y Teléfono.
4. Verificar datos y seleccionar Eliminar.
5. Verificar integridad referencial.
6. Comprobar relaciones con registros en otras tablas.
7. Si no tiene relaciones, pedir confirmación e informar que no se puede deshacer.
8. Seleccionar Sí para confirmar.
9. Eliminar banco.
10. Informar operación correcta.
11. Actualizar lista de bancos.
12. Finalizar eliminación.

### D. Consultar Bancos

1. Acceder a Mantenimiento de Bancos.
2. Consultar bancos registrados.
3. Mostrar Bancos.
4. Mostrar Banco, Dirección, Teléfono, Última acción por y Acciones.
5. Seleccionar cantidad de registros por página.
6. Usar Buscar.
7. Filtrar según criterio.
8. Recorrer páginas.
9. Seleccionar Excel opcionalmente.
10. Generar información en Excel.
11. Seleccionar PDF opcionalmente.
12. Generar información en PDF.
13. Seleccionar Imprimir opcionalmente.
14. Preparar impresión.
15. Mantener consulta disponible.

### Flujos alternativos

#### FA1: Campo Banco incompleto

Origen: A.9, B.7 

- Detectar Banco vacío.
- Informar que Banco es obligatorio.
- No guardar ni actualizar.
- Mantener ventana abierta.
- Completar Banco.
- Continuar validación correspondiente.

Salida: Validación correspondiente; no se da paso exacto. 

#### FA2: Banco duplicado al crear

Origen: A.10 

- Detectar nombre existente.
- Informar duplicado.
- No guardar.
- Mantener Nuevo Banco abierto.
- Permitir corregir nombre o cancelar.
- Si corrige, volver a A.8.

Salida: return; cancel A.8

#### FA3: Banco duplicado al modificar

Origen: B.8 

- Detectar nombre perteneciente a otro banco.
- Informar duplicado.
- No actualizar.
- Mantener Editar banco abierto.
- Permitir corregir o cancelar.
- Si corrige, volver a B.6.

Salida: return; cancel B.6

#### FA4: Banco relacionado con otros registros

Origen: C.5 

- Comprobar integridad referencial.
- Detectar uno o más registros relacionados.
- Impedir eliminación.
- Informar que está utilizado o relacionado.
- Conservar banco sin cambios.
- Mantener ventana o volver a lista.
- Finalizar eliminación.

Salida: terminate 

#### FA5: Búsqueda sin resultados

Origen:  Durante la consulta; paso no especificado.

- Ingresar criterio.
- Realizar búsqueda.
- No encontrar coincidencias.
- Mostrar lista sin coincidencias.
- Modificar o quitar criterio.
- Consultar otra vez.

Salida: Repetir consulta; no se da paso exacto. 

## 6. Postcondición

- **Si se registra un nuevo banco exitosamente:** Banco almacenado y disponible; lista actualizada y último usuario identificado.
- **Si se modifica un banco exitosamente:** Datos reemplazados; lista actualizada y último usuario identificado.
- **Si se elimina un banco exitosamente:** Banco deja de aparecer y se actualiza la lista.
- **Si solamente se realiza una consulta:** Datos sin cambios; consulta, búsqueda, paginación y exportación disponibles.
- **Si una operación falla o es cancelada:** Conservar datos anteriores sin cambios.

## 7. Descripción de las tablas

- **Bancos:** Datos de entidades bancarias: nombre, dirección y teléfono.
- **Usuarios:** Usuarios autorizados y responsable de la última acción.

## 8. Interfaz gráfica de usuario

### Bancos

Campos: 

Controles: Nuevo banco, Buscar, Mostrar registros, Paginación, Excel, PDF, Imprimir, Columnas, Modificar, Eliminar

Referencia visual: BANK, página 4

### Nuevo banco

Campos: Banco, Dirección, Teléfono

Controles: Cancelar, Guardar

Referencia visual: BANK, página 5

### Editar banco

Campos: Banco, Dirección, Teléfono

Controles: Cancelar, Actualizar

Referencia visual: BANK, página 5

### Eliminar banco

Campos: Banco, Dirección, Teléfono

Controles: Cancelar, Eliminar

Referencia visual: BANK, página 5

### PuntoSoft: confirmación de eliminación

Campos: 

Controles: SÍ, NO

Referencia visual: BANK, página 5

