package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSex;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSpecies;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociation;
import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociationThatMustChangePassword;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MyAssociationController.class)
@TestSecurity.WithAppSecurity
class MyAssociationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnimalService animalService;

    @MockitoBean
    private AdoptionApplicationService adoptionApplicationService;

    private static Animal buddy() {
        Association association = new Association("Happy Paws", "contact@happypaws.example", null, null, null);
        ReflectionTestUtils.setField(association, "id", 1L);
        Animal animal = new Animal("Buddy", null, null, AnimalSpecies.DOG, null, AnimalSex.MALE, null, association);
        ReflectionTestUtils.setField(animal, "id", 3L);
        return animal;
    }

    @Test
    void myAnimalsAreTheLoggedInAssociations() throws Exception {
        when(animalService.findPageOfAssociation(1L, 0, 20))
                .thenReturn(new PageImpl<>(List.of(buddy()), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/me/animals").with(asAssociation()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(3))
                .andExpect(jsonPath("$.content[0].association.id").value(1))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void myPendingApplicationsAcrossAllMyAnimals() throws Exception {
        AdoptionApplication application = new AdoptionApplication(buddy(), "Ana Silva", "ana@example.com", null, null);
        ReflectionTestUtils.setField(application, "id", 10L);
        when(adoptionApplicationService.findPageOfAssociation(1L, ApplicationStatus.PENDING, 0, 20))
                .thenReturn(new PageImpl<>(List.of(application), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/me/applications").param("status", "PENDING").with(asAssociation()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].animalId").value(3))
                .andExpect(jsonPath("$.content[0].applicantEmail").value("ana@example.com"));
    }

    @Test
    void pageSizeIsLimited() throws Exception {
        mockMvc.perform(get("/api/me/applications").param("size", "101").with(asAssociation()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anonymousGets401() throws Exception {
        mockMvc.perform(get("/api/me/animals")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/applications")).andExpect(status().isUnauthorized());

        verifyNoInteractions(animalService, adoptionApplicationService);
    }

    @Test
    void accountThatMustChangeItsPasswordGets403() throws Exception {
        mockMvc.perform(get("/api/me/applications").with(asAssociationThatMustChangePassword()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(adoptionApplicationService);
    }
}
