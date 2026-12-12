package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.ApplicationResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.CreateApplicationRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class AdoptionApplicationController {

    private final AdoptionApplicationService adoptionApplicationService;

    public AdoptionApplicationController(AdoptionApplicationService adoptionApplicationService) {
        this.adoptionApplicationService = adoptionApplicationService;
    }

    @PostMapping("/animals/{animalId}/applications")
    public ResponseEntity<ApplicationResponse> submitApplication(@PathVariable Long animalId, @Valid @RequestBody CreateApplicationRequest request) {
        AdoptionApplication submittedApplication = adoptionApplicationService.submit(request, animalId);

        return ResponseEntity.status(HttpStatus.CREATED).body(ApplicationResponse.from(submittedApplication));
    }

    @GetMapping("/animals/{animalId}/applications")
    public ResponseEntity<List<ApplicationResponse>> listApplications(@PathVariable Long animalId, @RequestParam(required = false) ApplicationStatus status) {
        List<ApplicationResponse> applications = adoptionApplicationService.findByAnimal(animalId, status)
                .stream()
                .map(ApplicationResponse::from)
                .toList();

        return ResponseEntity.ok(applications);
    }

    @PatchMapping("/applications/{applicationId}/approve")
    public ResponseEntity<ApplicationResponse> approveApplication(@PathVariable Long applicationId) {
        AdoptionApplication approvedApplication = adoptionApplicationService.approve(applicationId);
        return ResponseEntity.status(HttpStatus.OK).body(ApplicationResponse.from(approvedApplication));
    }

    @PatchMapping("/applications/{applicationId}/reject")
    public ResponseEntity<ApplicationResponse> rejectApplication(@PathVariable Long applicationId) {
        AdoptionApplication rejectedApplication = adoptionApplicationService.reject(applicationId);
        return ResponseEntity.status(HttpStatus.OK).body(ApplicationResponse.from(rejectedApplication));
    }

}