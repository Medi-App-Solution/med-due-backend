package com.medapp.backend.inventory;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * {@code lenient = FALSE} stops Jackson from reading a number as days since 1970.
 *
 * @param gtin optional GTIN from the barcode lookup, links the entry to the catalog
 */
record MedicationEntryRequest(
        @NotNull(message = NOT_BLANK_MESSAGE)
        @Size(max = 255)
        @Pattern(regexp = NOT_BLANK, message = NOT_BLANK_MESSAGE)
        @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE)
        String name,

        @NotNull @DisposalDate @JsonFormat(lenient = OptBoolean.FALSE)
        LocalDate disposalDate,

        @Size(max = 2000) @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE)
        String comments,

        @Pattern(regexp = "[0-9]{8}|[0-9]{12,14}", message = "must have 8, 12, 13 or 14 digits")
        String gtin) {

    // Unlike @NotBlank, this also rejects Unicode spaces such as the no-break space.
    private static final String NOT_BLANK = "(?s).*[^\\s\\p{Z}].*";
    private static final String NOT_BLANK_MESSAGE = "must not be blank";

    // PostgreSQL text cannot contain NUL.
    private static final String NO_NUL = "[^\\x00]*";
    private static final String NO_NUL_MESSAGE = "must not contain NUL characters";
}
