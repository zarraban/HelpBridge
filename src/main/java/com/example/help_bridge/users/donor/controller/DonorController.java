package com.example.help_bridge.users.donor.controller;

import com.example.help_bridge.users.donor.dto.request.DonorRequest;
import com.example.help_bridge.users.donor.dto.response.DonorResponse;
import com.example.help_bridge.users.donor.service.DonorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// TODO When using Thymeleaf will be converted to @Controller
@RestController
@RequestMapping("/api/donors")
@Validated
public class DonorController {

    private final DonorService donorService;

    public DonorController(DonorService donorService){
        this.donorService = donorService;
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN') or @donorAccess.canWork(#request.fundraiserId())")
    @PostMapping
    public ResponseEntity<DonorResponse> addNewDonor(
            @RequestBody @Valid DonorRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(donorService.addNewDonor(request));
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN') or @donorAccess.canWorkWithDonor(#donorId)")
    @GetMapping("/{id}")
    public ResponseEntity<DonorResponse> getDonorById(
            @PathVariable("id") Long donorId
    ) {
        return ResponseEntity.ok(donorService.getDonorById(donorId));
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @GetMapping
    public ResponseEntity<List<DonorResponse>> getAllDonors(
            @RequestParam(value = "sort", defaultValue = "asc") String sort,
            @RequestParam(value = "page", defaultValue = "1") Long page,
            @RequestParam(value = "size", defaultValue = "5") Long size
    ) {
        return ResponseEntity.ok(donorService.getAllDonors(sort, page, size));
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN') or (@donorAccess.canWorkWithDonor(#donorId) and @donorAccess.canWork(#request.fundraiserId()))")
    @PatchMapping("/{id}")
    public ResponseEntity<DonorResponse> updateDonorFields(
            @PathVariable("id") Long donorId,
            @RequestBody @Valid DonorRequest request
    ) {
        return ResponseEntity.ok(donorService.updateDonorFields(donorId, request));
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN') or @donorAccess.canWorkWithDonor(#donorId)")
    @DeleteMapping("/{id}")
    public ResponseEntity<DonorResponse> deleteDonorById(
            @PathVariable("id") Long donorId
    ) {
        // 404 - if there is no such entity to delete
        // 204 - if we have deleted successfully the record
        return ResponseEntity.ok(donorService.deleteDonorById(donorId));
    }

}
