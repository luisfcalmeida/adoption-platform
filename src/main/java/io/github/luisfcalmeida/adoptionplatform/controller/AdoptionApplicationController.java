package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.ApplicationResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.CreateApplicationRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @Operation(summary = "An animal's applications, newest first (only for the association that owns the animal)")
    @ApiResponse(responseCode = "200", description = "The applications, with the applicants' contact details")
    @ApiResponse(responseCode = "400", description = "`status` is not PENDING, APPROVED or REJECTED")
    @ApiResponse(responseCode = "404", description = "Animal not found")
    @GetMapping("/animals/{animalId}/applications")
    public List<ApplicationResponse> getApplicationsForAnimal(@PathVariable Long animalId,
                                                              @RequestParam(required = false) ApplicationStatus status,
                                                              @AuthenticationPrincipal AssociationAccount account) {
        return adoptionApplicationService.findByAnimal(animalId, status, account.getId()).stream()
                .map(ApplicationResponse::from)
                .toList();
    }

    @Operation(summary = "Approve a pending application for one of your animals; the animal is adopted and its other pending applications are rejected")
    @ApiResponse(responseCode = "200", description = "Application approved")
    @ApiResponse(responseCode = "404", description = "Application not found")
    @ApiResponse(responseCode = "409", description = "Application is not pending, or a concurrent change")
    @PatchMapping("/applications/{applicationId}/approve")
    public ResponseEntity<ApplicationResponse> approveApplication(@PathVariable Long applicationId,
                                                                  @AuthenticationPrincipal AssociationAccount account) {
        AdoptionApplication approvedApplication = adoptionApplicationService.approve(applicationId, account.getId());
        return ResponseEntity.status(HttpStatus.OK).body(ApplicationResponse.from(approvedApplication));
    }

    @Operation(summary = "Reject a pending application for one of your animals")
    @ApiResponse(responseCode = "200", description = "Application rejected")
    @ApiResponse(responseCode = "404", description = "Application not found")
    @ApiResponse(responseCode = "409", description = "Application is not pending, or a concurrent change")
    @PatchMapping("/applications/{applicationId}/reject")
    public ResponseEntity<ApplicationResponse> rejectApplication(@PathVariable Long applicationId,
                                                                 @AuthenticationPrincipal AssociationAccount account) {
        AdoptionApplication rejectedApplication = adoptionApplicationService.reject(applicationId, account.getId());
        return ResponseEntity.status(HttpStatus.OK).body(ApplicationResponse.from(rejectedApplication));
    }

}