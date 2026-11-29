package com.ryuclick.protocol.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdateModuleTest {

    private static final AppVersion CURRENT = AppVersion.parse("0.1.0");
    private static final String PAGE = UpdateChecker.TRUSTED_PAGE_PREFIX + "releases/tag/v0.2.0";

    private HttpServer server;
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> userAgent = new AtomicReference<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/latest", exchange -> {
            requests.incrementAndGet();
            userAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            byte[] bytes = body.get() == null ? new byte[0] : body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private UpdateChecker checker() {
        return new UpdateChecker("http://127.0.0.1:" + server.getAddress().getPort() + "/latest",
                "RyuClick-Test", CURRENT);
    }

    private static String release(String tag, String url) {
        return "{\"url\":\"https://api.github.com/x\",\"html_url\":\"" + url + "\",\"tag_name\":\"" + tag
                + "\",\"name\":\"RyuClick " + tag + " \\u00b7 mejoras\",\"draft\":false,\"prerelease\":false,"
                + "\"assets\":[{\"name\":\"a.apk\",\"browser_download_url\":\"https://evil.example/a.apk\"}]}";
    }

    // ---- Versiones ----

    @Test
    void comparaVersionesSemanticas() {
        assertTrue(AppVersion.parse("v0.2.0").isNewerThan(CURRENT));
        assertTrue(AppVersion.parse("0.1.1").isNewerThan(CURRENT));
        assertTrue(AppVersion.parse("1.0").isNewerThan(AppVersion.parse("0.99.99")));
        assertTrue(AppVersion.parse("0.10.0").isNewerThan(AppVersion.parse("0.9.0")), "no es orden alfabético");
        assertFalse(AppVersion.parse("v0.1.0").isNewerThan(CURRENT));
        assertFalse(AppVersion.parse("0.0.9").isNewerThan(CURRENT));
        assertEquals(AppVersion.parse("0.2.0-beta"), AppVersion.parse("0.2.0"));
        assertThrows(IllegalArgumentException.class, () -> AppVersion.parse("latest"));
        assertThrows(IllegalArgumentException.class, () -> AppVersion.parse(null));
    }

    // ---- Consulta a GitHub ----

    @Test
    void detectaUnaReleaseNueva() throws IOException {
        body.set(release("v0.2.0", PAGE));

        Optional<ReleaseInfo> found = checker().newerThan(CURRENT);

        assertTrue(found.isPresent());
        assertEquals("0.2.0", found.get().version().toString());
        assertEquals(PAGE, found.get().pageUrl());
        assertEquals("RyuClick v0.2.0 · mejoras", found.get().title());
        assertEquals("RyuClick-Test/0.1.0", userAgent.get(), "sin datos personales en la petición");
    }

    @Test
    void laMismaVersionNoEsActualizacion() throws IOException {
        body.set(release("v0.1.0", UpdateChecker.TRUSTED_PAGE_PREFIX + "releases/tag/v0.1.0"));
        assertTrue(checker().newerThan(CURRENT).isEmpty());
    }

    @Test
    void sinReleasesPublicadasNoHayActualizacion() throws IOException {
        status.set(404);
        body.set("{\"message\":\"Not Found\"}");
        assertTrue(checker().latestRelease().isEmpty());
    }

    @Test
    void rechazaEnlacesFueraDelRepositorioOficial() {
        body.set(release("v9.9.9", "https://evil.example/RyuClick/releases"));
        assertThrows(IOException.class, () -> checker().latestRelease());

        body.set(release("v9.9.9", "https://github.com/OtroUsuario/RyuClick/releases/tag/v9.9.9"));
        assertThrows(IOException.class, () -> checker().latestRelease());
    }

    @Test
    void etiquetasQueNoSonVersionSeRechazan() {
        body.set(release("nightly", PAGE));
        assertThrows(IOException.class, () -> checker().latestRelease());
    }

    @Test
    void erroresDelServidorSonIOException() {
        status.set(503);
        body.set("caído");
        assertThrows(IOException.class, () -> checker().latestRelease());
    }

    @Test
    void sinRedLanzaIOException() {
        UpdateChecker offline = new UpdateChecker("http://127.0.0.1:1/latest", "RyuClick-Test", CURRENT);
        assertThrows(IOException.class, offline::latestRelease);
    }

    // ---- Calendario ----

    private static final class MemoryStore implements UpdateSchedule.Store {
        long last;
        String dismissed;

        @Override
        public long lastCheckMs() {
            return last;
        }

        @Override
        public void setLastCheckMs(long value) {
            last = value;
        }

        @Override
        public String dismissedVersion() {
            return dismissed;
        }

        @Override
        public void setDismissedVersion(String version) {
            dismissed = version;
        }
    }

    @Test
    void revisaComoMaximoUnaVezAlDia() {
        body.set(release("v0.2.0", PAGE));
        MemoryStore store = new MemoryStore();
        UpdateSchedule schedule = new UpdateSchedule(checker(), CURRENT, store);
        List<ReleaseInfo> shown = new ArrayList<>();
        long day = UpdateSchedule.CHECK_INTERVAL_MS;
        long t0 = 1_000_000_000L;

        assertTrue(schedule.checkIfDue(t0, shown::add), "primera vez: revisa");
        assertFalse(schedule.checkIfDue(t0 + UpdateSchedule.POLL_INTERVAL_MS, shown::add), "una hora después: no");
        assertFalse(schedule.checkIfDue(t0 + day - 1, shown::add));
        assertTrue(schedule.checkIfDue(t0 + day, shown::add), "a las 24 h: revisa otra vez");

        assertEquals(2, requests.get());
        assertEquals(2, shown.size());
    }

    @Test
    void masTardeNoVuelveAAvisarDeEsaVersionPeroSiDeLaSiguiente() {
        MemoryStore store = new MemoryStore();
        UpdateSchedule schedule = new UpdateSchedule(checker(), CURRENT, store);
        List<ReleaseInfo> shown = new ArrayList<>();
        long day = UpdateSchedule.CHECK_INTERVAL_MS;

        body.set(release("v0.2.0", PAGE));
        schedule.checkIfDue(day, shown::add);
        schedule.dismiss(shown.get(0));
        schedule.checkIfDue(2 * day, shown::add);
        assertEquals(1, shown.size(), "0.2.0 pospuesta");

        body.set(release("v0.3.0", UpdateChecker.TRUSTED_PAGE_PREFIX + "releases/tag/v0.3.0"));
        schedule.checkIfDue(3 * day, shown::add);
        assertEquals(2, shown.size());
        assertEquals("0.3.0", shown.get(1).version().toString());
    }

    @Test
    void trasUnFalloDeRedReintentaAntesDeUnDia() {
        MemoryStore store = new MemoryStore();
        UpdateSchedule schedule = new UpdateSchedule(
                new UpdateChecker("http://127.0.0.1:1/latest", "RyuClick-Test", CURRENT), CURRENT, store);
        long t0 = 5_000_000_000L;

        assertTrue(schedule.checkIfDue(t0, r -> { }));
        assertEquals(0, store.last, "un fallo no cuenta como revisión hecha");
        assertFalse(schedule.isDue(t0 + UpdateSchedule.POLL_INTERVAL_MS), "no insiste cada hora");
        assertTrue(schedule.isDue(t0 + UpdateSchedule.RETRY_AFTER_FAILURE_MS), "reintenta a las 3 h");
    }

    @Test
    void siElRelojRetrocedeVuelveARevisar() {
        MemoryStore store = new MemoryStore();
        store.last = 10_000_000_000L;
        UpdateSchedule schedule = new UpdateSchedule(checker(), CURRENT, store);
        assertTrue(schedule.isDue(store.last - 1000));
    }
}
