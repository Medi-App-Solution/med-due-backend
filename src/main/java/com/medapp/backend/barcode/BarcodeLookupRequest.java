package com.medapp.backend.barcode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record BarcodeLookupRequest(@NotBlank @Size(max = 2048) String barcode) {}
