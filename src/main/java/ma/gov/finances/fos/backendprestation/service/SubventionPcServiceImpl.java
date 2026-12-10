package ma.gov.finances.fos.backendprestation.service;

import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.dto.*;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.*;
import ma.gov.finances.fos.backendprestation.util.FileValidationUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubventionPcServiceImpl implements SubventionPcService {

    private final DemandeSubventionPcRepository demandeRepository;
    private final HistoriqueDemandeSubventionPcRepository historiqueRepository;
    private final ParametrageSubventionPcRepository parametrageRepository;
    private final EnfantRepository enfantRepository;
    private final AdherentRepository adherentRepository;
    private final AdherentService adherentService;

    @Value("${file.upload-dir:./upload/file}")
    private String uploadDir;


    private FileValidationUtil fileValidationUtil;

    /* ------------------------------------------------------------------ */
    /* Paramétrage                                                         */
    /* ------------------------------------------------------------------ */

    /**
     * Paramétrage de l'exercice en cours. Aucune valeur n'est codée en dur ailleurs.
     */
    @Override
    public ParametrageSubventionPc parametrageCourant() {
        int annee = LocalDate.now().getYear();
        return parametrageRepository.findByAnnee(annee)
                .orElseThrow(() -> new IllegalStateException(
                        "La prestation n'est pas paramétrée pour l'exercice " + annee + "."));
    }

    /* ------------------------------------------------------------------ */
    /* Éligibilité (annexe 1)                                              */
    /* ------------------------------------------------------------------ */

    @Override
    public EligibiliteSubventionPcDTO verifierEligibilite(Integer matricule)
            throws ElementNotFoundException {
        ParametrageSubventionPc param = parametrageCourant();
        LocalDate aujourdhui = LocalDate.now();

        Adherent adherent = adherentRepository.findAdherentByMatricule(matricule);
        if (adherent == null) {
            throw new ElementNotFoundException("Adhérent introuvable : " + matricule);
        }

        EligibiliteSubventionPcDTO dto = new EligibiliteSubventionPcDTO();
        dto.setEligible(true);
        dto.setMontant(param.getMontant());
        dto.setAgeMin(param.getAgeMin());
        dto.setAgeMax(param.getAgeMax());
        dto.setRib(adherent.getRib());
        dto.setCoordonnees(new CoordonneesDTO(
                adherent.getEmail(), adherent.getGsm(), adherent.getAdresse()));
        dto.setDateDebut(param.getDateDebut());
        dto.setDateFin(param.getDateFin());


        // 1. Période de dépôt ouverte
        if (!param.estOuverte(aujourdhui)) {
            dto.ajouterMotif(messagePeriode(param, aujourdhui));
        }

        // 2. Plafond de demandes et enveloppe budgétaire
        if (plafondAtteint(param)) {
            dto.ajouterMotif("Le nombre de demandes autorisées pour cette prestation est atteint.");
        }

        // 3. Situation financière régulière
        /*if (!situationFinanciereReguliere(matricule)) {
            dto.ajouterMotif("Votre situation financière présente des impayés.");
        }*/
        if (Boolean.TRUE.equals(adherentService.adherentAvecImpayes(matricule))) {
            dto.ajouterMotif("Votre situation financière présente des impayés.");
        }
        // 4. RIB existant sur le compte de l'adhérent
        if (estVide(adherent.getRib())) {
            dto.ajouterMotif("Aucun RIB n'est enregistré sur votre dossier.");
        }
        if (!adherent.getPosition().isDroit() || adherent.getDirection().equalsIgnoreCase("douanes")) {
            dto.ajouterMotif("Vous n'avez pas le droit");
        }
        // 5. E-mail, téléphone et adresse renseignés
//        if (estVide(adherent.getEmail()) || estVide(adherent.getGsm()) || estVide(adherent.getAdresse())) {
//            dto.ajouterMotif("Vos coordonnées (adresse e-mail, numéro de téléphone ou adresse postale) ne sont pas renseignées. Veuillez les compléter en ligne via le portail ou l’application mobile de la Fondation.");
//        }

        // 6. Nombre maximal de demandes par adhérent et par exercice
        long dejaCetExercice = demandeRepository
                .findByMatriculeAndAnnee(matricule, param.getAnnee()).stream()
                .filter(d -> !StatutSubventionPc.REJETE_METIER.equals(d.getDernierStatut()))
                .count();
        if (param.getNbMaxParAdherent() != null && dejaCetExercice >= param.getNbMaxParAdherent()) {
            dto.ajouterMotif("Vous avez atteint le nombre maximum de demandes pour cette prestation.");
        }

        // 7. Présence d'un enfant dans la tranche d'âge paramétrée
        List<EnfantSubventionDTO> enfants = enfantsEligibles(matricule, param);
        if (enfants.isEmpty()) {
            dto.ajouterMotif("Aucun enfant âgé de " + param.getAgeMin() + " à " + param.getAgeMax()
                    + " ans n'est rattaché à votre dossier.");
        }
        dto.setEnfants(enfants);

        return dto;
    }

    @Override
    public DemandeSubventionPc getDemandeById(Long id) throws ElementNotFoundException {
        return demandeRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Demande introuvable : " + id));
    }

    private String messagePeriode(ParametrageSubventionPc param, LocalDate jour) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        if (param.getDateDebut() != null && jour.isBefore(param.getDateDebut())) {
            return "Le dépôt des demandes ouvre le " + param.getDateDebut().format(f) + ".";
        }
        if (param.getDateFin() != null && jour.isAfter(param.getDateFin())) {
            return "Le dépôt des demandes est clos depuis le " + param.getDateFin().format(f) + ".";
        }
        return "Cette prestation n'est pas ouverte actuellement.";
    }

    /**
     * Enfants dans la tranche d'âge paramétrée, avec les deux drapeaux de blocage.
     */
    private List<EnfantSubventionDTO> enfantsEligibles(Integer matricule, ParametrageSubventionPc param) {
        LocalDate reference = param.dateCalculAge();
        List<EnfantSubventionDTO> resultat = new ArrayList<>();

        for (Enfant enfant : enfantRepository.findByMatricule(matricule)) {
            int age = enfant.ageA(reference);
            if (param.getAgeMin() != null && age < param.getAgeMin()) continue;
            if (param.getAgeMax() != null && age > param.getAgeMax()) continue;

            List<DemandeSubventionPc> demandes = demandeRepository.findByEnfantId(enfant.getId());
            boolean dejaBeneficiaire = demandes.stream()
                    .anyMatch(d -> StatutSubventionPc.VIRE.equals(d.getDernierStatut()));
            boolean demandeEnCours = demandes.stream()
                    .anyMatch(d -> !StatutSubventionPc.REJETE_METIER.equals(d.getDernierStatut())
                            && !StatutSubventionPc.VIRE.equals(d.getDernierStatut()));

            resultat.add(new EnfantSubventionDTO(
                    enfant.getId(), enfant.getNom(), enfant.getPrenom(),
                    enfant.getDateNaissance(), age, dejaBeneficiaire, demandeEnCours));
        }
        return resultat;
    }

 /*   private boolean situationFinanciereReguliere(Integer matricule) {
        return true;
    }*/

    /* ------------------------------------------------------------------ */
    /* Création de la demande                                              */
    /* ------------------------------------------------------------------ */
    @Override
    @Transactional
    public DemandeSubventionPcCreeeDTO creerDemande(Integer matricule,
                                                    Long enfantId,
                                                    String codeMassar,
                                                    CoordonneesDTO coordonnees,
                                                    MultipartFile facture
                                                    //, MultipartFile attestationScolarite
    )
            throws CantProceedException, ElementNotFoundException {

        ParametrageSubventionPc param = parametrageCourant();

        // Les contrôles sont rejoués côté serveur : le front peut être contourné.
        EligibiliteSubventionPcDTO eligibilite = verifierEligibilite(matricule);
        if (!eligibilite.isEligible()) {
            throw new CantProceedException(String.join(" ", eligibilite.getMotifs()));
        }

        EnfantSubventionDTO enfant = eligibilite.getEnfants().stream()
                .filter(e -> e.getId().equals(enfantId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Cet enfant n'est pas éligible à la prestation."));

        if (enfant.isDejaBeneficiaire()) {
            throw new CantProceedException("Cet enfant a déjà bénéficié de cette subvention.");
        }
        if (enfant.isDemandeEnCours()) {
            throw new CantProceedException("Une demande est déjà en cours pour cet enfant.");
        }
        if (estVide(codeMassar) || !codeMassar.trim().matches("(?i)[A-Z]\\d{9}")) {
            throw new CantProceedException(
                    "Le code Massar doit comporter une lettre suivie de 9 chiffres.");
        }
        if (facture == null || facture.isEmpty()) {
            throw new CantProceedException("La facture est obligatoire.");
        }
        FileValidationUtil.validerFichierFactures(facture);

//        boolean attestationFournie = attestationScolarite != null && !attestationScolarite.isEmpty();
//        if (attestationFournie) {
//            FileValidationUtil.validerFichierFactures(attestationScolarite);
//        }
        Adherent adherent = adherentRepository.findAdherentByMatricule(matricule);
        if (adherent == null) {
            throw new ElementNotFoundException("Adhérent introuvable : " + matricule);
        }
        if (!isRibValide(adherent.getRib())) {
            throw new CantProceedException("Le RIB n'est pas valide.");
        }
        DemandeSubventionPc demande = new DemandeSubventionPc();
        demande.setMatricule(matricule);
        demande.setAnnee(param.getAnnee());
        demande.setMontant(param.getMontant());
        demande.setDateRef(param.dateCalculAge());
        demande.setNomAdherent(adherent.getNom_adherent());
        demande.setPrenomAdherent(adherent.getPrenom_adherent());
        demande.setActifRetraite(adherent.getPosition().getType());
        demande.setDateNaissance(adherent.getDate_naissance());
        demande.setDateRecrutement(adherent.getDate_entree());
        demande.setSituationFamille(adherent.getSituation_famille());
        demande.setGenre(adherent.getGenre());
        demande.setEchelle(Integer.valueOf(adherent.getEchelle()));
        demande.setDirection(adherent.getDirection());
        demande.setLieuTravail(adherent.getCode_lt());
        //demande.setRegion(adherent.getRegion());
        demande.setRib(adherent.getRib());

        demande.setEmail(valeurOu(coordonnees != null ? coordonnees.getEmail() : null, adherent.getEmail()));
        demande.setTelephone(valeurOu(coordonnees != null ? coordonnees.getTelephone() : null, adherent.getGsm()));
        demande.setAdresse(valeurOu(coordonnees != null ? coordonnees.getAdresse() : null, adherent.getAdresse()));
        demande.setEnfantId(enfant.getId());
        demande.setNomEnfant(enfant.getNom());
        demande.setPrenomEnfant(enfant.getPrenom());
        demande.setDateNaissanceEnfant(enfant.getDateNaissance());
        demande.setAgeEnfant(enfant.getAge());
        demande.setCodeMassar(codeMassar.trim().toUpperCase(Locale.ROOT));

        demande.setScanFacture(stocker(facture, matricule, "facture"));
        //demande.setScanAttestationScolarite(stocker(attestationScolarite, matricule, "attestation"));


        demande.setNumeroDossier(genererNumeroDossierSubvention(parametrageCourant()));
        if (demandeRepository.existsByNumeroDossier(demande.getNumeroDossier())) {
            throw new CantProceedException(
                    "Le numéro de dossier " + demande.getNumeroDossier() + " existe déjà, veuillez réessayer"
            );
        }
        parametrageCourant().setProchainNumero(parametrageCourant().getProchainNumero() + 1);
        parametrageRepository.save(parametrageCourant());
        tracer(demande, StatutSubventionPc.ENVOYE, null, "ADHERENT");
        demande = demandeRepository.save(demande);

        return new DemandeSubventionPcCreeeDTO(
                demande.getId(),
                demande.getNumeroDossier(),
                StatutSubventionPc.statutFrontOffice(demande.getDernierStatut()));
    }

    /**
     * Plafond de demandes et enveloppe budgétaire de l'exercice.
     */
/*
    private boolean plafondAtteint(ParametrageSubventionPc param) {
        long deposees = demandeRepository.countByAnneeAndDernierStatutNot(
                param.getAnnee(), StatutSubventionPc.REJETE_METIER);

        if (param.getNbMaxDemandes() != null && deposees >= param.getNbMaxDemandes()) {
            return true;
        }
        return param.getBudget() != null
                && param.getMontant() != null
                && (deposees + 1) * param.getMontant() > param.getBudget();
    }
*/
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String genererNumeroDossierSubvention(ParametrageSubventionPc parametrageSubventionPc) {
        Long numero = parametrageSubventionPc.getProchainNumero();
        String prefixe = parametrageSubventionPc.getPrefixe();

        return String.format("%s%05d", prefixe, numero);
    }

    private boolean plafondAtteint(ParametrageSubventionPc param) {
        long deposees = demandeRepository.countByAnneeAndDernierStatutNot(
                param.getAnnee(), StatutSubventionPc.REJETE_METIER);

        return param.getNbMaxDemandes() != null
                && deposees >= param.getNbMaxDemandes();
    }
    /* ------------------------------------------------------------------ */
    /* Rescan                                                              */
    /* ------------------------------------------------------------------ */

    @Override
    @Transactional
    public void rescanner(Long demandeId, MultipartFile facture
                          //, MultipartFile attestationScolarite
    )
            throws CantProceedException, ElementNotFoundException {
        DemandeSubventionPc demande = consulter(demandeId);

        if (!StatutSubventionPc.REJETE_NOUVEAU_SCAN.equals(demande.getDernierStatut())
                && !StatutSubventionPc.ENVOYE.equals(demande.getDernierStatut())) {
            throw new CantProceedException("Cette demande n'accepte pas de nouveau document.");
        }
        if ((facture == null || facture.isEmpty())
            //&& (attestationScolarite == null || attestationScolarite.isEmpty())
        ) {
            throw new CantProceedException("Aucun document n'a été transmis.");
        }

        if (facture != null && !facture.isEmpty()) {
            demande.setScanFacture(stocker(facture, demande.getMatricule(), "facture"));
        }
//        if (attestationScolarite != null && !attestationScolarite.isEmpty()) {
//            demande.setScanAttestationScolarite(
//                    stocker(attestationScolarite, demande.getMatricule(), "attestation"));
//        }

        demande.setDernierStatut(StatutSubventionPc.RESCAN);
        demandeRepository.save(demande);
        tracer(demande, StatutSubventionPc.RESCAN, null, "ADHERENT");
    }

    /* ------------------------------------------------------------------ */
    /* Consultation                                                        */
    /* ------------------------------------------------------------------ */

    @Override
    public List<DemandeSubventionPc> listerParMatricule(Integer matricule) {
        return demandeRepository.findByMatricule(matricule);
    }

    @Override
    public DemandeSubventionPc consulter(Long demandeId) throws ElementNotFoundException {
        return demandeRepository.findById(demandeId)
                .orElseThrow(() -> new IllegalStateException("Demande introuvable : " + demandeId));
    }

    /* ------------------------------------------------------------------ */
    /* Utilitaires                                                         */
    /* ------------------------------------------------------------------ */

    private void tracer(DemandeSubventionPc demande, String statut, String motif, String utilisateur) {
        HistoriqueDemandeSubventionPc h = new HistoriqueDemandeSubventionPc();
        h.setDemande(demande);
        h.setStatut(statut);
        h.setMotif(motif);
        h.setUtilisateur(utilisateur);
        historiqueRepository.save(h);
    }


    private String stocker(MultipartFile fichier, Integer matricule, String prefixe)
            throws CantProceedException {
        try {
            Path dossier = Paths.get(uploadDir, "subvention-pc", String.valueOf(matricule));
            Files.createDirectories(dossier);

            String original = fichier.getOriginalFilename() == null ? "" : fichier.getOriginalFilename();
            String extension = original.contains(".")
                    ? original.substring(original.lastIndexOf('.')) : "";
            String nom = prefixe + "_" + UUID.randomUUID() + extension;

            Files.copy(fichier.getInputStream(), dossier.resolve(nom),
                    StandardCopyOption.REPLACE_EXISTING);
            return nom;
        } catch (IOException e) {
            throw new CantProceedException("L'enregistrement du document a échoué.");
        }
    }

    private boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }


    private boolean isRibValide(String rib) {
        if (rib == null || rib.length() != 24) {
            return false;
        }

        // Vérifier que tous les caractères sont des chiffres
        if (!rib.matches("\\d+")) {
            return false;
        }

        try {
            // Extraire les différentes parties selon la formule Excel
            String partie1 = rib.substring(0, 3);   // AF11(1;3)
            String partie2 = rib.substring(3, 6);   // AF11(4;3)
            String partie3 = rib.substring(6, 10);  // AF11(7;4)
            String partie4 = rib.substring(10, 16); // AF11(11;6)
            String partie5 = rib.substring(16, 22); // AF11(17;6)
            String partie6 = rib.substring(22, 24); // Pour le calcul final

            // Appliquer la formule: =97-MOD(MOD(MOD(MOD(MOD(MOD(CNUM( STXT(AF11;1;3));97)*1000+CNUM(STXT(AF11;4;3));97)*10000+CNUM(STXT(AF11;7;4));97)*1000000+CNUM(STXT(AF11;11;6));97)*1000000+CNUM(STXT(AF11;17;6));97)*100;97)

            long resultat = Long.parseLong(partie1) % 97;
            resultat = (resultat * 1000 + Long.parseLong(partie2)) % 97;
            resultat = (resultat * 10000 + Long.parseLong(partie3)) % 97;
            resultat = (resultat * 1000000 + Long.parseLong(partie4)) % 97;
            resultat = (resultat * 1000000 + Long.parseLong(partie5)) % 97;
            resultat = (resultat * 100) % 97;

            long cleCalculee = 97 - resultat;
            long cleFournie = Long.parseLong(partie6);

            // Vérifier que la clé calculée correspond aux 2 derniers chiffres
            return cleCalculee == cleFournie;

        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String valeurOu(String valeur, String defaut) {
        return estVide(valeur) ? defaut : valeur;
    }
}