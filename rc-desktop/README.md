# rc-desktop

Receptor Windows de RyuClick (Java, Swing, JNA, SendInput).

Responsabilidad: generar el QR temporal, gestionar la sesión, recibir eventos y aplicarlos al cursor y botones de Windows.

| Paquete | Contenido |
|---|---|
| `ui` | Ventana con nombre del PC, botón Vincular celular, QR, estado y botón Desconectar. |
| `network` | Socket UDP, selección de interfaz LAN y diagnóstico de conectividad. |
| `input` | Adaptador JNA / SendInput (movimiento, botones, rueda) y liberación de botones. |
| `security` | Canal DTLS, clave temporal de un solo uso. |
| `session` | Estados, orden de eventos, ACK, deduplicación y timeout de 2 s. |

Ver [SRS](../docs/SRS.md) §5, §6.2.
