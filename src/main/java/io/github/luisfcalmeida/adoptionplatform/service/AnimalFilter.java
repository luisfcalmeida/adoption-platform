package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.enums.AdoptionStatus;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSize;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSpecies;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * What the public animal list is narrowed to. Each field is optional: null means "any". The values are enums,
 * so the query only ever compares columns with bound parameters.
 */
public record AnimalFilter(AnimalSpecies species, AnimalSize size, AdoptionStatus adoptionStatus) {

    public static final AnimalFilter ANY = new AnimalFilter(null, null, null);

    Specification<Animal> toSpecification() {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (species != null) {
                conditions.add(cb.equal(root.get("species"), species));
            }
            if (size != null) {
                conditions.add(cb.equal(root.get("size"), size));
            }
            if (adoptionStatus != null) {
                conditions.add(cb.equal(root.get("adoptionStatus"), adoptionStatus));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
