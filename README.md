# Todo en Uno · Android

72 herramientas de uso diario en una sola app: sin anuncios, sin cuentas y con los datos en el teléfono.
Kotlin, Jetpack Compose y Material 3. Android 8.0 (API 26) o superior.

## Descargar el APK

1. Entra a **Actions → Android CI** y abre la última ejecución con marca verde.
2. Baja hasta **Artifacts** y descarga **todo-en-uno-debug-apk**.
3. Descomprime el archivo e instala `app-debug.apk`.

### Actualizar sin desinstalar

Android solo actualiza una app si la nueva tiene la misma firma. Para eso, guarda tu clave una única vez en
**Settings → Secrets and variables → Actions → New repository secret**, con el nombre `CLAVE_APP`.
Sin ese secreto, cada compilación sale con una firma distinta y hay que desinstalar la anterior, lo que borra sus datos.

## Herramientas

| Categoría | Incluye |
|---|---|
| Esenciales | Emergencia, recordatorios, listas, linterna |
| Cálculo | Calculadora, conversor, fechas, edad, IMC |
| Tiempo | Cronómetro con vueltas, temporizador, Pomodoro, reloj mundial |
| Sensores | Brújula, nivel, nivel con cámara, regla, sonómetro, detector de metales |
| Productividad | Escanear documentos, fotos a PDF, reducir fotos, firma, etiquetas, crear y leer QR, contraseñas, texto, colores, Morse |
| Multimedia | Reproductor, grabadora, espejo, lupa, metrónomo, afinador |
| Ubicación | Mi ubicación, velocímetro, distancia, Sol y Luna |
| Finanzas | Gastos, tipo de cambio, cuentas y préstamos, IGV y descuentos |
| Sistema | Mi teléfono, Mi Internet |
| Educación | Tabla periódica, física, triángulos |
| Personal | Notas, DNI cifrado, decidir al azar, mezclar colores |
| Lectura | Biblia RV1909, leer en voz alta, recetario EPUB |
| Perú | Sismos (IGP y USGS), clima, Constitución |
| Juegos | Serpiente, Rompebloques, Nave, Carrera, Llama veloz, Hockey de mesa, 2048, Encaja bloques, Buscaminas, Sudoku, Solitario, Cuatro en línea |

## Qué usa Internet

Solo sismos, clima, tipo de cambio y la prueba de velocidad. El resto funciona sin conexión. Los permisos de cámara,
micrófono y ubicación se piden al entrar a la herramienta que los necesita.

Los sismos son reportes de eventos ya ocurridos, no una alerta temprana.

## Módulos

| Módulo | Contenido |
|---|---|
| `app` | Inicio, catálogo, ajustes, copia de seguridad y accesos directos |
| `core:catalog` | Lista de herramientas y búsqueda |
| `core:design` | Tema, colores, letra, iconos y componentes compartidos |
| `core:alerts` | Avisos a hora exacta que sobreviven a reinicios |
| `feature:daily-tools` | Emergencia, recordatorios, listas, gastos, leer en voz alta, azar |
| `feature:*` | Las demás herramientas, por tema |

Para agregar una herramienta: regístrala en `ToolCatalog`, dale icono en `ToolVisuals` y pantalla en `ToolRenderer`.
Las pruebas avisan si falta alguno de los tres.

## Pruebas

Cada pull request compila el APK, corre pruebas unitarias y Lint, y en un emulador abre las 72 herramientas, juega
los 12 juegos tocando la pantalla y comprueba
que el temporizador suene, que la grabadora guarde, que el escáner enderece una hoja y que las notas no se pierdan.
No reemplaza la prueba en un teléfono real: brújula, nivel, GPS, micrófono y cámara dependen de cada equipo.

## Créditos

Iconos [Phosphor](https://phosphoricons.com) (MIT). Letras Outfit y JetBrains Mono (OFL). Biblia RV1909 de BibleAquifer.
2048 se basa en el de Gabriele Cirulli (MIT); los demás [juegos](docs/JUEGOS.md) son código y dibujos propios. Detalle de cambios: [auditoría 1.0](docs/AUDITORIA_1_0.md).
