# RyuClick (RC) — Remote Control

## Especificación de requisitos de software (SRS)

| Campo | Valor |
|---|---|
| Producto | RyuClick (RC) |
| Versión del documento | 1.0 |
| Estado | Propuesta de desarrollo |
| Alcance | MVP para Android y Windows |
| Arquitectura | Cliente-servidor modular |
| Transporte | UDP sobre red local, protegido mediante DTLS |
| Distribución prevista | Código abierto; licencia pendiente de seleccionar |

> Your touch. Your control.

## 1. Introducción

### 1.1 Propósito
RyuClick transforma la pantalla táctil de un teléfono en un touchpad inalámbrico para controlar el cursor de un computador en tiempo real mediante una red local. No requiere conexión a Internet, servidores externos ni servicios en la nube.

### 1.2 Objetivo
Permitir que una persona controle el escritorio de Windows desde su teléfono, incluyendo movimiento relativo, clics, desplazamiento vertical y arrastre de elementos, con baja latencia y una sesión autenticada.

### 1.3 Alcance del MVP
- Aplicación cliente Android y receptor Windows.
- Vinculación mediante QR temporal y una sesión activa por receptor.
- Movimiento relativo multitáctil, clic izquierdo, derecho y doble clic, scroll y arrastre.
- Modo precisión sin saltos del cursor.
- Comunicación UDP protegida por DTLS, recuperación de movimientos perdidos y confirmación de eventos de botón.
- Desconexión segura y liberación de botones.
- APK y receptor instalable.

Fuera del MVP: teclado remoto, multimedia, giroscopio, Linux, macOS, iOS, control por Internet, múltiples clientes simultáneos, reconexión con credenciales persistentes y servicios en la nube.

### 1.4 Usuarios y escenario
Personas que desean manejar su computador a distancia, por ejemplo desde un sofá con el PC conectado a un televisor. El usuario abre el receptor, vincula el teléfono y puede abrir carpetas, recorrer listas y arrastrar archivos.

### 1.5 Definiciones
| Término | Definición |
|---|---|
| UDP | Protocolo de transporte de datagramas sin garantía de entrega ni orden. |
| DTLS | Protocolo que proporciona protección criptográfica para datagramas. |
| ACK | Confirmación de aplicación de un evento. |
| LAN | Red de área local. |
| JNA | Biblioteca Java para acceder a funciones nativas. |
| SendInput | API de Windows para generar eventos de entrada. |
| MVP | Producto mínimo viable. |

## 2. Descripción general y arquitectura

```mermaid
flowchart LR
    subgraph A[Android]
        UI[Interfaz táctil] --> G[Reconocimiento de gestos]
        G --> S[Gestión de sesión y protocolo]
    end
    S <-->|UDP + DTLS por LAN| R[Receptor Windows]
    R --> O[Orden y validación de eventos]
    O --> I[Adaptador JNA / SendInput]
    I --> W[Cursor y botones de Windows]
```

El teléfono se conecta por Wi-Fi y el PC por Wi-Fi o Ethernet. Ambos deben poder comunicarse directamente; estar conectados al mismo router no garantiza conectividad si hay aislamiento de clientes o reglas de firewall.

| Componente | Responsabilidad | Tecnología propuesta |
|---|---|---|
| rc-mobile | Captura táctil, reconocimiento de gestos, sensibilidad, vinculación y transmisión | Android Studio, Java |
| rc-desktop | QR, sesión, recepción y aplicación de eventos | Java, Swing, JNA, SendInput |
| rc-protocol | Tipos de mensaje, serialización, secuencias, confirmaciones y versión | Módulo Java compartido |
| Seguridad | Autenticación y cifrado del canal | Biblioteca DTLS compatible con ambos entornos; Bouncy Castle como candidata |

No se necesita base de datos, broker de mensajes, backend HTTP ni microservicios para el MVP. Los datos de sesión permanecen en memoria.

### 2.1 Organización propuesta del repositorio
```text
RyuClick/
├── rc-mobile/
│   └── src/  # ui, gestures, network, security, session
├── rc-desktop/
│   └── src/  # ui, network, input, security, session
├── rc-protocol/
│   └── src/  # packets, codec, enums, validation
├── assets/
│   └── icons/
├── docs/
│   └── SRS.md
└── README.md
```

Patrones sugeridos, no obligatorios: Adapter para SendInput, State para las sesiones, Strategy para sensibilidad, Observer para cambios de conexión y Command para acciones de entrada.

## 3. Requisitos funcionales

Todos los requisitos RF siguientes pertenecen al MVP.

| ID | Requisito | Criterio funcional |
|---|---|---|
| RF-001 | Generar QR temporal en Windows | Mostrar nombre del PC y datos de vinculación. |
| RF-002 | Escanear QR en Android | Leer el código sin depender de servicios externos y solicitar permiso de cámara cuando corresponda. |
| RF-003 | Establecer sesión protegida | Autenticar extremos, negociar protección DTLS y comprobar versión del protocolo antes de aceptar gestos. |
| RF-004 | Mostrar estado de conexión | Ambos extremos muestran estado y nombre del equipo vinculado. |
| RF-005 | Limitar clientes | Solo un teléfono puede controlar el receptor por sesión. |
| RF-006 | Mover cursor | Deslizamiento de un dedo produce desplazamiento relativo continuo. |
| RF-007 | Reiniciar referencia táctil | Levantar y volver a apoyar el dedo no produce saltos. |
| RF-008 | Clic izquierdo | Un toque breve genera una pulsación y liberación. |
| RF-009 | Doble clic | Dos toques rápidos generan dos clics en orden. |
| RF-010 | Clic derecho | Un toque breve con dos dedos abre el menú contextual. |
| RF-011 | Scroll | Deslizamiento vertical de dos dedos desplaza el contenido. |
| RF-012 | Arrastrar y soltar | Doble toque manteniendo el segundo inicia arrastre; levantar el dedo libera el botón. |
| RF-013 | Modo precisión | Alternar sensibilidad reduce el recorrido de movimientos nuevos sin cambiar la posición actual. |
| RF-014 | Recuperar movimiento perdido | Aplicar diferencias de totales acumulados y descartar actualizaciones antiguas. |
| RF-015 | Confirmar botones | Confirmar eventos aplicados, reenviar ante falta de ACK y evitar ejecuciones duplicadas. |
| RF-016 | Ordenar botones y movimiento | Respetar el punto de movimiento asociado a cada cambio de botón. |
| RF-017 | Supervisar sesión | Intercambiar estado periódico y detectar expiración de conexión. |
| RF-018 | Desconectar | Permitir cierre desde cualquiera de los extremos y liberar botones mantenidos por RC. |
| RF-019 | Informar errores | Orientar sobre red, firewall, permisos, versión incompatible e interfaz de red. |
| RF-020 | Renovar vinculación | Una nueva sesión requiere un QR nuevo. |

### 3.1 Reglas de gestos
El reconocimiento distingue toque y deslizamiento mediante distancia y duración. Los umbrales se calibrarán en dispositivos reales. Un gesto de scroll termina al levantar ambos dedos. Un contacto nuevo establece una nueva referencia táctil, conservando los totales de desplazamiento de la sesión. Los gestos deben ser mutuamente excluyentes para evitar clics accidentales durante scroll o arrastre.

## 4. Requisitos no funcionales

| ID | Categoría | Requisito verificable |
|---|---|---|
| RNF-001 | Independencia | Operar con el router sin acceso a Internet. |
| RNF-002 | Rendimiento | Meta inicial de latencia extremo a extremo: 80 ms o menos en al menos 48 de 50 inicios de movimiento. |
| RNF-003 | Frecuencia | Comenzar con un máximo de 60 actualizaciones de movimiento por segundo; ajustar según mediciones. |
| RNF-004 | Seguridad | Autenticar ambos extremos y cifrar datagramas con DTLS; rechazar eventos no autorizados. |
| RNF-005 | Privacidad | No enviar gestos ni credenciales a servicios externos. |
| RNF-006 | Fiabilidad | Recuperar actualizaciones perdidas y evitar duplicados de eventos de botón durante una sesión. |
| RNF-007 | Recuperación | Liberar botones y cerrar sesión tras 2 segundos sin señal válida; valor inicial sujeto a pruebas. |
| RNF-008 | Usabilidad | Superficie táctil amplia, precisión y desconexión fuera del área de gestos. |
| RNF-009 | Mantenibilidad | Separar interfaz, red, sesión, protocolo y acceso nativo. |
| RNF-010 | Compatibilidad | Android y Windows; versiones mínimas pendientes de definir. |
| RNF-011 | Distribución | Entregar APK y receptor instalable. |

## 5. Protocolo RC sobre UDP

### 5.1 Contrato lógico
Los mensajes se transmiten por el canal DTLS. La tabla define campos lógicos, no un formato binario definitivo. La versión, identificación de sesión, tipos, tamaños máximos, codificación, puerto y política de reintentos se concretarán antes de implementar el codec.

| Tipo propuesto | Campos | Tratamiento |
|---|---|---|
| HELLO | Versión, nombre visible | Validar compatibilidad de sesión. |
| MOVE | Secuencia de actualización, total X, total Y, total de rueda, último evento de botón generado | Aplicar diferencias acumuladas, descartar secuencias antiguas; esperar cambios de botón pendientes. |
| BUTTON | Secuencia de evento, botón, acción DOWN/UP, totales X/Y/rueda en el instante | Aplicar movimiento asociado y cambio de botón en orden. |
| ACK | Último evento de botón aplicado | Confirmar aplicación; ante duplicados repetir ACK. |
| STATE | Secuencia de actualización, totales acumulados y último evento de botón | Recuperar estado y supervisar conexión. |
| CLOSE | Solicitud de cierre | Invalidar sesión y liberar botones propios. |

### 5.2 Movimiento acumulado
Si el receptor aplicó un total X de 12 y recibe una actualización nueva con X=30, aplica un desplazamiento de +18. Se conserva el acumulado lógico, no la posición absoluta del cursor en el monitor. Los totales se reinician al iniciar una sesión nueva. La aceleración del sistema y los límites de pantalla pueden afectar la posición física final.

### 5.3 Eventos críticos
Los botones usan secuencias independientes del movimiento y confirmaciones de aplicación. Un evento duplicado no debe ejecutarse dos veces. Cuando llega movimiento dependiente de un evento de botón pendiente, se conserva la actualización más reciente hasta procesar los cambios requeridos. Los eventos de botón se aplican en orden, con reintentos limitados. Si se supera el plazo, cerrar sesión y liberar botones. Esta estrategia busca aplicación única dentro de una sesión activa, no garantiza entrega ante una desconexión definitiva.

### 5.4 Estados de sesión
```mermaid
stateDiagram-v2
    [*] --> Desconectado
    Desconectado --> Vinculando: QR nuevo
    Vinculando --> Conectado: Autenticación y versión válidas
    Vinculando --> Desconectado: Error o expiración
    Conectado --> Cerrando: Cierre o timeout
    Cerrando --> Desconectado: Liberar botones e invalidar sesión
```

### 5.5 Seguridad y conectividad
- El QR incluye IP local alcanzable, puerto y clave aleatoria temporal de un solo uso.
- DTLS autentica los extremos mediante un mecanismo compatible con la clave de vinculación y protege los datagramas.
- La clave caduca, permanece en memoria y se invalida después de vincular o cancelar. Duración y parámetros criptográficos pendientes de definir.
- El receptor acepta únicamente eventos de la sesión autenticada y valida tipos, rangos y tamaños antes de invocar SendInput.
- No registrar secretos en logs ni exponer el receptor deliberadamente a Internet.
- Seleccionar la interfaz LAN adecuada cuando existan VPN, Wi-Fi y Ethernet; informar sobre firewall privado y aislamiento de red.
- Intercambiar señales de estado cada 500 ms inicialmente. Si Windows no recibe una señal válida durante 2 segundos, libera los botones de RC y termina la sesión. El cierre explícito libera al procesar el mensaje; el timeout cubre la pérdida de dicho mensaje.
- SendInput está sujeto a permisos y restricciones de Windows; no se promete control de escritorios seguros o aplicaciones elevadas.

## 6. Interfaces e identidad visual

### 6.1 Android
Pantalla de vinculación con escáner QR y estado de conexión; pantalla de control con nombre del PC, superficie táctil amplia y controles de precisión y desconexión. Los gestos son el mecanismo principal de interacción. Los botones visibles izquierdo/derecho son una mejora opcional.

### 6.2 Windows
Ventana con nombre del PC, botón Vincular celular, QR temporal, estado de sesión, nombre del teléfono y botón Desconectar. Los errores deben ser comprensibles. La bandeja del sistema e inicio automático quedan como mejoras opcionales.

### 6.3 Identidad de marca
Nombre completo: **RyuClick**. Abreviatura: **RC**, también interpretable como Remote Control. Icono: silueta de mouse combinada con un rostro abstracto de dragón, cuernos, ojos y rueda central. Usar el SVG vectorial aprobado como base del recurso de marca.

| Token | Color | Uso |
|---|---|---|
| primary | `#FF00AA` | Electric Magenta, marca y acciones principales |
| primary-hover | `#FF45D4` | Hyper Pink, estados activos |
| secondary | `#8000FF` | Cyber Purple, acento secundario |
| background | `#0D0A12` | Deep Void, fondo |
| surface | `#1B1523` | Dark Graphite, tarjetas |
| border | `#30243D` | Muted Violet, separadores |
| text | `#F8F5FF` | Pure White, texto principal |
| text-muted | `#A99AB8` | Texto secundario |

Degradado de marca: `linear-gradient(135deg, #FF00AA, #8000FF)`. Usar contraste suficiente en textos y no depender exclusivamente del color para comunicar estados.

## 7. Casos de uso

| ID | Caso | Flujo principal | Alternativa |
|---|---|---|---|
| CU-01 | Vincular | Abrir receptor, generar QR, escanear, autenticar y mostrar conectado | QR inválido, caducado, red inaccesible o receptor ocupado: informar y no habilitar control. |
| CU-02 | Controlar cursor | Deslizar, levantar y volver a apoyar el dedo | Pérdida de datagrama: recuperar con actualización acumulada. |
| CU-03 | Arrastrar archivo | Doble toque manteniendo segundo, mover y soltar | Pérdida de ACK: reenviar sin duplicar; timeout: liberar. |
| CU-04 | Activar precisión | Pulsar Precisión, realizar movimiento y volver a pulsar | Sin sesión activa: no emitir eventos de control. |
| CU-05 | Desconectar | Solicitar cierre, liberar botones, invalidar sesión | Corte de Wi-Fi: expiración automática. |

## 8. Validación y criterios de aceptación

| ID | Prueba | Resultado esperado | Trazabilidad |
|---|---|---|---|
| PA-01 | Desconectar salida a Internet del router; vincular desde cero, abrir carpeta y arrastrar archivo con PC por Wi-Fi y Ethernet | Todas las operaciones funcionan | RF-001–012, RNF-001 |
| PA-02 | Grabar dedo y monitor juntos a 120 fps en 50 inicios de movimiento | Al menos 48 presentan respuesta en 80 ms o menos | RF-006, RNF-002–003 |
| PA-03 | Omitir una actualización y entregar otra antigua | Recuperar total lógico, descartar antigua | RF-014 |
| PA-04 | Realizar 10 clics y perder un ACK | Registrar exactamente 10 clics | RF-015 |
| PA-05 | Retrasar DOWN durante arrastre | Tomar elemento en el punto previsto | RF-016 |
| PA-06 | Cortar Wi-Fi durante arrastre | Liberar botón dentro del plazo de expiración; nueva sesión sin arrastre pendiente | RF-017–018, RNF-007 |
| PA-07 | Intentar controlar desde segundo teléfono | Rechazar acceso | RF-005, RNF-004 |
| PA-08 | Activar precisión con cursor quieto y repetir gesto | No saltar y reducir recorrido | RF-013 |
| PA-09 | Probar QR caducado y versión incompatible | Rechazar vinculación con mensaje comprensible | RF-003, RF-019–020 |
| PA-10 | Instalar entregables en equipos de prueba | Cliente y receptor operativos | RNF-010–011 |

## 9. Plan de desarrollo

1. Vinculación local y sesión protegida; probar sin Internet.
2. Movimiento relativo y acumulado; medir fluidez.
3. Clics, rueda, arrastre y pruebas de pérdida, duplicación y desorden.
4. Precisión, cierre y recuperación ante interrupciones.
5. Empaquetado, pruebas de aceptación y documentación.

### 9.1 Evolución propuesta (fuera del MVP)
Sensibilidad configurable, aceleración del puntero, frecuencias de 30/60/120 Hz, vibración háptica, estadísticas de conexión, dispositivos de confianza con credenciales revocables, teclado, multimedia, giroscopio y compatibilidad con otros sistemas operativos.

## 10. Riesgos y decisiones pendientes

| Riesgo o decisión | Tratamiento |
|---|---|
| Pérdidas o reordenamiento UDP | Acumulados, secuencias, ACK y pruebas controladas. |
| Botón mantenido tras corte | Timeout y liberación de botones propios. |
| DTLS en ambos entornos | Prototipar compatibilidad de biblioteca y autenticación antes de consolidar arquitectura. |
| Variación táctil y latencia | Medir y calibrar frecuencia, sensibilidad y umbrales. |
| Firewall y redes aisladas | Diagnóstico de conexión y selección de interfaz. |
| Restricciones SendInput | Probar aplicaciones normales y documentar límites de privilegios. |
| Decisiones no cerradas | Licencia, versiones mínimas, puerto, formato de datagrama, caducidad QR, límites de reintentos, umbrales gestuales y empaquetado. |

## 11. Referencias técnicas

Referencias incluidas en el planteamiento original; no se han verificado sus versiones actuales en esta revisión.

- [Android: gestos multitáctiles](https://developer.android.com/develop/ui/views/touch-and-input/gestures/multi)
- [Microsoft: SendInput](https://learn.microsoft.com/en-us/windows/win32/api/winuser/nf-winuser-sendinput)
- [JNA: User32](https://java-native-access.github.io/jna/5.18.0/javadoc/com/sun/jna/platform/win32/User32.html)
- [RFC 8085: UDP Usage Guidelines](https://www.rfc-editor.org/rfc/rfc8085.html)
- [RFC 9147: DTLS 1.3](https://www.rfc-editor.org/rfc/rfc9147.html)
- [Bouncy Castle TLS](https://downloads.bouncycastle.org/java/docs/bctls-jdk18on-javadoc/org/bouncycastle/tls/package-summary.html)
- [Android: permisos de red local](https://developer.android.com/privacy-and-security/local-network-permission)

---
Documento basado en el planteamiento original del mouse inalámbrico por red local y las decisiones posteriores de identidad de RyuClick. La numeración de requisitos, nombres de mensajes, estructura modular y casos de uso son propuestas de formalización. Las metas de rendimiento son objetivos de prueba, no resultados medidos.
