package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.ApplicationResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.CreateApplicationRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Adoption applications")
@RestController
@RequestMapping("/api")
public class AdoptionApplicationController {

    private final AdoptionApplicationService adoptionApplicationService;

    public AdoptionApplicationController(AdoptionApplicationService adoptionApplicationService) {
        this.adoptionApplicationService = adoptionApplicationService;
    }

    @Operation(summary = "Submit an adoption application (public)")
    @ApiResponse(responseCode = "201", description = "Application submitted, status PENDING")
    @ApiResponse(responseCode = "400", description = "Invalid data; `errors` lists each field")
    @ApiResponse(responseCode = "404", description = "Animal not found")
    @ApiResponse(responseCode = "409", description = "Animal not available, this email already has a pending application for it, or a concurrent change")
    @PostMapping("/animals/{animalId}/applications")
    public ResponseEntity<ApplicationResponse> submitApplication(@PathVariable Long animalId, @Valid @RequestBody CreateApplicationRequest request) {
        AdoptionApplication submittedApplication = adoptionApplicationService.submit(request, animalId);

        return ResponseEntity.status(HttpStatus.CREATED).body(ApplicationResponse.from(submittedApplication));
    }

    @Operation(summary = "Approve a pending application; the animal is adopted and its other pending applications are rejected")
    @ApiResponse(responseCode = "200", description = "Application approved")
    @ApiResponse(responseCode = "404", description = "Application not found")
    @ApiResponse(responseCode = "409", description = "Application is not pending, or a concurrent change")
    @PatchMapping("/applications/{applicationId}/approve")
    public ResponseEntity<ApplicationResponse> approveApplication(@PathVariable Long applicationId) {
        AdoptionApplication approvedApplication = adoptionApplicationService.approve(applicationId);
        return ResponseEntity.status(HttpStatus.OK).body(ApplicationResponse.from(approvedApplication));
    }

    @Operation(summary = "Reject a pending application")
    @ApiResponse(responseCode = "200", description = "Application rejected")
    @ApiResponse(responseCode = "404", description = "Application not found")
    @ApiResponse(responseCode = "409", description = "Application is not pending, or a concurrent change")
    @PatchMapping("/applications/{applicationId}/reject")
    public ResponseEntity<ApplicationResponse> rejectApplication(@PathVariable Long applicationId) {
        AdoptionApplication rejectedApplication = adoptionApplicationService.reject(applicationId);
        return ResponseEntity.status(HttpStatus.OK).body(ApplicationResponse.from(rejectedApplication));
    }

}