# KaraokeTune: cómo convertir este proyecto en una APK

No necesitas instalar nada en tu ordenador. GitHub (gratis) compila la app por ti.

1. Crea una cuenta en https://github.com (gratis).
2. Pulsa **+ → New repository**, ponle de nombre `KaraokeTune`, márcalo como **Public** y pulsa **Create repository**.
3. En la página del repositorio pulsa **uploading an existing file**. Descomprime el ZIP en tu ordenador
   y arrastra **todo lo que hay dentro de la carpeta KaraokeTune** (la carpeta `app`, `build.gradle`,
   `settings.gradle`, `gradle.properties`...). Pulsa **Commit changes**.
4. Crea el archivo que da la orden de compilar (la carpeta `.github` suele estar oculta y no se sube sola):
   pulsa **Add file → Create new file**, escribe como nombre exactamente
   `.github/workflows/build.yml`, pega dentro el contenido del archivo `build.yml` que viene en el ZIP
   (también está abajo) y pulsa **Commit changes**.
5. Ve a la pestaña **Actions**. Verás "Crear APK" en marcha (círculo amarillo). Tarda unos 3-5 minutos.
6. Cuando salga el tick verde, entra en él y abajo, en **Artifacts**, descarga **KaraokeTune-APK**
   (es un .zip que contiene `app-debug.apk`).
7. Pasa la APK al móvil (o descárgala directamente desde el móvil), ábrela y acepta
   "Instalar apps de origen desconocido".

Requisito: Android 10 o superior.

## Contenido de build.yml

```yaml
name: Crear APK

on:
  push:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4

      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'

      - name: Compilar APK
        run: gradle assembleDebug --no-daemon

      - uses: actions/upload-artifact@v4
        with:
          name: KaraokeTune-APK
          path: app/build/outputs/apk/debug/app-debug.apk
```

## Cómo se usa la app

1. Abre YouTube, Spotify o lo que quieras y pon la canción (puedes pausarla al principio).
2. Abre KaraokeTune, pulsa **GRABAR** y acepta los permisos. El aviso de "grabar o emitir"
   es el que permite captar el sonido interno del móvil.
3. Vuelve a la app de música, dale al play y canta. Con auriculares la música no se mete en el micro.
4. Vuelve a KaraokeTune y pulsa **DETENER**.
5. Ajusta autotune (tonalidad, escala, velocidad), reverb y ecualizador, y pulsa
   **PROCESAR Y ESCUCHAR**. Puedes cambiar los ajustes y volver a procesar tantas veces como quieras.
6. **GUARDAR** deja la canción en la carpeta Música/KaraokeTune. **COMPARTIR** la envía por WhatsApp, etc.

Truco: mantener pulsado un deslizador lo devuelve a su valor inicial.

## Limitaciones de Android

- Algunas apps no dejan grabar su sonido (pasa con algunas de streaming protegido, y con llamadas).
  Si la música no aparece en la grabación, prueba con otra app (YouTube en el navegador suele funcionar).
- Los efectos se aplican después de grabar, no mientras cantas. Así el resultado tiene más calidad
  y no tienes retraso en los auriculares.
- Con auriculares Bluetooth puede que tu voz quede algo retrasada: usa "Sincronizar voz".
