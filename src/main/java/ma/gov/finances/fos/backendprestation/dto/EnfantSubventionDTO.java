package ma.gov.finances.fos.backendprestation.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EnfantSubventionDTO {
    private Long id;
    private String nom;
    private String prenom;
    private LocalDate dateNaissance;
    private int age;
    private boolean dejaBeneficiaire;
    private boolean demandeEnCours;
}
