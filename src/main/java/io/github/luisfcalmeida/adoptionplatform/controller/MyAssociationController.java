package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.AnimalResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.ApplicationResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.PageResponse;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static io.github.luisfcalmeida.adoptionplatform.controller.AnimalController.MAX_PAGE_SIZE;

/** The logged-in association's own data: what its dashboard shows. */
@Tag(name = "My association")
@RestController
@RequestMapping("/api/me")
public class MyAssociationController {

    private final AnimalService animalService;
    private final AdoptionApplicationService adoptionApplicationService;

    public MyAssociationController(AnimalService animalService, AdoptionApplicationService adoptionApplicationService) {
        this.animalService = animalService;
        this.adoptionApplicationService = adoptionApplicationService;
    }

    @Operation(summary = "Your animals, one page at a time, ordered by id")
    @ApiResponse(responseCode = "200", description = "A page of your animals")
    @ApiResponse(responseCode = "400", description = "`page` or `size` is out of range or not a number")
    @GetMapping("/animals")
    public PageResponse<AnimalResponse> getMyAnimals(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size,
                                                     @AuthenticationPrincipal AssociationAccount account) {
        return PageResponse.from(animalService.findPageOfAssociation(account.getId(), page, size), AnimalResponse::from);
    }

    @Operation(summary = "Applications for all your animals, newest first; `status=PENDING` for those waiting for a review")
    @ApiResponse(responseCode = "200", description = "A page of applications, with the applicants' contact details")
    @ApiResponse(responseCode = "400", description = "`status`, `page` or `size` is invalid")
    @GetMapping("/applications")
    public PageResponse<ApplicationResponse> getMyApplications(@RequestParam(required = false) ApplicationStatus status,
                                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                                               @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size,
                                                               @AuthenticationPrincipal AssociationAccount account) {
        return PageResponse.from(adoptionApplicationService.findPageOfAssociation(account.getId(), status, page, size),
                ApplicationResponse::from);
    }
}
