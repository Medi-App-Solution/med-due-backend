package com.medapp.backend.barcode;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Content of a scanned EAN/UPC/GTIN number, GS1 element string or GS1 Digital Link. At least {@code gtin} or
 * {@code disposalDate} is set.
 *
 * @param gtin GTIN padded to 14 digits, as in GS1 element strings
 */
record Barcode(String gtin, LocalDate disposalDate, String batch, String serial) {

    /** FNC1 is transmitted as ASCII 29 (group separator). */
    private static final char GS = '\u001D';

    private static final String AI_GTIN = "01";
    private static final String AI_BATCH = "10";
    private static final String AI_EXPIRY = "17";
    private static final String AI_SERIAL = "21";

    /** Expiry date and time (YYMMDDHHMM), used for medicines with a short life. */
    private static final String AI_EXPIRY_TIME = "7003";

    private static final Set<String> USED_AIS = Set.of(AI_GTIN, AI_BATCH, AI_EXPIRY, AI_SERIAL, AI_EXPIRY_TIME);

    /**
     * Element lengths including the application identifier (AI), by the first two AI digits. GS1 General Specifications,
     * "Element strings with predefined length"; the list is final. All other elements end at a separator.
     */
    private static final Map<String, Integer> PREDEFINED_LENGTHS = Map.ofEntries(
            Map.entry("00", 20),
            Map.entry("01", 16),
            Map.entry("02", 16),
            Map.entry("03", 16),
            Map.entry("04", 18),
            Map.entry("11", 8),
            Map.entry("12", 8),
            Map.entry("13", 8),
            Map.entry("14", 8),
            Map.entry("15", 8),
            Map.entry("16", 8),
            Map.entry("17", 8),
            Map.entry("18", 8),
            Map.entry("19", 8),
            Map.entry("20", 4),
            Map.entry("31", 10),
            Map.entry("32", 10),
            Map.entry("33", 10),
            Map.entry("34", 10),
            Map.entry("35", 10),
            Map.entry("36", 10),
            Map.entry("41", 16));

    private static final Pattern SYMBOLOGY_ID = Pattern.compile("^][A-Za-z][0-9A-Za-z]");
    private static final Set<String> GS1_SYMBOLOGY_IDS = Set.of("]C1", "]e0", "]d2", "]Q3", "]J1");
    private static final Pattern PLAIN_GTIN = Pattern.compile("\\d{8}|\\d{12,14}");
    private static final Pattern LINK = Pattern.compile("^https?://[^/?#]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern BRACKETED_AI = Pattern.compile("\\((\\d{2,4})\\)");

    /** Up to 20 characters of the GS1 character set 82. */
    private static final Pattern BATCH_OR_SERIAL = Pattern.compile("[!\"%-?A-Z_a-z]{1,20}");

    static Barcode parse(String scanned, int currentYear) {
        String data = scanned.stripTrailing();
        boolean gs1 = false;
        if (SYMBOLOGY_ID.matcher(data).lookingAt()) {
            gs1 = GS1_SYMBOLOGY_IDS.contains(data.substring(0, 3));
            data = data.substring(3);
        }
        if (!gs1 && PLAIN_GTIN.matcher(data).matches()) {
            return new Barcode(toGtin14(data), null, null, null);
        }
        Matcher link = LINK.matcher(data);
        if (link.lookingAt()) {
            return fromElements(readLink(data.substring(link.end())), currentYear);
        }
        if (data.startsWith("(")) {
            data = BRACKETED_AI.matcher(data.replace(" ", "")).replaceAll(GS + "$1");
        }
        return fromElements(readElements(data), currentYear);
    }

    private static Barcode fromElements(Map<String, String> elements, int currentYear) {
        String gtin = elements.get(AI_GTIN);
        String expiry =
                elements.containsKey(AI_EXPIRY) ? elements.get(AI_EXPIRY) : expiryDay(elements.get(AI_EXPIRY_TIME));
        if (gtin == null && expiry == null) {
            throw new InvalidBarcodeException("Barcode contains neither a GTIN nor an expiry date");
        }
        return new Barcode(
                gtin == null ? null : toGtin14(gtin),
                expiry == null ? null : toDate(expiry, currentYear),
                batchOrSerial(elements.get(AI_BATCH)),
                batchOrSerial(elements.get(AI_SERIAL)));
    }

    private static Map<String, String> readElements(String data) {
        Map<String, String> elements = new HashMap<>();
        int start = skipSeparator(data, 0);
        while (start < data.length()) {
            String ai = data.substring(start, Math.min(start + 2, data.length()));
            int end = elementEnd(data, start, ai);
            if (!ai.matches("\\d{2}") || end > data.length() || end <= start + 2) {
                throw malformed();
            }
            String value = data.substring(start + 2, end);
            if (value.indexOf(GS) >= 0) {
                throw malformed();
            }
            if (data.startsWith(AI_EXPIRY_TIME, start)) {
                put(elements, AI_EXPIRY_TIME, data.substring(start + AI_EXPIRY_TIME.length(), end));
            } else {
                put(elements, ai, value);
            }
            start = skipSeparator(data, end);
        }
        return elements;
    }

    private static void put(Map<String, String> elements, String ai, String value) {
        if (!USED_AIS.contains(ai)) {
            return;
        }
        String previous = elements.putIfAbsent(ai, value);
        if (previous != null && !previous.equals(value)) {
            throw new InvalidBarcodeException("Barcode contains conflicting values for AI " + ai);
        }
    }

    /**
     * Reads a GS1 Digital Link, for example {@code https://id.gs1.org/01/07680551380016/10/ABC?17=270331}. Any domain
     * and any path before {@code /01/} are allowed. The link is only read, never opened.
     *
     * @param link everything after the domain
     */
    private static Map<String, String> readLink(String link) {
        String[] pathAndQuery = link.split("#", 2)[0].split("\\?", 2);
        String[] path = pathAndQuery[0].split("/");
        Map<String, String> elements = new HashMap<>();
        for (int i = gtinPosition(path); i + 1 < path.length; i += 2) {
            put(elements, path[i], decode(path[i + 1]));
        }
        if (pathAndQuery.length > 1) {
            for (String parameter : pathAndQuery[1].split("[&;]")) {
                String[] keyAndValue = parameter.split("=", 2);
                if (keyAndValue.length > 1) {
                    put(elements, keyAndValue[0], decode(keyAndValue[1]));
                }
            }
        }
        return elements;
    }

    private static int gtinPosition(String[] path) {
        for (int i = 0; i + 1 < path.length; i++) {
            if (AI_GTIN.equals(path[i]) && PLAIN_GTIN.matcher(path[i + 1]).matches()) {
                return i;
            }
        }
        throw new InvalidBarcodeException(
                "This QR code is only a web link without medicine data. Scan the other code on the package");
    }

    private static String decode(String value) {
        try {
            // URLDecoder would turn a plus sign into a space.
            return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException _) {
            throw malformed();
        }
    }

    /** Cuts the time off. */
    private static String expiryDay(String expiryTime) {
        if (expiryTime == null) {
            return null;
        }
        if (!expiryTime.matches("\\d{10}")) {
            throw invalidDate();
        }
        return expiryTime.substring(0, 6);
    }

    private static int elementEnd(String data, int start, String ai) {
        Integer length = PREDEFINED_LENGTHS.get(ai);
        if (length != null) {
            return start + length;
        }
        int separator = data.indexOf(GS, start);
        return separator < 0 ? data.length() : separator;
    }

    private static int skipSeparator(String data, int position) {
        return position < data.length() && data.charAt(position) == GS ? position + 1 : position;
    }

    private static String toGtin14(String digits) {
        if (!digits.matches("\\d{8,14}")) {
            throw new InvalidBarcodeException("GTIN must contain only digits");
        }
        String gtin = "0".repeat(14 - digits.length()) + digits;
        int sum = 0;
        for (int i = 0; i < gtin.length(); i++) {
            sum += (gtin.charAt(i) - '0') * (i % 2 == 0 ? 3 : 1);
        }
        if (sum % 10 != 0) {
            throw new InvalidBarcodeException("GTIN check digit is wrong");
        }
        return gtin;
    }

    /** Day 00 means the last day of the month. */
    private static LocalDate toDate(String yymmdd, int currentYear) {
        if (!yymmdd.matches("\\d{6}")) {
            throw invalidDate();
        }
        int day = Integer.parseInt(yymmdd.substring(4));
        try {
            YearMonth month = YearMonth.of(
                    fullYear(Integer.parseInt(yymmdd.substring(0, 2)), currentYear),
                    Integer.parseInt(yymmdd.substring(2, 4)));
            return day == 0 ? month.atEndOfMonth() : month.atDay(day);
        } catch (DateTimeException ex) {
            throw invalidDate();
        }
    }

    /** GS1 century rule: the year is between 49 years in the past and 50 years in the future. */
    static int fullYear(int twoDigitYear, int currentYear) {
        int year = currentYear - currentYear % 100 + twoDigitYear;
        if (year - currentYear >= 51) {
            return year - 100;
        }
        return year - currentYear <= -50 ? year + 100 : year;
    }

    private static String batchOrSerial(String value) {
        if (value != null && !BATCH_OR_SERIAL.matcher(value).matches()) {
            throw new InvalidBarcodeException(
                    "Batch and serial number must have at most 20 GS1 characters; a group separator may be missing");
        }
        return value;
    }

    private static InvalidBarcodeException malformed() {
        return new InvalidBarcodeException("Barcode is neither a valid EAN/UPC/GTIN number nor valid GS1 data");
    }

    private static InvalidBarcodeException invalidDate() {
        return new InvalidBarcodeException("Barcode contains an invalid expiry date");
    }
}
