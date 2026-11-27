package ma.gov.finances.fos.backendprestation.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Réponse de GET /subvention-pc/eligibilite/{matricule} (annexe 1). */
@Data
public class EligibiliteSubventionPcDTO {

    private boolean eligible;

    /** Motifs de refus, affichés tels quels par le front. */
    private List<String> motifs = new ArrayList<>();

    private List<EnfantSubventionDTO> enfants = new ArrayList<>();

    private CoordonneesDTO coordonnees;

    private String rib;

    /** Montant paramétré pour l'exercice en cours. */
    private double montant;
    /** Âge minimum paramétré pour l'exercice en cours. */
    private Integer ageMin;

    /** Âge maximum paramétré pour l'exercice en cours. */
    private Integer ageMax;

    /** Période de dépôt, pour affichage côté portail. */
    private LocalDate dateDebut;
    private LocalDate dateFin;

    public void ajouterMotif(String motif) {
        this.motifs.add(motif);
        this.eligible = false;
    }
}