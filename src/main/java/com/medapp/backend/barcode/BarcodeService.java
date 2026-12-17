package com.medapp.backend.barcode;

import com.medapp.backend.inventory.MedicationCatalog;
import com.medapp.backend.shared.exception.ResourceNotFoundException;
import java.time.Year;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;

@Service
class BarcodeService {

    private final MedicationCatalog catalog;

    BarcodeService(MedicationCatalog catalog) {
        this.catalog = catalog;
    }

    BarcodeLookupResponse lookup(String scanned) {
        Barcode barcode = Barcode.parse(scanned, Year.now(ZoneOffset.UTC).getValue());
        String name = barcode.gtin() == null
                ? null
                : catalog.findNameByGtin(barcode.gtin()).orElse(null);
        if (name == null && barcode.disposalDate() == null) {
            throw new ResourceNotFoundException(
                    "Medication with GTIN " + barcode.gtin() + " not found and the barcode has no disposal date");
        }
        return new BarcodeLookupResponse(
                barcode.gtin(), name, barcode.disposalDate(), barcode.batch(), barcode.serial());
    }
}
