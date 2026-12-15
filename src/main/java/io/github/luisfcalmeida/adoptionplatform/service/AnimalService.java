package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.dto.CreateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAdoptionStatusRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.enums.AdoptionStatus;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.repository.AnimalRepository;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AnimalService {

    private final AnimalRepository animalRepository;
    private final AssociationRepository associationRepository;
    private final AdoptionApplicationService adoptionApplicationService;

    public AnimalService(AnimalRepository animalRepository, AssociationRepository associationRepository, AdoptionApplicationService adoptionApplicationService) {
        this.animalRepository = animalRepository;
        this.associationRepository = associationRepository;
        this.adoptionApplicationService = adoptionApplicationService;
    }

    /** One page of animals, always in the same order (by id) so pages don't overlap or skip animals. */
    public Page<Animal> findPage(AnimalFilter filter, int page, int size) {
        return animalRepository.findAll(filter.toSpecification(), PageRequest.of(page, size, Sort.by("id")));
    }

    public Optional<Animal> findById(Long id) {
        return animalRepository.findById(id);
    }

    /** The logged-in association's own animals, by id. */
    public Page<Animal> findPageOfAssociation(Long associationId, int page, int size) {
        return animalRepository.findByAssociationId(associationId, PageRequest.of(page, size, Sort.by("id")));
    }

    /** The animal belongs to the logged-in association; the request can't choose another one. */
    public Animal create(CreateAnimalRequest request, Long associationId) {
        Association association = associationRepository.findById(associationId)
                .orElseThrow(() -> new ResourceNotFoundException("Association not found with id " + associationId));

        Animal animal = new Animal(
                request.name(),
                request.description(),
                request.photoUrl(),
                request.species(),
                request.size(),
                request.sex(),
                request.birthDate(),
                association
        );
        return animalRepository.save(animal);
    }

    public Optional<Animal> update(Long id, UpdateAnimalRequest request, Long associationId) {
        Optional<Animal> optionalAnimal = animalRepository.findById(id);

        if (optionalAnimal.isPresent()) {
            Animal animal = optionalAnimal.get();
            Ownership.requireOwner(animal, associationId);
            animal.setName(request.name());
            animal.setDescription(request.description());
            animal.setPhotoUrl(request.photoUrl());
            animal.setSpecies(request.species());
            animal.setSize(request.size());
            animal.setSex(request.sex());
            animal.setBirthDate(request.birthDate());
            return Optional.of(animalRepository.save(animal));
        } else {
            return Optional.empty();
        }
    }

    public Optional<Animal> updateAdoptionStatus(Long id, UpdateAdoptionStatusRequest request, Long associationId) {
        Optional<Animal> optionalAnimal = animalRepository.findById(id);

        if (optionalAnimal.isPresent()) {
            Animal animal = optionalAnimal.get();
            Ownership.requireOwner(animal, associationId);

            if (request.adoptionStatus() == AdoptionStatus.ADOPTED) {
                adoptionApplicationService.markAnimalAsAdopted(animal);
            } else {
                animal.setAdoptionStatus(request.adoptionStatus());
                animalRepository.save(animal);
            }

            return Optional.of(animal);
        } else {
            return Optional.empty();
        }
    }

    public boolean delete(Long id, Long associationId) {
        Optional<Animal> optionalAnimal = animalRepository.findById(id);
        if (optionalAnimal.isEmpty()) {
            return false;
        }
        Ownership.requireOwner(optionalAnimal.get(), associationId);

        if (adoptionApplicationService.hasApplications(id)) {
            throw new BusinessRuleException("Animal with id " + id + " has adoption applications and cannot be deleted.");
        }

        animalRepository.deleteById(id);
        return true;
    }
}
