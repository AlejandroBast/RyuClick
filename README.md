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

## Documentación
- [Especificación de requisitos (SRS)](docs/SRS.md)
