# rc-protocol

Módulo Java compartido entre `rc-mobile` y `rc-desktop`.

Responsabilidad: tipos de mensaje, serialización, secuencias, confirmaciones y versión del protocolo.

| Paquete | Contenido |
|---|---|
| `packets` | HELLO, MOVE, BUTTON, ACK, STATE, CLOSE. |
| `codec` | Codificación y decodificación binaria de datagramas. |
| `enums` | Tipos de mensaje, botones, acciones DOWN/UP. |
| `validation` | Validación de tipos, rangos y tamaños antes de aplicar eventos. |

El formato binario, puerto y política de reintentos están pendientes de definir. Ver [SRS](../docs/SRS.md) §5.
