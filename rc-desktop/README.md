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

## Estado

- `session.ReceiverSession`: máquina de estados sin red ni reloj propio (HELLO, STATE cada 500 ms, timeout 2 s, CLOSE).
- `session.Receiver`: abre el puerto, genera el QR y mantiene la sesión DTLS en el hilo `rc-receiver`.
- `session.ControlEventHandler`: punto de entrada de los eventos de control.
- `input.InputApplier`: aplica totales acumulados (descarta secuencias viejas), botones en orden y sin duplicados con ACK, lleva el cursor al punto de cada botón antes de pulsarlo y solo suelta los botones que pulsó RC (PA-03, PA-04, PA-05).
- `input.SendInputMouse`: adaptador JNA de `SendInput` (marca `dwExtraInfo` = `RCLK`). Windows no deja controlar ventanas elevadas ni el escritorio seguro (UIPI); la aceleración del puntero de Windows puede cambiar la distancia final.
- `network.LanAddressFinder`: elige la IP LAN para el QR evitando VPN y adaptadores virtuales.
- `session.ReceiverController`: interruptor "Permitir conexiones", renovación automática del QR y estado para la ventana.
- `ui`: ventana fija de 1024x576 según el diseño (`docs/design/desktop-mockup.png`) con las páginas Inicio, Conexiones, Configuración y Acerca de. Los iconos y el logo son los SVG de `src/main/resources/.../assets`.
- Capturas de verificación: `.\gradlew.bat :rc-desktop:test` las genera en `rc-desktop/build/snapshots`.

Ver [SRS](../docs/SRS.md) §5, §6.2.
