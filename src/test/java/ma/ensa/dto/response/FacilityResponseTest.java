package ma.ensa.dto.response;

import ma.ensa.entity.AcademicDepartment;
import ma.ensa.entity.AcademicGroup;
import ma.ensa.entity.Facility;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FacilityResponseTest {

    @Test
    void exposeTousLesDepartementsEtConserveLeChampHistorique() {
        AcademicDepartment math = department("Mathématiques et Informatique");
        AcademicDepartment process = department("Génie des Procédés");
        Facility facility = Facility.builder()
                .academicDepartments(Set.of(math, process))
                .build();

        FacilityResponse response = FacilityResponse.from(facility);

        assertThat(response.getAcademicDepartments())
                .containsExactly("Génie des Procédés", "Mathématiques et Informatique");
        assertThat(response.getAcademicDepartment()).isEqualTo("Génie des Procédés");
    }

    @Test
    void exposeLeGroupeAssocieALaSalleDeCours() {
        Facility facility = Facility.builder()
                .academicGroup(AcademicGroup.builder().groupCode("C1").build())
                .build();

        assertThat(FacilityResponse.from(facility).getAcademicGroup()).isEqualTo("C1");
    }

    private static AcademicDepartment department(String name) {
        return AcademicDepartment.builder().name(name).build();
    }
}
