package com.medapp.backend.barcode;

import com.medapp.backend.shared.exception.GlobalExceptionHandler.ErrorResponse;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = BarcodeController.class)
class BarcodeExceptionHandler {

    @ExceptionHandler(InvalidBarcodeException.class)
    ResponseEntity<ErrorResponse> handleInvalidBarcode(InvalidBarcodeException ex) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
                .body(new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), ex.getMessage()));
    }
}
