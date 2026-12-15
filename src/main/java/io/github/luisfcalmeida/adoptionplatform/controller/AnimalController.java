package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.AnimalResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.CreateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.PageResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAdoptionStatusRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.enums.AdoptionStatus;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSize;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSpecies;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalFilter;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import io.github.luisfcalmeida.adoptionplatform.security.AssociationAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Animals")
@RestController
@RequestMapping("/api/animals")
public class AnimalController {

    private final AnimalService animalService;

    public AnimalController(AnimalService animalService) {
        this.animalService = animalService;
    }

    public static final int MAX_PAGE_SIZE = 100;

    @Operation(summary = "List animals, one page at a time, ordered by id",
            description = "Optionally only one species, one animal size (`animalSize`; `size` is the page size) or one adoption status.")
    @ApiResponse(responseCode = "200", description = "A page of animals")
    @ApiResponse(responseCode = "400", description = "`page` or `size` is out of range or not a number, or a filter is not one of its values")
    @GetMapping
    public PageResponse<AnimalResponse> getAnimals(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size,
                                                   @RequestParam(required = false) AnimalSpecies species,
                                                   @RequestParam(required = false) AnimalSize animalSize,
                                                   @RequestParam(required = false) AdoptionStatus adoptionStatus) {
        AnimalFilter filter = new AnimalFilter(species, animalSize, adoptionStatus);
        return PageResponse.from(animalService.findPage(filter, page, size), AnimalResponse::from);
    }

    @Operation(summary = "Get one animal")
    @ApiResponse(responseCode = "200", description = "The animal")
    @ApiResponse(responseCode = "400", description = "`id` is not a number")
    @ApiResponse(responseCode = "404", description = "Animal not found")
    @GetMapping("/{id}")
    public AnimalResponse getAnimalById(@PathVariable Long id) {
        return animalService.findById(id)
                .map(AnimalResponse::from)
                .orElseThrow(() -> animalNotFound(id));
    }

    @Operation(summary = "Create an animal for the logged-in association")
    @ApiResponse(responseCode = "201", description = "Animal created")
    @ApiResponse(responseCode = "400", description = "Invalid data; `errors` lists each field")
    @PostMapping
    public ResponseEntity<AnimalResponse> createAnimal(@Valid @RequestBody CreateAnimalRequest request,
                                                       @AuthenticationPrincipal AssociationAccount account) {
        AnimalResponse createdAnimal = AnimalResponse.from(animalService.create(request, account.getId()));
        return ResponseEntity.status(HttpStatus.CREATED).body(createdAnimal);
    }

    @Operation(summary = "Replace one of your animals' data (omitted optional fields are cleared)")
    @ApiResponse(responseCode = "200", description = "Animal updated")
    @ApiResponse(responseCode = "400", description = "Invalid data; `errors` lists each field")
    @ApiResponse(responseCode = "404", description = "Animal not found")
    @ApiResponse(responseCode = "409", description = "Changed by another request at the same moment; retrying is safe")
    @PutMapping("/{id}")
    public AnimalResponse updateAnimal(@PathVariable Long id, @Valid @RequestBody UpdateAnimalRequest request,
                                       @AuthenticationPrincipal AssociationAccount account) {
        return animalService.update(id, request, account.getId())
                .map(AnimalResponse::from)
                .orElseThrow(() -> animalNotFound(id));
    }

    @Operation(summary = "Change one of your animals' adoption status; ADOPTED also rejects its pending applications")
    @ApiResponse(responseCode = "200", description = "Status changed")
    @ApiResponse(responseCode = "400", description = "Status missing or invalid")
    @ApiResponse(responseCode = "404", description = "Animal not found")
    @ApiResponse(responseCode = "409", description = "Changed by another request at the same moment; retrying is safe")
    @PatchMapping("/{id}/status")
    public AnimalResponse updateAdoptionStatus(@PathVariable Long id, @Valid @RequestBody UpdateAdoptionStatusRequest request,
                                               @AuthenticationPrincipal AssociationAccount account) {
        return animalService.updateAdoptionStatus(id, request, account.getId())
                .map(AnimalResponse::from)
                .orElseThrow(() -> animalNotFound(id));
    }

    @Operation(summary = "Delete one of your animals")
    @ApiResponse(responseCode = "204", description = "Animal deleted")
    @ApiResponse(responseCode = "404", description = "Animal not found")
    @ApiResponse(responseCode = "409", description = "The animal has adoption applications; mark it as adopted instead")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAnimal(@PathVariable Long id, @AuthenticationPrincipal AssociationAccount account) {
        if (!animalService.delete(id, account.getId())) {
            throw animalNotFound(id);
        }
        return ResponseEntity.noContent().build();
    }

    private ResourceNotFoundException animalNotFound(Long id) {
        return new ResourceNotFoundException("Animal not found with id " + id);
    }
}
