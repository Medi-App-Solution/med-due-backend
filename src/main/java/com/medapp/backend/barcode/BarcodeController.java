package com.medapp.backend.barcode;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/barcodes")
class BarcodeController {

    private final BarcodeService service;

    BarcodeController(BarcodeService service) {
        this.service = service;
    }

    /** POST, because GS1 data contains control characters that do not belong in a URL. */
    @PostMapping("/lookup")
    BarcodeLookupResponse lookup(@Valid @RequestBody BarcodeLookupRequest request) {
        return service.lookup(request.barcode());
    }
}
