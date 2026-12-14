package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.AnimalResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.CreateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.PageResponse;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAdoptionStatusRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/animals")
public class AnimalController {

    private final AnimalService animalService;

    public AnimalController(AnimalService animalService) {
        this.animalService = animalService;
    }

    public static final int MAX_PAGE_SIZE = 100;

    @GetMapping
    public PageResponse<AnimalResponse> getAnimals(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return PageResponse.from(animalService.findPage(page, size), AnimalResponse::from);
    }

    @GetMapping("/{id}")
    public AnimalResponse getAnimalById(@PathVariable Long id) {
        return animalService.findById(id)
                .map(AnimalResponse::from)
                .orElseThrow(() -> animalNotFound(id));
    }

    @PostMapping
    public ResponseEntity<AnimalResponse> createAnimal(@Valid @RequestBody CreateAnimalRequest request) {
        AnimalResponse createdAnimal = AnimalResponse.from(animalService.create(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(createdAnimal);
    }

    @PutMapping("/{id}")
    public AnimalResponse updateAnimal(@PathVariable Long id, @Valid @RequestBody UpdateAnimalRequest request) {
        return animalService.update(id, request)
                .map(AnimalResponse::from)
                .orElseThrow(() -> animalNotFound(id));
    }

    @PatchMapping("/{id}/status")
    public AnimalResponse updateAdoptionStatus(@PathVariable Long id, @Valid @RequestBody UpdateAdoptionStatusRequest request) {
        return animalService.updateAdoptionStatus(id, request)
                .map(AnimalResponse::from)
                .orElseThrow(() -> animalNotFound(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAnimal(@PathVariable Long id) {
        if (!animalService.delete(id)) {
            throw animalNotFound(id);
        }
        return ResponseEntity.noContent().build();
    }

    private ResourceNotFoundException animalNotFound(Long id) {
        return new ResourceNotFoundException("Animal not found with id " + id);
    }
}
