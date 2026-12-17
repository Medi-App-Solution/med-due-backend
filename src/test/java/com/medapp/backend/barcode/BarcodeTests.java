package com.medapp.backend.barcode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BarcodeTests {

    private static final String GS = "\u001D";
    private static final int YEAR = 2026;
    private static final String GTIN = "07680123456781";
    private static final Barcode FULL = new Barcode(GTIN, LocalDate.of(2027, 3, 31), "ABC-1", "SN42");

    @ParameterizedTest
    @ValueSource(strings = {"", "]d2", "]C1", "]Q3", "]e0", "]J1", GS, "]d2" + GS})
    void readsGs1DataWithAnyPrefix(String prefix) {
        assertThat(parse(prefix + "01" + GTIN + "17270331" + "10ABC-1" + GS + "21SN42"))
                .isEqualTo(FULL);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "01" + GTIN + "21SN42" + GS + "10ABC-1" + GS + "17270331",
                "01" + GTIN + GS + "17270331" + GS + "10ABC-1" + GS + "21SN42" + GS,
                "01" + GTIN + "17270331" + "10ABC-1" + GS + "21SN42\r\n",
                "(01)" + GTIN + "(17)270331(10)ABC-1(21)SN42",
                "(01) " + GTIN + " (17) 270331 (10) ABC-1 (21) SN42",
                "]d2(01)" + GTIN + "(21)SN42(10)ABC-1(17)270331",
            })
    void readsElementsInAnyOrderAndNotation(String scanned) {
        assertThat(parse(scanned)).isEqualTo(FULL);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "00123456789012345675",
                "11250101",
                "15270101",
                "2001",
                "3103001750",
                "4147680123456781",
                "240REF17991231" + GS,
                "7003270101" + "1200" + GS,
                "71012345678" + GS,
                "91internal10XYZ" + GS,
            })
    void skipsOtherElements(String other) {
        assertThat(parse(other + "01" + GTIN + other + "17270331" + other + "10ABC-1" + GS + other + "21SN42"))
                .isEqualTo(FULL);
    }

    @Test
    void readsExpiryDateWithoutGtin() {
        assertThat(parse("]d217270331")).isEqualTo(new Barcode(null, LocalDate.of(2027, 3, 31), null, null));
    }

    @ParameterizedTest
    @CsvSource({
        "96385074, 00000096385074",
        "036000291452, 00036000291452",
        "7680123456781, 07680123456781",
        "17680123456788, 17680123456788",
        "]E07680123456781, 07680123456781",
        "]E496385074, 00000096385074",
    })
    void readsPlainGtinWithoutDate(String scanned, String gtin) {
        assertThat(parse(scanned)).isEqualTo(new Barcode(gtin, null, null, null));
    }

    @ParameterizedTest
    @CsvSource({
        "270331, 2027-03-31",
        "270200, 2027-02-28",
        "280200, 2028-02-29",
        "280229, 2028-02-29",
        "271200, 2027-12-31",
        "760101, 2076-01-01",
        "770101, 1977-01-01",
    })
    void readsExpiryDate(String yymmdd, LocalDate expected) {
        assertThat(parse("01" + GTIN + "17" + yymmdd).disposalDate()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "76, 2026, 2076",
        "77, 2026, 1977",
        "0, 2026, 2000",
        "99, 2049, 2099",
        "0, 2050, 2100",
        "1, 2050, 2001",
        "49, 2099, 2149",
        "50, 2099, 2050",
    })
    void choosesCenturyByGs1Rule(int twoDigitYear, int currentYear, int expected) {
        assertThat(Barcode.fullYear(twoDigitYear, currentYear)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"270230", "270229", "271301", "270001", "270332", "27033A", "٢٧٠٣٣١"})
    void rejectsInvalidExpiryDate(String yymmdd) {
        assertInvalid("01" + GTIN + "17" + yymmdd, "Barcode contains an invalid expiry date");
    }

    @ParameterizedTest
    @ValueSource(strings = {"96385075", "036000291453", "7680123456782", "17680123456789", "0107680123456782"})
    void rejectsWrongCheckDigit(String scanned) {
        assertInvalid(scanned, "GTIN check digit is wrong");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "hello",
                "0",
                "01",
                "(",
                "()",
                "(01)",
                "(01)(17)270331",
                "(01)07680123456781(10)",
                "(01)07680123456781(17)2703",
                "0107680123456781172703",
                "0107680123456781" + GS + GS + "17270331",
                "0107680123456781" + "1",
                "0107680123456781" + "10" + GS + "17270331",
                "\u0000",
                "\uD800",
                "💊",
                "'; DROP TABLE medications; --",
            })
    void rejectsMalformedData(String scanned) {
        assertInvalid(scanned, "Barcode is neither a valid EAN/UPC/GTIN number nor valid GS1 data");
    }

    @Test
    void rejectsUnusableOrContradictingData() {
        assertInvalid("01ABCDEFGHIJKLMN", "GTIN must contain only digits");
        assertInvalid("40063813339", "Barcode contains neither a GTIN nor an expiry date");
        assertInvalid("]d2", "Barcode contains neither a GTIN nor an expiry date");
        assertInvalid("01" + GTIN + "17270331" + "17280331", "Barcode contains conflicting values for AI 17");
    }

    @ParameterizedTest
    @ValueSource(strings = {"123456789012345678901", "AB C", "Ä", "A\u0000"})
    void rejectsInvalidBatchAndSerial(String value) {
        for (String ai : new String[] {"10", "21"}) {
            assertThatThrownBy(() -> parse("01" + GTIN + ai + value))
                    .isInstanceOf(InvalidBarcodeException.class)
                    .hasMessageStartingWith("Batch and serial number");
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://id.gs1.org/01/" + GTIN + "/10/ABC-1/21/SN42?17=270331",
                "]Q1https://id.gs1.org/01/" + GTIN + "/10/ABC-1/21/SN42?17=270331",
                "HTTPS://ID.GS1.ORG/01/" + GTIN + "/10/ABC-1/21/SN42?17=270331",
                "http://brand.example.ch:8080/de/med/01/" + GTIN + "/10/ABC-1/21/SN42/?17=270331#info",
                "https://example.ch/01/" + GTIN + "/22/2A/10/ABC-1/21/SN42?linkType=gs1:epil&3103=000195&17=270331",
                "https://example.ch/01/" + GTIN + "/10/ABC%2D1/21/SN42?utm;17=270331",
                "https://example.ch/01/" + GTIN + "/21/SN42?10=ABC-1&17=270331",
                "https://example.ch/01/7680123456781/10/ABC-1/21/SN42?7003=2703311200",
            })
    void readsGs1DigitalLink(String scanned) {
        assertThat(parse(scanned)).isEqualTo(FULL);
    }

    @Test
    void readsDigitalLinkExamplesOfTheStandard() {
        assertThat(parse("https://id.gs1.org/01/09520123456788/10/ABC1/21/12345?17=180426"))
                .isEqualTo(new Barcode("09520123456788", LocalDate.of(2018, 4, 26), "ABC1", "12345"));
        assertThat(parse("https://example.com/01/09520123456788?3103=000195&3922=0299&17=201225"))
                .isEqualTo(new Barcode("09520123456788", LocalDate.of(2020, 12, 25), null, null));
        assertThat(parse("https://brand.example.com/some-extra/pathinfo/01/09520123456788"))
                .isEqualTo(new Barcode("09520123456788", null, null, null));
    }

    @Test
    void decodesSpecialCharactersInDigitalLink() {
        assertThat(parse("https://example.ch/01/" + GTIN + "/10/A%2FB+C%2B/21/01?17=270300"))
                .isEqualTo(new Barcode(GTIN, LocalDate.of(2027, 3, 31), "A/B+C+", "01"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://www.swissmedicinfo.ch/ViewMonographie",
                "https://swissmedicinfo-pro.ch/?Lang=DE&17=270331",
                "https://example.ch",
                "https://example.ch/01/",
                "https://example.ch/01/hello",
                "https://example.ch/?url=/01/" + GTIN,
                "https://example.ch/00/195201234567891232",
            })
    void explainsLinkWithoutMedicineData(String scanned) {
        assertInvalid(
                scanned, "This QR code is only a web link without medicine data. Scan the other code on the package");
    }

    @Test
    void rejectsInvalidDataInDigitalLink() {
        String link = "https://example.ch/01/" + GTIN;
        assertInvalid("https://example.ch/01/07680123456782", "GTIN check digit is wrong");
        assertInvalid(link + "?17=271345", "Barcode contains an invalid expiry date");
        assertInvalid(link + "?17=", "Barcode contains an invalid expiry date");
        assertInvalid(link + "?17=270331&17=280331", "Barcode contains conflicting values for AI 17");
        assertInvalid(link + "/10/%ZZ", "Barcode is neither a valid EAN/UPC/GTIN number nor valid GS1 data");
        assertThatThrownBy(() -> parse(link + "/10/%00")).isInstanceOf(InvalidBarcodeException.class);
        assertThatThrownBy(() -> parse(link + "/10/%FF")).isInstanceOf(InvalidBarcodeException.class);
    }

    @Test
    void readsExpiryDateWithTime() {
        LocalDate expected = LocalDate.of(2027, 3, 31);
        assertThat(parse("01" + GTIN + "7003" + "2703311430").disposalDate()).isEqualTo(expected);
        assertThat(parse("(01)" + GTIN + "(7003)2703311430(10)ABC-1").disposalDate())
                .isEqualTo(expected);
        assertThat(parse("01" + GTIN + "7003" + "2801011430" + GS + "17270331").disposalDate())
                .isEqualTo(expected);
        assertInvalid("01" + GTIN + "7003" + "270331", "Barcode contains an invalid expiry date");
        assertInvalid("01" + GTIN + "7003" + "2713311430", "Barcode contains an invalid expiry date");
    }

    @Test
    void randomInputIsParsedOrRejected() {
        String[] parts = {
            "https://a.ch",
            "/",
            "?",
            "=",
            "&",
            "%2",
            "#",
            "7003",
            GS,
            "01",
            "17",
            "10",
            "21",
            "(",
            ")",
            "]",
            "d2",
            "0",
            "9",
            "A",
            " ",
            "\u0000",
            "\uD83D",
            GTIN
        };
        Random random = new Random(3);
        for (int i = 0; i < 50_000; i++) {
            StringBuilder scanned = new StringBuilder();
            for (int length = random.nextInt(16); length >= 0; length--) {
                scanned.append(parts[random.nextInt(parts.length)]);
            }
            try {
                Barcode barcode = parse(scanned.toString());
                assertThat(barcode.gtin() != null || barcode.disposalDate() != null)
                        .isTrue();
            } catch (InvalidBarcodeException ex) {
                assertThat(ex.getMessage()).isNotBlank();
            }
        }
    }

    private static Barcode parse(String scanned) {
        return Barcode.parse(scanned, YEAR);
    }

    private static void assertInvalid(String scanned, String message) {
        assertThatThrownBy(() -> parse(scanned))
                .isInstanceOf(InvalidBarcodeException.class)
                .hasMessage(message);
    }
}
