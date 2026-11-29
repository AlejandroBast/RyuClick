package com.ryuclick.protocol.codec;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.ProtocolVersion;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import com.ryuclick.protocol.validation.IncompatibleVersionException;
import com.ryuclick.protocol.validation.ProtocolException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PacketCodecTest {

    private static final int SESSION = 0x1234ABCD;

    static List<Packet> todosLosTipos() {
        return List.of(
                new Hello("PC-Salón ñ"),
                new Move(7, 30, -12, 3, 2),
                new State(8, Integer.MAX_VALUE, Integer.MIN_VALUE, 0, 0),
                new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 30, -12, 3),
                new ButtonEvent(2, Button.RIGHT, ButtonAction.UP, 0, 0, 0),
                new Ack(5),
                new Close(CloseReason.TIMEOUT));
    }

    @ParameterizedTest
    @MethodSource("todosLosTipos")
    void codificarYDecodificarDevuelveElMismoPaquete(Packet packet) throws ProtocolException {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, packet));

        Envelope decoded = PacketCodec.decode(data);

        assertEquals(SESSION, decoded.sessionId());
        assertEquals(packet, decoded.packet());
    }

    @ParameterizedTest
    @MethodSource("todosLosTipos")
    void ningunPaqueteSuperaElTamanoMaximo(Packet packet) {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, packet));
        assertTrue(data.length <= ProtocolLimits.MAX_DATAGRAM_BYTES, "ocupa " + data.length + " bytes");
    }

    @Test
    void cabeceraTieneElFormatoDocumentado() {
        byte[] data = PacketCodec.encode(new Envelope(0x01020304, new Ack(9)));

        byte[] expected = {'R', 'C', (byte) ProtocolVersion.CURRENT, 0x04, 1, 2, 3, 4, 0, 0, 0, 9};
        assertArrayEquals(expected, data);
    }

    @Test
    void decodificaConDesplazamientoDentroDeUnBuffer() throws ProtocolException {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Ack(3)));
        byte[] buffer = new byte[data.length + 10];
        System.arraycopy(data, 0, buffer, 5, data.length);

        Envelope decoded = PacketCodec.decode(buffer, 5, data.length);

        assertEquals(new Ack(3), decoded.packet());
    }

    @Test
    void rechazaVersionIncompatible() {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Hello("PC")));
        data[2] = (byte) (ProtocolVersion.CURRENT + 1);

        IncompatibleVersionException e =
                assertThrows(IncompatibleVersionException.class, () -> PacketCodec.decode(data));
        assertEquals(ProtocolVersion.CURRENT + 1, e.receivedVersion());
    }

    @Test
    void rechazaCabeceraInvalida() {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Ack(1)));
        data[0] = 'X';
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(data));
    }

    @Test
    void rechazaTipoDesconocido() {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Ack(1)));
        data[3] = 0x7F;
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(data));
    }

    @Test
    void rechazaDatagramaDemasiadoCorto() {
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(new byte[] {'R', 'C', 1}));
    }

    @Test
    void rechazaDatagramaDemasiadoGrande() {
        byte[] data = new byte[ProtocolLimits.MAX_DATAGRAM_BYTES + 1];
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(data));
    }

    @Test
    void rechazaCuerpoIncompleto() {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Move(1, 2, 3, 4, 0)));
        byte[] truncated = Arrays.copyOf(data, data.length - 1);
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncated));
    }

    @Test
    void rechazaBytesSobrantes() {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Ack(1)));
        byte[] extended = Arrays.copyOf(data, data.length + 1);
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(extended));
    }

    @Test
    void rechazaBotonDesconocido() {
        byte[] data = PacketCodec.encode(
                new Envelope(SESSION, new ButtonEvent(1, Button.LEFT, ButtonAction.DOWN, 0, 0, 0)));
        data[PacketCodec.HEADER_BYTES + 4] = 0x09;
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(data));
    }

    @Test
    void rechazaSecuenciaNegativa() {
        byte[] data = PacketCodec.encode(new Envelope(SESSION, new Ack(1)));
        data[PacketCodec.HEADER_BYTES] = (byte) 0x80;
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(data));
    }

    @Test
    void rechazaNombreVacioOUtf8Invalido() {
        byte[] vacio = {'R', 'C', (byte) ProtocolVersion.CURRENT, 0x01, 0, 0, 0, 0, 0};
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(vacio));

        byte[] invalido = {'R', 'C', (byte) ProtocolVersion.CURRENT, 0x01, 0, 0, 0, 0, 1, (byte) 0xFF};
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(invalido));
    }
}
