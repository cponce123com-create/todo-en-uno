# Auditoría y cambios de la versión 1.0

## Fallos corregidos

| Dónde | Qué pasaba | Ahora |
|---|---|---|
| Brújula | La aguja giraba al revés: mirando al este señalaba el sur, y no distinguía norte de sur | Gira el dial y el norte queda en su lugar |
| Nivel | El eje vertical estaba invertido; de canto no servía | Corregido, con modo para superficies verticales |
| Nivel con cámara | La línea se inclinaba al lado contrario | Sigue la horizontal real |
| Temporizador y Pomodoro | Terminaban en silencio, el aviso podía llegar tarde y se perdían al salir | Alarma exacta con sonido, aun con la app cerrada o tras reiniciar |
| Cronómetro | Se perdía al salir de la pantalla | Sigue contando; agrega vueltas |
| Calculadora | Cortaba a 20 cifras los resultados largos y mostraba otro número | Un solo motor, con notación científica si hace falta |
| Porcentajes | `200 + 10 %` daba 200.1 | Da 220, como una calculadora de bolsillo |
| Fotos a PDF | Ignoraba la orientación de la foto | Las endereza |
| Grabadora | Con la pantalla apagada podía grabar silencio; no se podían borrar audios | Graba en segundo plano; borrar, renombrar y compartir |
| Avisos de sismos | Al llenarse la memoria de 500 eventos, repetía el mismo aviso | Los nuevos siempre se recuerdan |
| Clima | Tomaba la primera ciudad con ese nombre, aunque fuera de otro país | Muestra opciones con su región, primero Perú |
| Recetario | Importar un EPUB dañado borraba el que funcionaba | Se valida antes de reemplazar |
| Teclado | Tapaba campos en varias pantallas | Todas se desplazan |
| Metrónomo | Se atrasaba poco a poco | El ritmo lo marca el audio |
| Código QR | Fallaba con emojis | Usa UTF-8 |
| Código Morse | Descartaba ñ, tildes y signos | Los convierte |
| Ajustes | Mostraba la versión 0.8.0 en la 0.8.1 | Se lee de la compilación |

## Por confirmar en un teléfono real

- Precisión de brújula, nivel, regla y sonómetro.
- Que la marca del teléfono no bloquee las alarmas (Xiaomi, Huawei y similares piden activar «inicio automático»).
- Volumen de la sirena y calidad de la voz en español.
- Escáner con fotos de hojas arrugadas o con sombras fuertes.

## Antes de publicar en Play Store

- `USE_EXACT_ALARM` exige declarar que la app funciona como temporizador o alarma.
- Hace falta una compilación *release* firmada, política de privacidad y ficha de seguridad de datos.
