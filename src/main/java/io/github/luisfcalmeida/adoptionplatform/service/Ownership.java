package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.exception.NotOwnerException;

/**
 * Each association may only change its own animals and see or review applications for them (ASVS V8.2.2).
 * The association id always comes from the login, never from the request.
 */
final class Ownership {

    private Ownership() {
    }

    static void requireOwner(Animal animal, Long associationId) {
        if (!animal.getAssociation().getId().equals(associationId)) {
            throw new NotOwnerException("Animal " + animal.getId() + " belongs to another association", associationId);
        }
    }

    static void requireOwner(AdoptionApplication application, Long associationId) {
        if (!application.getAnimal().getAssociation().getId().equals(associationId)) {
            throw new NotOwnerException("Application " + application.getId() + " is for another association's animal", associationId);
        }
    }
}
