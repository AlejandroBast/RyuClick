package com.ryuclick.protocol.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ryuclick.protocol.validation.IncompatibleVersionException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class PairingTest {

    /** Reloj que se puede adelantar a mano. */
    private static final class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void laClaveCaducaTrasSuDuracion() {
        ManualClock clock = new ManualClock();
        PairingKey key = PairingKey.generate(Duration.ofSeconds(60), new SecureRandom(), clock);

        assertTrue(key.isUsable());
        clock.advance(Duration.ofSeconds(59));
        assertTrue(key.isUsable());
        clock.advance(Duration.ofSeconds(1));
        assertFalse(key.isUsable());
        assertNull(key.bytesIfUsable());
    }

    @Test
    void consumirInvalidaLaClave() {
        PairingKey key = PairingKey.generate(Duration.ofMinutes(1));
        assertEquals(PairingKey.LENGTH, key.bytesIfUsable().length);

        key.consume();

        assertFalse(key.isUsable());
        assertNull(key.bytesIfUsable());
    }

    @Test
    void dosClavesSonDistintas() {
        byte[] a = PairingKey.generate(Duration.ofMinutes(1)).bytesIfUsable();
        byte[] b = PairingKey.generate(Duration.ofMinutes(1)).bytesIfUsable();
        assertFalse(java.util.Arrays.equals(a, b));
    }

    @Test
    void laClaveNoApareceEnToString() {
        byte[] bytes = PairingKey.generate(Duration.ofMinutes(1)).bytesIfUsable();
        PairingInfo info = new PairingInfo("192.168.1.20", 47820, 0xABCD, bytes);
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        assertFalse(info.toString().contains(encoded));
        assertTrue(info.toUri().contains(encoded));
    }

    @Test
    void elUriDelQrSeLeeIgual() throws Exception {
        byte[] bytes = PairingKey.generate(Duration.ofMinutes(1)).bytesIfUsable();
        PairingInfo info = new PairingInfo("192.168.1.20", 47820, 0xF00DCAFE, bytes);

        PairingInfo parsed = PairingInfo.parse(info.toUri());

        assertEquals(info, parsed);
        assertEquals(0xF00DCAFE, parsed.sessionId());
        assertTrue(info.toUri().startsWith("ryuclick://pair?v=1&h=192.168.1.20&p=47820&s=f00dcafe&k="));
    }

    @Test
    void rechazaQrQueNoEsDeRyuClick() {
        assertThrows(IllegalArgumentException.class, () -> PairingInfo.parse("https://example.com"));
        assertThrows(IllegalArgumentException.class, () -> PairingInfo.parse("texto cualquiera"));
        assertThrows(IllegalArgumentException.class, () -> PairingInfo.parse("ryuclick://pair?v=1&h=1.2.3.4"));
    }

    @Test
    void rechazaQrDeOtraVersion() {
        String uri = "ryuclick://pair?v=9&h=1.2.3.4&p=47820&s=1&k="
                + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[PairingKey.LENGTH]);
        assertThrows(IncompatibleVersionException.class, () -> PairingInfo.parse(uri));
    }

    @Test
    void rechazaPuertoOClaveInvalidos() {
        byte[] key = new byte[PairingKey.LENGTH];
        assertThrows(IllegalArgumentException.class, () -> new PairingInfo("h", 0, 1, key));
        assertThrows(IllegalArgumentException.class, () -> new PairingInfo("h", 70000, 1, key));
        assertThrows(IllegalArgumentException.class, () -> new PairingInfo("h", 1, 1, new byte[8]));
    }
}
