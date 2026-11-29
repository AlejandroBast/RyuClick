package com.ryuclick.protocol.packets;

import com.ryuclick.protocol.enums.MessageType;

/** Mensaje lógico del protocolo RC. Cada tipo es inmutable y se valida al construirse. */
public sealed interface Packet permits Hello, Move, ButtonEvent, Ack, State, Close {

    MessageType type();
}
