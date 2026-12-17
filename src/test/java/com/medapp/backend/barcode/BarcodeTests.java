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
        assertInvalid("01" + GTIN + "17" + yymmdd, "Barcode contains an invalid expiry date (AI 17)");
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
                "https://example.com/01/07680123456781",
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

    @Test
    void randomInputIsParsedOrRejected() {
        String[] parts = {GS, "01", "17", "10", "21", "(", ")", "]", "d2", "0", "9", "A", " ", "\u0000", "\uD83D", GTIN
        };
        Random random = new Random(3);
        for (int i = 0; i < 50_000; i++) {
            StringBuilder scanned = new StringBuilder();
            for (int length = random.nextInt(12); length >= 0; length--) {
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
