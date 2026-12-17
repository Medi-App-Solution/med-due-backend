package com.medapp.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Uses a local fake of the Swissmedic download. */
@SpringBootTest
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class CatalogImportJobTests {

    private static final String DAFALGAN = "7680551380016";
    private static final String DAFALGAN_14 = "0" + DAFALGAN;
    private static final String ETAG = "\"v1\"";

    @Autowired
    private MedicationCatalog catalog;

    @Autowired
    private JdbcTemplate jdbc;

    private HttpServer server;
    private CatalogImportJob job;
    private int status = 200;
    private byte[] body;
    private int downloads;

    @BeforeEach
    void setUp() throws IOException {
        cleanDatabase();
        body = zip(files("Dafalgan Direct 500 mg, Schmelztabletten"));
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/OGD.zip", exchange -> {
            boolean known = ETAG.equals(exchange.getRequestHeaders().getFirst("If-None-Match"));
            exchange.getResponseHeaders().set("ETag", ETAG);
            if (known) {
                exchange.sendResponseHeaders(304, -1);
            } else {
                downloads++;
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        job = job(true);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        cleanDatabase();
    }

    // All test classes share one H2 database.
    private void cleanDatabase() {
        jdbc.update("DELETE FROM medication_user");
        jdbc.update("DELETE FROM medications");
    }

    @ParameterizedTest
    @CsvSource({
        // Published GTINs
        "55138, 1, 7680551380016",
        "47504, 3, 7680475040034",
        "51321, 14, 7680513210146",
        "68410, 1, 7680684100017",
        // Leading zeros, and a check digit of 0
        "277, 2, 7680002770021",
        "10029, 7, 7680100290070",
    })
    void buildsTheGtin(String authorisationNumber, String packCode, String gtin) {
        assertThat(SwissmedicArchive.gtin(authorisationNumber, packCode)).isEqualTo(gtin);
    }

    @Test
    void numbersThatDoNotFitHaveNoGtin() {
        assertThat(SwissmedicArchive.gtin("100000", "1")).isNull();
        assertThat(SwissmedicArchive.gtin("55138", "1000")).isNull();
        assertThat(SwissmedicArchive.gtin("55138", null)).isNull();
        assertThat(SwissmedicArchive.gtin("5513X", "1")).isNull();
    }

    @Test
    void importedMedicationIsFoundByItsGtin() {
        job.run();

        assertThat(catalog.findNameByGtin(DAFALGAN_14)).contains("Dafalgan Direct 500 mg, Schmelztabletten");
        assertThat(jdbc.queryForList("SELECT name, manufacturer FROM medications ORDER BY gtin"))
                .extracting(row -> row.get("NAME") + " / " + row.get("MANUFACTURER"))
                .containsExactly(
                        // Line breaks and entities in the source become plain text.
                        "Herz & Nerven, Tropfen / null", "Dafalgan Direct 500 mg, Schmelztabletten / UPSA AG");
    }

    @Test
    void unchangedArchiveIsNotDownloadedAgain() {
        job.run();
        job.run();

        assertThat(downloads).isEqualTo(1);
    }

    @Test
    void newDataUpdatesNamesAndKeepsEverythingElse() throws IOException {
        jdbc.update("INSERT INTO medications (gtin, name) VALUES ('4006381333931', 'No longer sold')");
        jdbc.update("INSERT INTO medications (name) VALUES ('Entered by a user')");
        job.run();
        long id = jdbc.queryForObject("SELECT id FROM medications WHERE gtin = ?", Long.class, DAFALGAN);

        body = zip(files("Dafalgan Direct neu"));
        job(true).run();

        assertThat(catalog.findNameByGtin(DAFALGAN_14)).contains("Dafalgan Direct neu");
        assertThat(jdbc.queryForObject("SELECT id FROM medications WHERE gtin = ?", Long.class, DAFALGAN))
                .isEqualTo(id);
        assertThat(jdbc.queryForList("SELECT name FROM medications", String.class))
                .containsExactlyInAnyOrder(
                        "No longer sold", "Entered by a user", "Herz & Nerven, Tropfen", "Dafalgan Direct neu");
    }

    @Test
    void storingTheSameDataTwiceWritesNothing() {
        List<CatalogMedication> medications = List.of(new CatalogMedication(DAFALGAN, "Dafalgan", null));

        assertThat(catalog.store(medications)).isEqualTo(1);
        assertThat(catalog.store(medications)).isZero();
    }

    @Test
    void failedImportKeepsTheCatalogAndIsRetried(CapturedOutput output) throws IOException {
        byte[] valid = body;
        status = 503;
        job.run();
        status = 200;
        body = "<html>maintenance</html>".getBytes(StandardCharsets.UTF_8);
        job.run();
        body = zip(Map.of("OGD-Packungen.XML", "<a><PACKUNG>"));
        job.run();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM medications", Long.class))
                .isZero();
        assertThat(output.getOut().split("Medication catalog import failed", -1))
                .hasSize(4);

        body = valid;
        job.run();

        assertThat(catalog.findNameByGtin(DAFALGAN_14)).isPresent();
    }

    @Test
    void archiveWithoutPacksOrWithExternalEntitiesIsRejected() throws IOException {
        byte[] empty = zip(Map.of("other.txt", "x"));
        assertThatThrownBy(() -> SwissmedicArchive.read(new ByteArrayInputStream(empty)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("no packs");

        Map<String, String> files = files("&secret;");
        files.computeIfPresent(
                "OGD-Sequenzen.XML",
                (name, xml) -> "<!DOCTYPE a [<!ENTITY secret SYSTEM \"file:///etc/hostname\">]>" + xml);
        byte[] hostile = zip(files);
        assertThatThrownBy(() -> SwissmedicArchive.read(new ByteArrayInputStream(hostile)))
                .isInstanceOf(IOException.class);
    }

    @Test
    void disabledImportDownloadsNothing() {
        job(false).run();

        assertThat(downloads).isZero();
    }

    private CatalogImportJob job(boolean enabled) {
        URI url = URI.create("http://localhost:" + server.getAddress().getPort() + "/OGD.zip");
        return new CatalogImportJob(new CatalogProperties(enabled, url), catalog);
    }

    /** The third pack has an authorisation number that does not fit into a GTIN, the fourth one has no name. */
    private static Map<String, String> files(String name) {
        Map<String, String> files = new TreeMap<>();
        files.put(
                "OGD-Adressen.XML",
                "<a><ADRESSEN><PARTNER_NR>7</PARTNER_NR><FIRMENNAME>UPSA AG</FIRMENNAME></ADRESSEN></a>");
        files.put("OGD-Deklarationen.XML", "not read, so it may even be invalid");
        files.put(
                "OGD-Packungen.XML",
                "<a>" + pack(55138, 1) + pack(10029, 4) + pack(100000, 1) + pack(20000, 1) + "</a>");
        files.put("OGD-Praeparate.XML", """
                <a><PRAEPARAT><ZULASSUNGSNUMMER>55138</ZULASSUNGSNUMMER>
                <ZULASSUNGSINHABERIN>7</ZULASSUNGSINHABERIN><ATC_CODE/></PRAEPARAT></a>""");
        files.put(
                "OGD-Sequenzen.XML",
                "<a>" + strength(55138, name) + strength(10029, "Herz &amp;&#xD;&#xA; Nerven, Tropfen ")
                        + strength(100000, "Too long") + "</a>");
        return files;
    }

    private static String pack(int authorisation, int code) {
        return "<PACKUNG><ZULASSUNGSNUMMER>" + authorisation
                + "</ZULASSUNGSNUMMER><SEQUENZNUMMER>1</SEQUENZNUMMER><PACKUNGSCODE>" + code
                + "</PACKUNGSCODE></PACKUNG>";
    }

    private static String strength(int authorisation, String name) {
        return "<SEQUENZ><ZULASSUNGSNUMMER>" + authorisation
                + "</ZULASSUNGSNUMMER><SEQUENZNUMMER>1</SEQUENZNUMMER><SEQUENZNAME>" + name
                + "</SEQUENZNAME></SEQUENZ>";
    }

    private static byte[] zip(Map<String, String> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
        return bytes.toByteArray();
    }
}
