# MX News para Android

App nativa (Kotlin + Jetpack Compose) con las mismas noticias que la versión web, leídas de `https://api.xinews.informadorweb.com.mx`.

| Pieza | Dónde está |
|---|---|
| Pantalla menos uno y escritorio | `lanzador/` y `noticias/MenosUno.kt` |
| Widgets 4×2 y 4×4 | `widget/Widgets.kt` |
| Portal y notas | `noticias/` |
| API, copia sin conexión y métricas | `datos/` |

## Por qué es una pantalla de inicio

En Android, la página a la izquierda del escritorio pertenece a la app de pantalla de inicio. Las de fábrica (Xiaomi, Samsung, OPPO…) solo cargan ahí lo que decide el fabricante. Para tener una pantalla menos uno propia con un APK instalable, MX News es la pantalla de inicio: página izquierda con noticias, escritorio, dock, cajón de apps y widgets de cualquier app. Los widgets también funcionan en la pantalla de inicio de fábrica.

## Decisiones

- **Widgets con RemoteViews, no Glance:** el 4×2 es un carrusel automático (`ViewFlipper`) y Glance no lo ofrece.
- **Actualización:** cada 30 min con JobScheduler, solo con red. Fotos y textos quedan guardados y se ven sin conexión.
- **Métricas:** las mismas de `/v1/events` y las mismas superficies que la web (`pantalla-1`, `widget42`, `widget44`, `portal-*`, `nota-*`); se distinguen por el agente `MXNews-Android`. Android no avisa si un widget está a la vista: se cuenta una impresión por actualización con la pantalla encendida, así que es una estimación.
- **Anuncios:** conservan la etiqueta "Ejemplo de pauta". Si la API no la manda, la app la pone.
- La sección "Lo más leído" de la web aquí se llama "Más titulares", porque la API no mide lecturas.

## Compilar y probar

`./gradlew testDebugUnitTest assembleRelease` compila y corre las pruebas de lógica. GitHub Actions hace lo mismo en cada cambio de la rama `android-app` y después usa la app en emuladores con Android 9, 13 y 16 (`pruebas/e2e.py`). El APK y las capturas quedan en la rama `android-salida`.

Para que las pruebas no cuenten en las métricas: `adb shell settings put global mxnews_sin_metricas 1`.

## Firma

El APK de Actions lleva la llave de pruebas. El que se entrega se firma fuera de GitHub con la llave definitiva, que no está en este repositorio. El archivo firmado va en `entrega/`, y Actions prueba ese mismo archivo. Para cada versión nueva hay que subir `versionCode`.

## Descarga pública

https://intiviso.com/mxnews abre la página de descarga y https://intiviso.com/mxnews/MX-News.apk el archivo. Las dos ligas son fijas: sirven el APK de versión más alta de `entrega/`.

Al subir un APK nuevo a la rama `android-app`, GitHub Actions lo prueba en los tres Android y solo si pasa actualiza la rama `android-descarga`, que Easypanel despliega (servicio `mxnews-descarga` del proyecto `xinhua`). `descarga/probar.sh` revisa la imagen antes de publicar y la liga pública después.
