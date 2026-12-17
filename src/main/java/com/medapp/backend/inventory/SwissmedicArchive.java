package com.medapp.backend.inventory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Reads the packs of the Swissmedic open data archive ({@code OGD.zip}). The archive has no GTIN, but a Swiss GTIN is
 * the prefix 7680, the authorisation number, the pack code and a check digit. See docs/medication-catalog.md.
 */
final class SwissmedicArchive {

    private static final String GTIN_PREFIX = "7680";
    private static final int MAX_AUTHORISATION_NUMBER = 99_999;
    private static final int MAX_PACK_CODE = 999;

    private static final String AUTHORISATION = "ZULASSUNGSNUMMER";
    private static final String STRENGTH = "SEQUENZNUMMER";

    private final List<Map<String, String>> packs = new ArrayList<>();
    private final Map<String, String> names = new HashMap<>();
    private final Map<String, String> holders = new HashMap<>();
    private final Map<String, String> companies = new HashMap<>();

    private SwissmedicArchive() {}

    static List<CatalogMedication> read(InputStream archive) throws IOException {
        SwissmedicArchive content = new SwissmedicArchive();
        try (ZipInputStream zip = new ZipInputStream(archive)) {
            ZipEntry entry = zip.getNextEntry();
            while (entry != null) {
                content.readFile(entry.getName(), zip);
                entry = zip.getNextEntry();
            }
        } catch (XMLStreamException ex) {
            throw new IOException("Swissmedic archive contains invalid XML", ex);
        }
        List<CatalogMedication> medications = content.medications();
        if (medications.isEmpty()) {
            throw new IOException("Swissmedic archive contains no packs; the format may have changed");
        }
        return medications;
    }

    private void readFile(String file, InputStream in) throws IOException, XMLStreamException {
        switch (file) {
            case "OGD-Packungen.XML" -> forEach(in, "PACKUNG", packs::add);
            case "OGD-Sequenzen.XML" ->
                forEach(in, "SEQUENZ", strength -> names.put(strengthKey(strength), strength.get("SEQUENZNAME")));
            case "OGD-Praeparate.XML" ->
                forEach(
                        in,
                        "PRAEPARAT",
                        product -> holders.put(product.get(AUTHORISATION), product.get("ZULASSUNGSINHABERIN")));
            case "OGD-Adressen.XML" ->
                forEach(in, "ADRESSEN", company -> companies.put(company.get("PARTNER_NR"), company.get("FIRMENNAME")));
            default -> {
                // The other files, for example the ingredients, are not used.
            }
        }
    }

    private List<CatalogMedication> medications() {
        List<CatalogMedication> medications = new ArrayList<>();
        for (Map<String, String> pack : packs) {
            String gtin = gtin(pack.get(AUTHORISATION), pack.get("PACKUNGSCODE"));
            String name = names.get(strengthKey(pack));
            if (gtin != null && name != null) {
                medications.add(new CatalogMedication(gtin, name, companies.get(holders.get(pack.get(AUTHORISATION)))));
            }
        }
        return medications;
    }

    private static String strengthKey(Map<String, String> row) {
        return row.get(AUTHORISATION) + "/" + row.get(STRENGTH);
    }

    /** Returns null if the numbers do not fit into a Swiss GTIN. */
    static String gtin(String authorisationNumber, String packCode) {
        if (!isNumberUpTo(authorisationNumber, MAX_AUTHORISATION_NUMBER) || !isNumberUpTo(packCode, MAX_PACK_CODE)) {
            return null;
        }
        String digits =
                GTIN_PREFIX + "%05d%03d".formatted(Integer.parseInt(authorisationNumber), Integer.parseInt(packCode));
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            sum += (digits.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return digits + (10 - sum % 10) % 10;
    }

    private static boolean isNumberUpTo(String value, int max) {
        return value != null && value.matches("[0-9]{1,6}") && Integer.parseInt(value) <= max;
    }

    /** Passes every {@code <element>} as a map of its non-blank child elements. */
    private static void forEach(InputStream in, String element, Consumer<Map<String, String>> consumer)
            throws IOException, XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        // A copy, because the parser would close the ZIP stream.
        XMLStreamReader xml = factory.createXMLStreamReader(new ByteArrayInputStream(in.readAllBytes()));
        while (xml.hasNext()) {
            if (xml.next() == XMLStreamReader.START_ELEMENT && element.equals(xml.getLocalName())) {
                consumer.accept(readChildren(xml));
            }
        }
    }

    private static Map<String, String> readChildren(XMLStreamReader xml) throws XMLStreamException {
        Map<String, String> values = new HashMap<>();
        while (xml.nextTag() == XMLStreamReader.START_ELEMENT) {
            String name = xml.getLocalName();
            String value = xml.getElementText().strip().replaceAll("\\s+", " ");
            if (!value.isEmpty()) {
                values.put(name, value);
            }
        }
        return values;
    }
}
