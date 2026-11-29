# rc-mobile

Cliente Android de RyuClick (Java, Android Studio).

Responsabilidad: captura táctil, reconocimiento de gestos, sensibilidad, vinculación por QR y transmisión de eventos al receptor.

| Paquete | Contenido |
|---|---|
| `ui` | Pantalla de vinculación (escáner QR) y pantalla de control (superficie táctil, precisión, desconexión). |
| `gestures` | Distinción toque / deslizamiento, scroll de dos dedos, arrastre y modo precisión. |
| `network` | Envío y recepción de datagramas UDP. |
| `security` | Canal DTLS y autenticación con la clave de vinculación. |
| `session` | Estados de sesión, totales acumulados, secuencias y reenvío de botones. |

Ver [SRS](../docs/SRS.md) §3, §6.1.
