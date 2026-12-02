### 1. Visión del producto
- Para los bancos de sangre y hospitales de la red de salud quienes dependen de una gestión manual desconectada y lenta que genera desabastecimiento o pérdida de inventario por vencimiento, Bloody Software es una plataforma de gestión de inventario que centraliza el stock en tiempo real y automatiza la rotación de muestras. A diferencia de la administración manual y los sistemas locales desactualizados, nuestro producto conecta de forma directa a hospitales con bancos de sangre, priorizando automáticamente las entregas según la fecha de caducidad más cercana.

### 2. Sprint Goal
- Automatizar el ciclo completo de solicitudes de entrega y despacho de sangre mediante la reserva prioritaria por caducidad (FIFO), la gestión de stock parcial o en espera (`PENDIENTE`) con auto-reserva al ingresar nuevas donaciones, y la sincronización en tiempo real del inventario al confirmar cada despacho.

---

## Acta de Retrospectiva Scrum — Sprint 2

**Proyecto:** Bloody Software (Gestión de Inventario de Sangre)  
**Equipo:** Grupo 06

### 1. Aciertos (Lo que hicimos bien)
El equipo evidenció una evolución clara respecto al Sprint 1, tanto en coordinación como en solidez técnica para cumplir la meta del Sprint:

- **Integración del flujo completo (End-to-End):** Se logró conectar exitosamente el registro de donaciones, el inventario en vivo, la generación de solicitudes vía servidor HTTP local (`SolicitudEntregaEndpoint`), el algoritmo de reserva FIFO y el panel de despacho (`VistaDespachoSolicitudes`) con persistencia en MongoDB Atlas.
- **Manejo robusto de casos borde de negocio:** Se implementaron controles críticos como el bloqueo lógico para evitar la doble reserva de muestras, la gestión de stock cero o parcial (dejando solicitudes en `PENDIENTE` u ofreciendo entregas parciales) y la reserva automática en cuanto ingresa stock suficiente.
- **Mejor coordinación e integración respecto al Sprint 1:** Las instancias de sincronización acordadas permitieron destrabar integraciones entre ventanas y servicios antes del cierre, reduciendo el trabajo completamente aislado.
- **Calidad visual y prevención de errores de usuario:** Se incorporaron diseños responsivos, modales de confirmación antes de despachar y validaciones de estado que impiden despachar solicitudes que aún no están reservadas.

### 2. Dificultades (Lo que no funcionó)
En este Sprint el principal cuello de botella pasó de ser puramente organizacional a ser de **integración entre módulos y consistencia de datos**:

- **Desincronización inicial entre colecciones y vistas:** Al integrar módulos desarrollados en paralelo surgieron inconsistencias entre `donaciones` y `solicitudes_entrega` (por ejemplo, al despachar una solicitud las unidades no cambiaban a `Despachado` en inventario, y `TablaInventario` consultaba todos los registros sin filtrar por estado `Disponible`).
- **Lógica de consultas dispersa en las vistas:** Varias interfaces gráficas realizaban consultas directas a MongoDB en lugar de pasar siempre por la capa de servicio/inventario, lo que generó diferencias en filtros y obligó a corregir el mismo comportamiento en más de un archivo.
- **Pruebas de flujo completo realizadas tarde:** Varios bugs de integración (como la actualización automática entre `FormularioDonacion`, `FormularioSolicitudEntrega`, `VistaDespachoSolicitudes` y `TablaInventario` en `Main.java`) se detectaron recién al probar el sistema completo en los últimos días del Sprint.
- **Irregularidad en las Daily asíncronas y Worklogs:** Aunque mejoró el uso de Axosoft frente al Sprint 1, en días de alta carga académica algunos reportes diarios y registros de horas se siguieron completando con retraso.

### 3. Acciones Concretas de Mejora (Para proximos proyectos)
Para consolidar la madurez técnica y metodológica del equipo en el siguiente ciclo, nos comprometemos a:

- **Definir un contrato de datos y estados antes de programar:** Acordar y documentar desde el inicio del Sprint los nombres exactos de colecciones, campos y estados, este caso seria (`Disponible`, `PENDIENTE`, `Reservado`, `Despachado`) para que ningún módulo asuma estructuras distintas.
- **Centralizar el acceso a MongoDB en servicios/repositorios:** Evitar nuevas consultas directas a la base de datos desde las clases Swing; todas las vistas deben consumir los métodos de `Inventario` y `SolicitudEntregaService` para asegurar consistencia en los filtros y cálculos.
- **Realizar un corte obligatorio de integración a mitad del Sprint:** Fijar una sesión a mitad del ciclo para unir ramas y ejecutar una prueba manual completa de punta a punta (registro -> solicitud -> reserva -> despacho -> verificación en inventario), evitando detectar fallos de integración a última hora.
- **Incorporar revisión cruzada (Code Review) antes de hacer merge:** Antes de integrar cambios clave en la rama principal, al menos otro integrante revisará el código y probará el flujo afectado, repartiendo el conocimiento técnico del sistema entre todo el equipo.
- **Recordatorio fijo para Daily asíncrona y Axosoft:** Establecer una hora fija al final del día para responder el reporte breve en WhatsApp y actualizar el estado y Worklogs de las tarjetas en Axosoft.
