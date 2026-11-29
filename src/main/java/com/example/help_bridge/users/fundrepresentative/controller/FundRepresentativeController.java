package com.example.help_bridge.users.fundrepresentative.controller;

import com.example.help_bridge.users.fundrepresentative.dto.request.FundRepresentativeRequest;
import com.example.help_bridge.users.fundrepresentative.dto.request.FundRepresentativeUpdateRequest;
import com.example.help_bridge.users.fundrepresentative.dto.response.FundRepresentativeResponse;
import com.example.help_bridge.users.fundrepresentative.service.FundRepresentativeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/fund-representatives")
public class FundRepresentativeController {

    private final FundRepresentativeService service;

    public FundRepresentativeController(FundRepresentativeService service) {
        this.service = service;
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FundRepresentativeResponse create(@Valid @RequestBody FundRepresentativeRequest request) {
        return service.create(request);
    }

    @PreAuthorize("@representativeAccess.canRead(#id)")
    @GetMapping("/{id}")
    public FundRepresentativeResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @GetMapping
    public List<FundRepresentativeResponse> getAll() {
        return service.getAll();
    }

    @PreAuthorize("@representativeAccess.canReadFund(#fundId)")
    @GetMapping("/fund/{fundId}")
    public List<FundRepresentativeResponse> getByFund(@PathVariable Long fundId) {
        return service.getByFundId(fundId);
    }

    @PreAuthorize("@representativeAccess.canChange(#id)")
    @PutMapping("/{id}")
    public FundRepresentativeResponse update(@PathVariable Long id,
                                             @Valid @RequestBody FundRepresentativeUpdateRequest request) {
        return service.update(id, request);
    }

    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}