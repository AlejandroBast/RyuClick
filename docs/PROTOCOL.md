# Protocolo RC v1 — formato de datagrama

> Concreta el contrato lógico del [SRS §5](SRS.md). Los valores marcados como **provisional** se ajustarán tras las pruebas.
> Implementación: `rc-protocol` → `com.ryuclick.protocol.codec.PacketCodec`.

## Transporte

| Parámetro | Valor |
|---|---|
| Transporte | UDP dentro de un canal DTLS (el cifrado lo aporta DTLS, no este formato) |
| Puerto por defecto | `47820` (**provisional**) |
| Tamaño máximo de datagrama RC | 128 bytes |
| Orden de bytes | Big-endian |
| Enteros | `i32` con signo, complemento a dos; `u8` sin signo |

## Cabecera (8 bytes, todos los mensajes)

| Offset | Tamaño | Campo | Valor |
|---|---|---|---|
| 0 | 2 | magic | `'R' 'C'` (`0x52 0x43`) |
| 2 | 1 | versión | `1` (`ProtocolVersion.CURRENT`) |
| 3 | 1 | tipo | ver tabla de tipos |
| 4 | 4 | sessionId | `i32` asignado al vincular; el receptor descarta otros |

## Tipos y cuerpos

| Código | Tipo | Cuerpo | Bytes cuerpo |
|---|---|---|---|
| `0x01` | HELLO | `nameLen u8` + nombre UTF-8 (1–64 bytes, no en blanco) | 2–65 |
| `0x02` | MOVE | `updateSeq i32`, `totalX i32`, `totalY i32`, `totalWheel i32`, `lastButtonSeq i32` | 20 |
| `0x03` | BUTTON | `buttonSeq i32`, `button u8`, `action u8`, `totalX i32`, `totalY i32`, `totalWheel i32` | 18 |
| `0x04` | ACK | `lastAppliedButtonSeq i32` | 4 |
| `0x05` | STATE | igual que MOVE | 20 |
| `0x06` | CLOSE | `reason u8` | 1 |

### Códigos

| Campo | Valores |
|---|---|
| `button` | `0x01` LEFT, `0x02` RIGHT |
| `action` | `0x01` DOWN, `0x02` UP |
| `reason` | `0x01` USER, `0x02` TIMEOUT, `0x03` ERROR |

## Reglas

- **Secuencias** (`updateSeq`, `buttonSeq`, `lastButtonSeq`, `lastAppliedButtonSeq`) son `≥ 0`. Empiezan en 0 al iniciar sesión y solo crecen. `buttonSeq` empieza en **1**; `0` en `lastButtonSeq` significa "ningún evento de botón todavía".
- **Totales** (`totalX`, `totalY`, `totalWheel`) son acumulados lógicos de la sesión y pueden ser negativos. El receptor aplica `nuevo − último aplicado` (SRS §5.2).
- MOVE y STATE comparten `updateSeq`: el receptor descarta cualquiera con secuencia ≤ a la última aplicada.
- BUTTON lleva los totales del instante del cambio: el receptor aplica primero el movimiento hasta esos totales y luego el botón (RF-016). Se confirma con ACK; un duplicado repite el ACK sin aplicarse (RF-015).
- Un datagrama se **rechaza entero** si: es más corto que la cabecera o mayor de 128 bytes, el magic no es `RC`, la versión no coincide (`IncompatibleVersionException`), el tipo o algún código es desconocido, faltan bytes, sobran bytes, una secuencia es negativa o el nombre no es UTF-8 válido.

## Ejemplo

ACK del evento 9 en la sesión `0x01020304`:

```text
52 43 01 04 01 02 03 04 00 00 00 09
 R  C  v1 ACK └ sessionId ┘ └ seq 9 ┘
```

## Vinculación y DTLS

Implementación: `rc-protocol` → `com.ryuclick.protocol.security`.

### QR

```text
ryuclick://pair?v=1&h=<ip>&p=<puerto>&s=<sessionId hex>&k=<clave base64url>
```

| Dato | Contenido |
|---|---|
| `v` | Versión de protocolo; si no coincide el teléfono informa "versión incompatible" |
| `h`, `p` | IP LAN y puerto UDP del receptor |
| `s` | `sessionId` aleatorio de esta vinculación; viaja en la cabecera de cada datagrama |
| `k` | Clave aleatoria de 32 bytes (`PairingKey`), solo en memoria, caduca y es de un solo uso |

`PairingInfo.toString()` y `PairingKey.toString()` nunca muestran la clave.

### Handshake

| Parámetro | Valor |
|---|---|
| Biblioteca | Bouncy Castle `bctls-jdk18on` 1.87, crypto `BcTlsCrypto` (Java puro, igual en Android y Windows) |
| Protocolo | DTLS 1.2 |
| Autenticación | PSK = clave del QR; identidad PSK = `rc1-<sessionId hex>` |
| Suites | `TLS_ECDHE_PSK_WITH_CHACHA20_POLY1305_SHA256`, `TLS_ECDHE_PSK_WITH_AES_128_GCM_SHA256` (ECDHE da secreto hacia adelante) |
| Anti-suplantación | `DTLSVerifier` (cookie HelloVerifyRequest) antes de reservar estado |
| Timeout de handshake | 5 s (**provisional**) |

Comportamiento del receptor (`DtlsReceiver.accept`):

1. Espera ClientHello hasta el plazo dado o hasta que caduque la clave.
2. Si el handshake falla (clave incorrecta, interrupción), **la clave no se gasta** y sigue esperando.
3. Si sale bien, **consume la clave** y conecta el socket solo a ese teléfono: el sistema descarta datagramas de cualquier otro origen (RF-005).

Después, `SecureChannel` envía y recibe paquetes RC y descarta los de otro `sessionId`.

## Pendiente

- Puerto definitivo y política de reintentos de BUTTON (número y plazo).
- Duración de la clave del QR (los tests usan 2 min).
- Evaluar DTLS 1.3 con PSK externa (Bouncy Castle ya lo soporta) cuando el prototipo funcione en el teléfono.
- Reducir el tamaño del APK con R8 en release (Bouncy Castle completo ocupa ~4 MB en debug).
