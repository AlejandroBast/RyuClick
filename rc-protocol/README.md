# rc-protocol

Módulo Java compartido entre `rc-mobile` y `rc-desktop`.

Responsabilidad: tipos de mensaje, serialización, secuencias, confirmaciones y versión del protocolo.

| Paquete | Contenido |
|---|---|
| `packets` | HELLO, MOVE, BUTTON, ACK, STATE, CLOSE. |
| `codec` | Codificación y decodificación binaria de datagramas. |
| `enums` | Tipos de mensaje, botones, acciones DOWN/UP. |
| `validation` | Validación de tipos, rangos y tamaños antes de aplicar eventos. |
| `security` | Clave y datos del QR, handshake DTLS con PSK (receptor y teléfono) y canal seguro. Compartido porque es idéntico en ambos extremos. |

Formato binario v1 documentado en [docs/PROTOCOL.md](../docs/PROTOCOL.md). El puerto y la política de reintentos siguen siendo provisionales. Ver [SRS](../docs/SRS.md) §5.
