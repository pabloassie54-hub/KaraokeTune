# KaraokeTune 2.0

## Actualizar tu repositorio de GitHub a la versión 2.0

1. Descomprime el ZIP y entra en la carpeta KaraokeTune.
2. En tu repositorio de GitHub pulsa **Add file → Upload files**.
3. Selecciona todo lo que hay dentro de la carpeta (Ctrl + A) y arrástralo al recuadro.
   GitHub sustituirá los archivos antiguos por los nuevos. Pulsa **Commit changes**.
4. Actualiza la orden de compilación: abre la carpeta `.github`, luego `workflows`, luego `build.yml`.
   Pulsa el **lápiz** (Edit), borra todo el contenido, pega el del archivo `build.yml` que viene
   en el ZIP y pulsa **Commit changes**.
5. En **Actions** espera al tick verde y descarga **KaraokeTune-2.0** en "Artifacts".
   Dentro está `app-release.apk`.

## Instalar

- **Desinstala antes la versión 1.0.** La 2.0 lleva una firma de publicación (release) distinta y Android
  no deja instalarla encima de la anterior.
- Abre `app-release.apk` y acepta la instalación. Requiere Android 10 o superior.

## Cómo se usa

- **01 GRABAR**: pon la música en cualquier app, vuelve y pulsa el círculo rojo. Pulsa otra vez para parar.
  Al terminar, el resto de ventanas se desbloquean: desliza hacia la izquierda.
- **02 TONO**: autotune, tonalidad, escala, corrección (robot o natural) e intensidad.
- **03 ESPACIO**: cantidad de reverb y tamaño de la sala.
- **04 COLOR**: ecualizador de graves, medios y agudos.
- **05 MEZCLA**: volumen de voz y música, y el botón de exportar.
- **06 AJUSTES**: formato (M4A ligero o WAV de máxima calidad), "Exportar con compartir",
  sincronización de la voz y restablecer ajustes.

El triángulo de abajo a la derecha escucha la mezcla desde cualquier ventana.
Los cuadrados de abajo a la izquierda te llevan directamente a cada ventana.
Doble toque sobre un deslizador lo devuelve a su valor inicial.

Con "Exportar con compartir" activado, el botón de exportar abre directamente el menú de Android
para enviar la canción por WhatsApp, Telegram, correo, Drive... Desactivado, la guarda en Música/KaraokeTune.

## Notas

- La tipografía del logo (Yellowtail, licencia Apache 2.0) la descarga GitHub al compilar.
  Los textos usan Poppins (licencia SIL Open Font).
- El archivo `app/karaoketune.jks` es la llave que firma tu app. No lo borres: las futuras versiones
  tienen que firmarse con la misma llave para poder actualizar sin desinstalar.
  Si algún día quieres publicar en Google Play, conviene moverla a un lugar privado.
