package com.ryuclick.protocol.validation;

/** Datagrama o mensaje que no cumple el protocolo RC. Debe descartarse sin aplicar nada. */
public class ProtocolException extends Exception {

    public ProtocolException(String message) {
        super(message);
    }
}
