package com.medapp.backend.inventory;

/** A medication pack from the official catalog. */
record CatalogMedication(String gtin, String name, String manufacturer) {}
