package com.medapp.backend.barcode;

/** The message is sent to the client and must not contain the scanned input. */
class InvalidBarcodeException extends RuntimeException {

    InvalidBarcodeException(String message) {
        super(message);
    }
}
