package ma.gov.finances.fos.backendprestation.dto;

import lombok.Data;
import ma.gov.finances.fos.backendprestation.model.Profil;

@Data
public class AuthResponse {
    private Long id;
    private String username;
    private String nom;
    private String prenom;
    private Profil profil;
    private String matricule;

    public AuthResponse(Long id, String username, String nom, String prenom, Profil profil, String matricule) {
        this.id=id;
        this.username=username;
        this.nom=nom;
        this.prenom=prenom;
        this.profil=profil;
        this.matricule=matricule;
    }
    // constructeur et getters/setters
}

