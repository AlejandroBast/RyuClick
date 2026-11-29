# RyuClick (RC)

> Your touch. Your control.

RyuClick transforma la pantalla táctil de un teléfono en un touchpad inalámbrico para controlar el cursor de un computador en tiempo real mediante una red local. No requiere conexión a Internet, servidores externos ni servicios en la nube.

## Estado
En desarrollo: MVP para Android y Windows. Aún no hay código funcional.

## Estructura

```text
RyuClick/
├── rc-mobile/    # Cliente Android (gestos, vinculación, transmisión)
├── rc-desktop/   # Receptor Windows (QR, sesión, SendInput)
├── rc-protocol/  # Módulo compartido (mensajes, codec, validación)
├── assets/icons/ # Recursos de marca
└── docs/SRS.md   # Especificación de requisitos
```

## Compilar

Requisitos: Android Studio (incluye JDK y SDK de Android). Abrir la carpeta raíz en Android Studio, o desde terminal con `JAVA_HOME` apuntando al JDK de Android Studio:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat build                  # compila todo y ejecuta tests
.\gradlew.bat :rc-desktop:run        # abre el receptor Windows
.\gradlew.bat :rc-mobile:assembleDebug  # genera el APK de debug
```

## Actualizaciones

El receptor y la app móvil consultan una vez al día la última **Release** de este repositorio en GitHub (solo la versión, sin datos del usuario). Si es más nueva que la instalada, muestran un aviso con un botón que abre su página de descarga. Sin Internet no pasa nada: el control por red local sigue funcionando.

Para publicar una versión:

1. Subir `VERSION` en `rc-desktop/.../RyuClickDesktop.java` y `versionName`/`versionCode` en `rc-mobile/build.gradle.kts`.
2. Crear en GitHub una Release con etiqueta `vX.Y.Z` (por ejemplo `v0.2.0`) y adjuntar el instalador y el APK.

Los borradores y las preversiones no generan aviso.

## Documentación
- [Especificación de requisitos (SRS)](docs/SRS.md)
- [Protocolo RC v1: formato de datagrama](docs/PROTOCOL.md)
