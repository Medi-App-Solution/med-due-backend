package com.medapp.backend.barcode;

import java.time.LocalDate;

/** Values that the barcode or the catalog cannot resolve are {@code null}. */
record BarcodeLookupResponse(String gtin, String name, LocalDate disposalDate, String batch, String serial) {}
