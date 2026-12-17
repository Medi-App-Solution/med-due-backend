package com.medapp.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.medapp.backend.shared.exception.ResourceNotFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;

class MedicationEntryServiceTests {

    private static final Long USER_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2027, 12, 31);

    private MedicationEntryRepository entries;
    private MedicationRepository medications;
    private MedicationEntryService service;

    @BeforeEach
    void setUp() {
        entries = mock(MedicationEntryRepository.class);
        medications = mock(MedicationRepository.class);
        service = new MedicationEntryService(entries, medications);
        when(medications.save(any(Medication.class))).thenAnswer(call -> call.getArgument(0));
        when(entries.save(any(MedicationEntry.class))).thenAnswer(call -> call.getArgument(0));
        when(entries.saveAndFlush(any(MedicationEntry.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void listReturnsEntriesOfUserInRequestedOrder() {
        Sort sort = Sort.by("disposalDate");
        when(entries.findByUserId(USER_ID, sort)).thenReturn(List.of(entry("Vitamin D3")));

        assertThat(service.list(USER_ID, sort))
                .containsExactly(new MedicationEntryResponse(null, "Vitamin D3", DATE, "note"));
    }

    @Test
    void createStoresMedicationAndEntryForUser() {
        MedicationEntryResponse response =
                service.create(USER_ID, new MedicationEntryRequest("Vitamin D3", DATE, "note"));

        ArgumentCaptor<MedicationEntry> saved = ArgumentCaptor.forClass(MedicationEntry.class);
        verify(entries).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getMedication().getName()).isEqualTo("Vitamin D3");
        assertThat(response).isEqualTo(new MedicationEntryResponse(null, "Vitamin D3", DATE, "note"));
    }

    @Test
    void updateChangesNameDateAndCommentsOfOwnEntry() {
        MedicationEntry existing = entry("Vitamin D3");
        when(entries.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(existing));
        LocalDate newDate = LocalDate.of(2028, 6, 30);

        MedicationEntryResponse response =
                service.update(USER_ID, 5L, new MedicationEntryRequest("Vitamin D", newDate, "fridge"));

        assertThat(existing.getMedication().getName()).isEqualTo("Vitamin D");
        assertThat(existing.getDisposalDate()).isEqualTo(newDate);
        assertThat(existing.getComments()).isEqualTo("fridge");
        assertThat(response.name()).isEqualTo("Vitamin D");
    }

    @Test
    void updateNeverRenamesTheSharedMedication() {
        MedicationEntry existing = entry("Vitamin D3");
        Medication shared = existing.getMedication();
        when(entries.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(existing));

        service.update(USER_ID, 5L, new MedicationEntryRequest("Vitamin D", DATE, null));

        assertThat(shared.getName()).isEqualTo("Vitamin D3");
        assertThat(existing.getMedication()).isNotSameAs(shared);
    }

    @Test
    void updateWithSameNameKeepsTheMedication() {
        MedicationEntry existing = entry("Vitamin D3");
        Medication medication = existing.getMedication();
        when(entries.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(existing));

        service.update(USER_ID, 5L, new MedicationEntryRequest("Vitamin D3", DATE.plusDays(1), null));

        assertThat(existing.getMedication()).isSameAs(medication);
        verify(medications, never()).save(any());
        verify(medications, never()).deleteIfUnused(any());
    }

    @Test
    void updateOfMissingOrForeignEntryThrowsNotFound() {
        when(entries.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(USER_ID, 5L, new MedicationEntryRequest("X", DATE, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteRemovesOwnEntry() {
        MedicationEntry existing = entry("Vitamin D3");
        when(entries.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.of(existing));

        service.delete(USER_ID, 5L);

        verify(entries).delete(existing);
    }

    @Test
    void deleteOfMissingOrForeignEntryThrowsNotFoundAndDeletesNothing() {
        when(entries.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(USER_ID, 5L)).isInstanceOf(ResourceNotFoundException.class);
        verify(entries, never()).delete(any());
    }

    private static MedicationEntry entry(String name) {
        return new MedicationEntry(USER_ID, new Medication(name), DATE, "note");
    }
}
