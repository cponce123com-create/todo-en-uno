# Juegos

Doce juegos en `feature:games`, a pantalla completa, sin Internet y sin anuncios.

| Juego | Pantalla | Mandos | Modos |
|---|---|---|---|
| Serpiente | Vertical | Cruceta, turbo o deslizar | Con o sin paredes |
| Rompebloques | Vertical | Flechas, lanzar/láser o arrastrar | Niveles y premios |
| Nave espacial | Vertical | Palanca, fuego, bomba o arrastrar | Oleadas y jefe cada cinco |
| Carrera | Horizontal | Flechas, freno, turbo | Controles de tiempo |
| Llama veloz | Horizontal | Saltar, agacharse o tocar | Doble salto |
| Hockey de mesa | Vertical | El dedo | Fácil, medio, difícil, 2 jugadores |
| 2048 | Vertical | Cruceta, deshacer o deslizar | Sigue después de 2048 |
| Encaja bloques | Vertical | Arrastrar | Combos |
| Buscaminas | Vertical | Cavar, bandera | Tres niveles |
| Sudoku | Vertical | Teclado, notas, pista, borrar, deshacer | Tres niveles |
| Solitario | Vertical | Tocar o arrastrar, deshacer, pista | Robar 1 o 3 |
| Cuatro en línea | Vertical | Tocar la columna | Fácil, medio, difícil, 2 jugadores |

2048, Encaja bloques, Sudoku y Solitario guardan la partida.

## Cómo está hecho

- `*Engine.kt`: las reglas, sin Android. `ArcadeEnginesTest` y `PuzzleEnginesTest` juegan partidas completas con semillas fijas.
- `GameStage.kt`: marco común. Pantalla completa, marcador, menú, pausa, final y mandos para zurdos.
- `GameControls.kt`: cruceta, palanca y botones. Al pausar se sueltan solos.
- `GameArt.kt`: dibujos y portadas. `GameSound.kt`: sonidos sintetizados, sin archivos de audio.
- `GamesTest.kt`: toca la pantalla del emulador en cada juego y revisa pantalla completa, orientación, pausa y salida.

Para agregar un juego: `Games.all`, `GamesScreen`, `GameCover` y los tres sitios de cualquier herramienta (catálogo, icono y ruta).

## Cambios respecto a la versión anterior

- **Bloques clásicos → Encaja bloques.** Las piezas que caen se parecían demasiado a Tetris, y su dueño pide retirar copias de Google Play.
- **Puzzle 15** sale; entra Sudoku.
- El récord y la partida de 2048 se conservan. Los demás récords empiezan de cero porque los puntos se cuentan distinto.

## Licencias

2048 adapta las reglas de [Gabriele Cirulli](https://github.com/gabrielecirulli/2048) (MIT, aviso en `assets/licenses/2048.txt`, visible desde el juego).
Los demás motores, los dibujos y los sonidos se escribieron para esta app.
