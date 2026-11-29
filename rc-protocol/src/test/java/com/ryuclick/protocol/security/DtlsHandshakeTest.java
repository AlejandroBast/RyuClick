package com.ryuclick.protocol.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.enums.CloseReason;
import com.ryuclick.protocol.packets.Ack;
import com.ryuclick.protocol.packets.Close;
import com.ryuclick.protocol.packets.Hello;
import com.ryuclick.protocol.packets.Move;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Handshakes DTLS reales por UDP en localhost. */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class DtlsHandshakeTest {

    private static final int SESSION = 0x5EED1234;

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private DatagramSocket receiverSocket;
    private PairingKey key;

    @BeforeEach
    void setUp() throws IOException {
        receiverSocket = new DatagramSocket(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
        key = PairingKey.generate(Duration.ofMinutes(2));
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        receiverSocket.close();
    }

    private PairingInfo infoWithKey(byte[] keyBytes) {
        return new PairingInfo("127.0.0.1", receiverSocket.getLocalPort(), SESSION, keyBytes);
    }

    private Future<SecureChannel> acceptAsync(int timeoutMs) {
        return executor.submit(() -> DtlsReceiver.accept(receiverSocket, key, SESSION, timeoutMs));
    }

    @Test
    void conLaClaveCorrectaSeVinculaYSeIntercambianPaquetes() throws Exception {
        PairingInfo info = infoWithKey(key.bytesIfUsable());
        Future<SecureChannel> accepted = acceptAsync(10_000);

        try (DatagramSocket phoneSocket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(phoneSocket, info);
                SecureChannel receiver = accepted.get(10, TimeUnit.SECONDS)) {

            phone.send(new Hello("Pixel de prueba"));
            assertEquals(new Hello("Pixel de prueba"), receiver.receive(2000));

            phone.send(new Move(1, 30, -12, 0, 0));
            assertEquals(new Move(1, 30, -12, 0, 0), receiver.receive(2000));

            receiver.send(new Ack(0));
            assertEquals(new Ack(0), phone.receive(2000));

            phone.send(new Close(CloseReason.USER));
            assertEquals(new Close(CloseReason.USER), receiver.receive(2000));

            assertEquals(SESSION, receiver.sessionId());
        }
        assertFalse(key.isUsable(), "la clave debe consumirse al vincular");
    }

    @Test
    void receiveDevuelveNullSiNoLlegaNada() throws Exception {
        PairingInfo info = infoWithKey(key.bytesIfUsable());
        Future<SecureChannel> accepted = acceptAsync(10_000);

        try (DatagramSocket phoneSocket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(phoneSocket, info);
                SecureChannel receiver = accepted.get(10, TimeUnit.SECONDS)) {
            assertEquals(null, receiver.receive(200));
        }
    }

    @Test
    void conClaveIncorrectaElTelefonoEsRechazado() throws Exception {
        byte[] wrong = key.bytesIfUsable();
        wrong[0] ^= 0x01;
        Future<SecureChannel> accepted = acceptAsync(3000);

        try (DatagramSocket phoneSocket = new DatagramSocket()) {
            assertThrows(IOException.class, () -> DtlsPhone.connect(phoneSocket, infoWithKey(wrong)));
        }
        Exception e = assertThrows(Exception.class, () -> accepted.get(10, TimeUnit.SECONDS));
        assertTrue(e.getCause() instanceof SocketTimeoutException, "el receptor sigue esperando hasta el plazo");
        assertTrue(key.isUsable(), "un intento fallido no gasta la clave");
    }

    @Test
    void trasUnIntentoFallidoElTelefonoCorrectoAunPuedeVincularse() throws Exception {
        byte[] wrong = key.bytesIfUsable();
        wrong[5] ^= 0x10;
        PairingInfo good = infoWithKey(key.bytesIfUsable());
        Future<SecureChannel> accepted = acceptAsync(15_000);

        try (DatagramSocket intruder = new DatagramSocket()) {
            assertThrows(IOException.class, () -> DtlsPhone.connect(intruder, infoWithKey(wrong)));
        }
        try (DatagramSocket phoneSocket = new DatagramSocket();
                SecureChannel phone = DtlsPhone.connect(phoneSocket, good);
                SecureChannel receiver = accepted.get(10, TimeUnit.SECONDS)) {
            phone.send(new Hello("bueno"));
            assertEquals(new Hello("bueno"), receiver.receive(2000));
        }
    }

    @Test
    void unSegundoTelefonoNoPuedeVincularseConLaMismaClave() throws Exception {
        PairingInfo info = infoWithKey(key.bytesIfUsable());
        Future<SecureChannel> accepted = acceptAsync(10_000);

        try (DatagramSocket firstSocket = new DatagramSocket();
                SecureChannel first = DtlsPhone.connect(firstSocket, info);
                SecureChannel receiver = accepted.get(10, TimeUnit.SECONDS);
                DatagramSocket secondSocket = new DatagramSocket()) {

            assertThrows(IOException.class, () -> DtlsPhone.connect(secondSocket, info));

            // La sesión del primero sigue funcionando.
            first.send(new Hello("primero"));
            assertEquals(new Hello("primero"), receiver.receive(2000));
        }
    }

    @Test
    void conClaveCaducadaElReceptorNoAcepta() {
        key.consume();
        Exception e = assertThrows(Exception.class, () -> acceptAsync(5000).get(10, TimeUnit.SECONDS));
        assertTrue(e.getCause() instanceof SocketTimeoutException);
    }
}
