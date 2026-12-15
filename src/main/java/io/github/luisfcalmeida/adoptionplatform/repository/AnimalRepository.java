package io.github.luisfcalmeida.adoptionplatform.repository;

import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface AnimalRepository extends JpaRepository<Animal, Long>, JpaSpecificationExecutor<Animal> {

    /** Loads each animal's association in the same query, instead of one extra query per association. */
    @Override
    @EntityGraph(attributePaths = "association")
    Page<Animal> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "association")
    Page<Animal> findAll(Specification<Animal> specification, Pageable pageable);

    @EntityGraph(attributePaths = "association")
    Page<Animal> findByAssociationId(Long associationId, Pageable pageable);
}
