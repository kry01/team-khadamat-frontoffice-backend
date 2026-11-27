package ma.gov.finances.fos.backendprestation.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CoordonneesDTO {
    private String email;
    private String telephone;
    private String adresse;
}