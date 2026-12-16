package com.medapp.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class MedicationEntryControllerSortTests {

    @Test
    void sortsByDisposalDateAscendingThenId() {
        assertThat(MedicationEntryController.toSort("disposalDate", "asc"))
                .isEqualTo(Sort.by(Sort.Order.asc("disposalDate"), Sort.Order.asc("id")));
    }

    @Test
    void sortsByNameDescendingIgnoringCase() {
        Sort.Order order = MedicationEntryController.toSort("name", "desc").getOrderFor("medication.name");

        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(order.isIgnoreCase()).isTrue();
    }

    @Test
    void rejectsUnknownSortField() {
        assertThatThrownBy(() -> MedicationEntryController.toSort("comments", "asc"))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void rejectsUnknownDirection() {
        assertThatThrownBy(() -> MedicationEntryController.toSort("name", "up"))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
