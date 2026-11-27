package ma.gov.finances.fos.backendprestation.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DemandeSubventionPcCreeeDTO {
    private Long id;
    private String numeroDossier;
    private String statut;
}