# Auditoría de la versión 0.8.1

## Cambios del lote

- Acceso prioritario a sismos desde Inicio y búsqueda por sinónimos, varias palabras y texto sin tildes.
- Catálogo adaptable al ancho disponible, con vista de cuadrícula/lista en herramientas y favoritos.
- Consulta combinada del IGP/CENSIS y USGS, deduplicación geográfica aproximada, umbral configurable, diálogo y notificación opcional de fondo.

## Limitaciones de alerta

El IGP consultado publica reportes sísmicos, no un canal de alerta temprana. Con la pantalla activa, la consulta se repite aproximadamente cada minuto. El monitor opcional usa WorkManager, cuya ejecución periódica puede retrasarse y no equivale a una entrega en tiempo real. Para avisos rápidos con la app cerrada se requiere un servidor monitor y FCM configurado. Mantener activas las alertas sísmicas nativas de Android.

## Verificación

La compilación, pruebas y lint deben confirmarse en CI Android antes de distribuir el APK. Las verificaciones locales de XML y navegación se realizaron; la red de este entorno no permitió descargar Gradle 8.13, por lo que aún no hay resultado de compilación o pruebas.
