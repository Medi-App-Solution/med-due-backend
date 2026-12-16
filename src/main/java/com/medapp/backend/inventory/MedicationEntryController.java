package com.medapp.backend.inventory;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/medications")
class MedicationEntryController {

    private final MedicationEntryService service;

    MedicationEntryController(MedicationEntryService service) {
        this.service = service;
    }

    /**
     * Lists the user's entries.
     *
     * @param sort {@code disposalDate} (default) or {@code name}
     * @param direction {@code asc} (default) or {@code desc}
     */
    @GetMapping
    List<MedicationEntryResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "disposalDate") String sort,
            @RequestParam(defaultValue = "asc") String direction) {
        return service.list(userId(jwt), toSort(sort, direction));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MedicationEntryResponse create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MedicationEntryRequest request) {
        return service.create(userId(jwt), request);
    }

    @PutMapping("/{id}")
    MedicationEntryResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody MedicationEntryRequest request) {
        return service.update(userId(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.delete(userId(jwt), id);
    }

    private static Sort toSort(String sort, String direction) {
        Sort.Direction dir = switch (direction) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "direction must be asc or desc");
        };
        Sort.Order order = switch (sort) {
            case "disposalDate" -> new Sort.Order(dir, "disposalDate");
            case "name" -> new Sort.Order(dir, "medication.name").ignoreCase();
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sort must be disposalDate or name");
        };
        return Sort.by(order, Sort.Order.asc("id"));
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
