package com.ryuclick.protocol.codec;

import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.ProtocolVersion;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.enums.MessageType;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.ButtonEvent;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import com.ryuclick.protocol.packets.Packet;
import com.ryuclick.protocol.packets.State;
import com.ryuclick.protocol.validation.IncompatibleVersionException;
import com.ryuclick.protocol.validation.ProtocolException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Codificación binaria de los datagramas RC. Formato descrito en docs/PROTOCOL.md.
 *
 * <pre>
 * cabecera (8 bytes): 'R' 'C' | versión u8 | tipo u8 | sessionId i32
 * cuerpo: según el tipo, enteros big-endian
 * </pre>
 *
 * <p>Sin estado y seguro para usar desde varios hilos.
 */
public final class PacketCodec {

    public static final int HEADER_BYTES = 8;

    static final byte MAGIC_0 = 'R';
    static final byte MAGIC_1 = 'C';

    private PacketCodec() {
    }

    /** Codifica un paquete en un datagrama listo para enviar por el canal DTLS. */
    public static byte[] encode(Envelope envelope) {
        Packet packet = envelope.packet();
        byte[] name = packet instanceof Hello hello
                ? hello.displayName().getBytes(StandardCharsets.UTF_8)
                : null;
        ByteBuffer out = ByteBuffer.allocate(HEADER_BYTES + bodyLength(packet, name))
                .order(ByteOrder.BIG_ENDIAN);
        out.put(MAGIC_0).put(MAGIC_1);
        out.put((byte) ProtocolVersion.CURRENT);
        out.put((byte) packet.type().code());
        out.putInt(envelope.sessionId());

        if (packet instanceof Hello) {
            out.put((byte) name.length).put(name);
        } else if (packet instanceof Move m) {
            putMotion(out, m.updateSequence(), m.totalX(), m.totalY(), m.totalWheel(), m.lastButtonSequence());
        } else if (packet instanceof State s) {
            putMotion(out, s.updateSequence(), s.totalX(), s.totalY(), s.totalWheel(), s.lastButtonSequence());
        } else if (packet instanceof ButtonEvent b) {
            out.putInt(b.buttonSequence());
            out.put((byte) b.button().code());
            out.put((byte) b.action().code());
            out.putInt(b.totalX()).putInt(b.totalY()).putInt(b.totalWheel());
        } else if (packet instanceof Ack a) {
            out.putInt(a.lastAppliedButtonSequence());
        } else if (packet instanceof Close c) {
            out.put((byte) c.reason().code());
        }
        return out.array();
    }

    /** Decodifica un datagrama completo. */
    public static Envelope decode(byte[] data) throws ProtocolException {
        return decode(data, 0, data.length);
    }

    /**
     * Decodifica un datagrama. Rechaza datagramas demasiado grandes, con cabecera inválida,
     * versión distinta, tipo desconocido, campos fuera de rango o bytes sobrantes.
     */
    public static Envelope decode(byte[] data, int offset, int length) throws ProtocolException {
        if (length < HEADER_BYTES) {
            throw new ProtocolException("datagrama demasiado corto: " + length + " bytes");
        }
        if (length > ProtocolLimits.MAX_DATAGRAM_BYTES) {
            throw new ProtocolException("datagrama demasiado grande: " + length + " bytes");
        }
        ByteBuffer in = ByteBuffer.wrap(data, offset, length).order(ByteOrder.BIG_ENDIAN);
        if (in.get() != MAGIC_0 || in.get() != MAGIC_1) {
            throw new ProtocolException("cabecera RC inválida");
        }
        int version = Byte.toUnsignedInt(in.get());
        if (!ProtocolVersion.isCompatible(version)) {
            throw new IncompatibleVersionException(version, ProtocolVersion.CURRENT);
        }
        int typeCode = Byte.toUnsignedInt(in.get());
        MessageType type = MessageType.fromCode(typeCode);
        if (type == null) {
            throw new ProtocolException("tipo de mensaje desconocido: " + typeCode);
        }
        int sessionId = in.getInt();

        Packet packet;
        try {
            switch (type) {
                case HELLO:
                    packet = readHello(in);
                    break;
                case MOVE:
                    packet = new Move(in.getInt(), in.getInt(), in.getInt(), in.getInt(), in.getInt());
                    break;
                case STATE:
                    packet = new State(in.getInt(), in.getInt(), in.getInt(), in.getInt(), in.getInt());
                    break;
                case BUTTON:
                    packet = readButton(in);
                    break;
                case ACK:
                    packet = new Ack(in.getInt());
                    break;
                case CLOSE:
                    packet = readClose(in);
                    break;
                default:
                    throw new ProtocolException("tipo sin decodificador: " + type);
            }
        } catch (BufferUnderflowException e) {
            throw new ProtocolException("cuerpo incompleto para " + type);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("campo inválido en " + type + ": " + e.getMessage());
        }
        if (in.hasRemaining()) {
            throw new ProtocolException("bytes sobrantes en " + type + ": " + in.remaining());
        }
        return new Envelope(sessionId, packet);
    }

    private static int bodyLength(Packet packet, byte[] name) {
        switch (packet.type()) {
            case HELLO:
                return 1 + name.length;
            case MOVE:
            case STATE:
                return 20;
            case BUTTON:
                return 18;
            case ACK:
                return 4;
            case CLOSE:
                return 1;
            default:
                throw new IllegalStateException("tipo sin tamaño: " + packet.type());
        }
    }

    private static void putMotion(ByteBuffer out, int seq, int x, int y, int wheel, int lastButton) {
        out.putInt(seq).putInt(x).putInt(y).putInt(wheel).putInt(lastButton);
    }

    private static Hello readHello(ByteBuffer in) throws ProtocolException {
        int nameLength = Byte.toUnsignedInt(in.get());
        if (nameLength > ProtocolLimits.MAX_NAME_BYTES) {
            throw new ProtocolException("nombre visible demasiado largo: " + nameLength + " bytes");
        }
        byte[] name = new byte[nameLength];
        in.get(name);
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(name))
                    .toString();
            return new Hello(text);
        } catch (CharacterCodingException e) {
            throw new ProtocolException("nombre visible no es UTF-8 válido");
        }
    }

    private static ButtonEvent readButton(ByteBuffer in) throws ProtocolException {
        int sequence = in.getInt();
        int buttonCode = Byte.toUnsignedInt(in.get());
        int actionCode = Byte.toUnsignedInt(in.get());
        Button button = Button.fromCode(buttonCode);
        ButtonAction action = ButtonAction.fromCode(actionCode);
        if (button == null) {
            throw new ProtocolException("botón desconocido: " + buttonCode);
        }
        if (action == null) {
            throw new ProtocolException("acción de botón desconocida: " + actionCode);
        }
        return new ButtonEvent(sequence, button, action, in.getInt(), in.getInt(), in.getInt());
    }

    private static Close readClose(ByteBuffer in) throws ProtocolException {
        int code = Byte.toUnsignedInt(in.get());
        CloseReason reason = CloseReason.fromCode(code);
        if (reason == null) {
            throw new ProtocolException("motivo de cierre desconocido: " + code);
        }
        return new Close(reason);
    }
}
