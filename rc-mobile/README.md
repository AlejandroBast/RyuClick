# rc-mobile

Cliente Android de RyuClick (Java, sin AndroidX). minSdk 26, targetSdk 37.

Pantallas según el diseño del usuario: **Inicio** (Escanear QR, Introducir código, dispositivos recientes) y **Touchpad** (superficie neón, L / Scroll / R, precisión en la cabecera y modo pantalla completa).

| Paquete | Contenido |
|---|---|
| `ui` | `MainActivity` (Inicio, Touchpad, pantalla completa, menús), `TouchSurfaceView`, `ScanActivity` + `ScanOverlayView` (lector QR con ZXing, sin servicios externos). |
| `gestures` | `GestureRecognizer`: mover, toque, doble toque, arrastre, clic derecho con dos dedos, scroll con dos dedos, modo scroll y precisión. Sin clases de Android: se prueba en la JVM. |
| `session` | `RecentDevices`: historial (nombre, IP, fecha, favorito). Nunca guarda claves. |

La sesión del teléfono y el cliente de red (`PhoneSession`, `PhoneClient`) están en `rc-protocol` (`com.ryuclick.protocol.client`) para poder probarlos contra el receptor real.

## Permisos

- `INTERNET`: UDP + DTLS con el PC de la red local.
- `ACCESS_LOCAL_NETWORK`: obligatorio desde Android 17 (targetSdk 37); se pide al conectar.
- `CAMERA`: leer el QR; se pide al abrir el lector.

## Gestos (umbrales iniciales, a calibrar en dispositivos reales)

| Gesto | Acción |
|---|---|
| Deslizar un dedo | Mover el cursor (2,4 px por dp; precisión ×0,35) |
| Toque breve (≤220 ms, ≤8 dp) | Clic izquierdo |
| Dos toques (≤300 ms entre ellos) | Doble clic |
| Doble toque manteniendo el segundo | Arrastrar hasta levantar el dedo |
| Toque con dos dedos (≤300 ms) | Clic derecho |
| Dos dedos en vertical | Scroll natural (~30 dp por muesca) |

Ver [SRS](../docs/SRS.md) §3, §6.1.
