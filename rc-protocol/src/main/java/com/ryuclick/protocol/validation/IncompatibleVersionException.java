package com.ryuclick.protocol.validation;

/** El datagrama usa una versión del protocolo distinta (RF-003, RF-019). */
public class IncompatibleVersionException extends ProtocolException {

    private final int receivedVersion;

    public IncompatibleVersionException(int receivedVersion, int expectedVersion) {
        super("versión de protocolo " + receivedVersion + " incompatible, se esperaba " + expectedVersion);
        this.receivedVersion = receivedVersion;
    }

    public int receivedVersion() {
        return receivedVersion;
    }
}
