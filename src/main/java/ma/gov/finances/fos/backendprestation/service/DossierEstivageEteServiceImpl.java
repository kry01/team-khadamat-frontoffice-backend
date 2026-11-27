package ma.gov.finances.fos.backendprestation.service;

import lombok.extern.slf4j.Slf4j;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.*;
import org.springframework.transaction.annotation.Transactional;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@Slf4j
public class DossierEstivageEteServiceImpl implements DossierEstivageEteService {
    private final DossierEstivageEteRepository dossierEstivageEteRepository;
    private final EstivagePrestationRepository estivagePrestationRepository;
    private final AdherentServiceImpl adherentService;
    private final ScoreCalculatorService scoreCalculatorService;
    private final SituationAdherentRepository situationAdherentRepository;
    private final HistoriqueDossierEstivageEteRepository historiqueDossierEstivageRepository;
    private final BeneficeEstivageRepository beneficeEstivageRepository;

    public DossierEstivageEteServiceImpl(DossierEstivageEteRepository dossierEstivageEteRepository, EstivagePrestationRepository estivagePrestationRepository, AdherentServiceImpl adherentService, ScoreCalculatorService scoreCalculatorService, SituationAdherentRepository situationAdherentRepository, HistoriqueDossierEstivageEteRepository historiqueDossierEstivageRepository, BeneficeEstivageRepository beneficeEstivageRepository) {
        this.dossierEstivageEteRepository = dossierEstivageEteRepository;
        this.estivagePrestationRepository = estivagePrestationRepository;
        this.adherentService = adherentService;
        this.scoreCalculatorService = scoreCalculatorService;
        this.situationAdherentRepository = situationAdherentRepository;
        this.historiqueDossierEstivageRepository = historiqueDossierEstivageRepository;
        this.beneficeEstivageRepository = beneficeEstivageRepository;
    }

    @Override
    public List<DossierEstivageEte> getAllDossierEstivageEtes() {
        return dossierEstivageEteRepository.findAll();
    }

    @Override
    public DossierEstivageEte getDossierEstivageEteById(Long id) throws ElementNotFoundException {
        return dossierEstivageEteRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Aucun dossierEstivageEte trouvé pour ID " + id));
    }

    @Override
    public DossierEstivageEte updateDossierEstivageEte(Long id, DossierEstivageEte dossierEstivageEte) throws ElementNotFoundException {
        DossierEstivageEte dossierEstivageEte1 = dossierEstivageEteRepository.findById(id).orElseThrow(() -> new ElementNotFoundException("Aucun dossierEstivageEte trouvé"));
        dossierEstivageEte.setId(dossierEstivageEte1.getId());

        if (!(dossierEstivageEte1.getDernierStatut().equals(dossierEstivageEte.getDernierStatut()))) {
            HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
            historique.setDossier(dossierEstivageEte);
            historique.setNumeroDossier(dossierEstivageEte.getNumeroDossier());
            historique.setDateModif(new Date());
            historique.setStatut(dossierEstivageEte.getDernierStatut());
            historiqueDossierEstivageRepository.save(historique);
        }
        return dossierEstivageEteRepository.save(dossierEstivageEte);
    }

    private boolean estRetraite(Integer matricule) {
        Adherent adherent = adherentService.getAdherentByNumPpr(matricule);
        return (adherent.getPosition().getType().equalsIgnoreCase("ret") ||
                adherent.getPosition().getType().equalsIgnoreCase("dcd"))
                && adherent.getPosition().isDroit();
    }

    private boolean estDCD(Integer matricule) {
        Adherent adherent = adherentService.getAdherentByNumPpr(matricule);
        return (adherent.getPosition().getType().equalsIgnoreCase("dcd")
                && adherent.getPosition().isDroit());
    }

//    private VerificationResult verifierEligibiliteRetraite(Integer matricule, int anneeEnCours) {
//        VerificationResult result = new VerificationResult();
//
//        if (!estRetraite(matricule)) {
//            result.setEligible(true);
//            result.setMessage("Non retraité, pas de restriction");
//            return result;
//        }
//
//        List<BeneficeEstivage> benefices = beneficeEstivageRepository.findBeneficeEstivagesByMatricule(matricule);
//
//        if (benefices.isEmpty()) {
//            result.setEligible(true);
//            result.setMessage("Jamais bénéficié, éligible");
//            return result;
//        }
//
//        Integer derniereAnneeBenefice = benefices.stream()
//                .map(BeneficeEstivage::getAnnee)
//                .max(Integer::compareTo)
//                .orElse(null);
//
//        if (derniereAnneeBenefice == null) {
//            result.setEligible(true);
//            result.setMessage("Information manquante, éligible par défaut");
//            return result;
//        }
//
//        boolean eligible = derniereAnneeBenefice < anneeEnCours - 3;
//
//        if (eligible) {
//            result.setEligible(true);
//            result.setMessage("Dernier bénéfice en " + derniereAnneeBenefice + ", éligible");
//        } else {
//            result.setEligible(false);
//            result.setMessage("A déjà bénéficié en " + derniereAnneeBenefice +
//                    ". Les retraités doivent attendre 3 ans entre deux bénéfices. " +
//                    "Prochaine année éligible: " + (derniereAnneeBenefice + 4));
//        }
//
//        result.setDerniereAnneeBenefice(derniereAnneeBenefice);
//        return result;
//    }

    @Override
    @Transactional
    public DossierEstivageEte saveDossierEstivageEte(DossierEstivageEte dossierEstivageEte) throws ElementNotFoundException, CantProceedException {
        // 1. Validation préalable
        if (dossierEstivageEte.getEstivagePrestation() == null || dossierEstivageEte.getEstivagePrestation().getId() == null) {
            throw new ElementNotFoundException("Une prestation doit être associé au dossier");
        }

        Adherent adherent = adherentService.getAdherentByNumPpr(dossierEstivageEte.getMatricule());
        Adherent adherent2 = adherentService.getAdherentById(Long.valueOf(dossierEstivageEte.getAdherentId()));
        if (adherent2 != adherent) {
            throw new CantProceedException(" ID et matricule ne concerne pas le même adhérent.");
        }
        EstivagePrestation estivagePrestation = estivagePrestationRepository.findByIdWithLock(dossierEstivageEte.getEstivagePrestation().getId())
                .orElseThrow(() -> new ElementNotFoundException("prestation non trouvé"));

        LocalDate ref = estivagePrestation.getDateRef();
        dossierEstivageEte.setDateRef(estivagePrestation.getDateRef());

        // Vérifications de base
        if (!adherent.getPosition().isDroit() || adherent.getDirection().equalsIgnoreCase("douanes")) {
            throw new CantProceedException("Vous n'avez pas le droit");
        } else if (adherentService.adherentAvecImpayes(adherent.getMatricule())) {
            throw new CantProceedException("Vous avez des impayés");
        } else if (dossierActifsByAdherent(adherent)) {
            throw new CantProceedException("Vous avez déjà une demande en cours");
        }

        // ** VÉRIFICATION DU RIB (sauf pour les DCD) **
        if (!"dcd".equalsIgnoreCase(adherent.getPosition().getType())) {
            String rib = dossierEstivageEte.getRib(); // Assurez-vous que votre entité a un champ rib
            if (rib == null || rib.trim().isEmpty()) {
                throw new ElementNotFoundException("Le RIB est obligatoire pour les adhérents non décédés");
            }

            if (!isRibValide(rib)) {
                throw new CantProceedException("Le RIB saisi n'est pas valide. Veuillez vérifier le numéro de compte.");
            }
        }

        // ** NOUVELLE VÉRIFICATION POUR LES RETRAITÉS **
//        int anneeEnCours = ref.getYear();
//        VerificationResult verificationRetraite = verifierEligibiliteRetraite(adherent.getMatricule(), anneeEnCours);
//
//        if (!verificationRetraite.isEligible()) {
//            throw new ElementNotFoundException(verificationRetraite.getMessage());
//        }

        // Suite du traitement...
        if (!estDCD(adherent.getMatricule())) {
            double anciennete = ChronoUnit.DAYS.between(adherent.getDate_entree(), ref) / 365.25;
            dossierEstivageEte.setAnciennete(anciennete);
        }

        if (estDCD(adherent.getMatricule())) {
            dossierEstivageEte.setAge(estivagePrestation.getAgeAyd());
        } else {
            double age = ChronoUnit.DAYS.between(adherent.getDate_naissance(), ref) / 365.25;
            dossierEstivageEte.setAge(age);
        }

        dossierEstivageEte.setNomPrenom(adherent.getNom_prenom_adherent());
        dossierEstivageEte.setNom(adherent.getNom_adherent());
        dossierEstivageEte.setPrenom(adherent.getPrenom_adherent());

        SituationAdherent situationAdherent = situationAdherentRepository.findSituationAdherentByMatricule(adherent.getMatricule());
        dossierEstivageEte.setNbEnfants(situationAdherent.getNbrEnfants());
        dossierEstivageEte.setDateNaissance(adherent.getDate_naissance());
        dossierEstivageEte.setDateRecrutement(adherent.getDate_entree());

        String numeroDossier = genererNumeroDossierEstivageEteUnique(estivagePrestation);
        dossierEstivageEte.setNumeroDossier(numeroDossier);

        PositionAdherent positionAdherent = adherent.getPosition();
        if (estRetraite(adherent.getMatricule())) {
            dossierEstivageEte.setActifRetraite(positionAdherent.getType());
        } else dossierEstivageEte.setActifRetraite("act");

        if (dossierEstivageEteRepository.existsByNumeroDossier(numeroDossier)) {
            throw new CantProceedException(
                    "Le numéro de dossier " + numeroDossier + " existe déjà, veuillez réessayer"
            );
        }
        estivagePrestation.setProchainNumero(estivagePrestation.getProchainNumero() + 1L);
        estivagePrestationRepository.save(estivagePrestation);

        dossierEstivageEte.setDateCreation(new Date());

        if (dossierEstivageEte.getDernierStatut() == null || dossierEstivageEte.getDernierStatut().isEmpty() || !dossierEstivageEte.getDernierStatut().equalsIgnoreCase("ENVOYE")) {
            dossierEstivageEte.setDernierStatut("ENVOYE");
        }



        dossierEstivageEte.setScore(scoreCalculatorService.calculerScore(dossierEstivageEte, estivagePrestation));
        dossierEstivageEte.setDernierStatut("ENVOYE");
        dossierEstivageEte.setEmailResultatEnvoye(false);
        dossierEstivageEte.setDateEmailResultat(null);
        dossierEstivageEte.setExtourne(false);
        // Sauvegarder le dossier
        DossierEstivageEte savedDossier = dossierEstivageEteRepository.save(dossierEstivageEte);

        // Créer l'historique
        HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
        historique.setDossier(savedDossier);
        historique.setNumeroDossier(savedDossier.getNumeroDossier());
        historique.setDateModif(savedDossier.getDateCreation());
        historique.setStatut(savedDossier.getDernierStatut());
        historique.setDetail("Création de dossier");
        historique.setAuteur("Adhérent");
        historiqueDossierEstivageRepository.save(historique);
        return savedDossier;
    }

    /**
     * Valide un RIB selon la formule Excel fournie
     * Format attendu: 24 caractères (3+3+4+6+6+2)
     */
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

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String genererNumeroDossierEstivageEteUnique(EstivagePrestation centreEstivagePrestation) {
        Long numero = centreEstivagePrestation.getProchainNumero();
        String prefixe = centreEstivagePrestation.getCodePrefixe();

        return String.format("%s%05d", prefixe, numero);
    }

    @Override
    public void deleteDossierEstivageEteById(Long id) {
        dossierEstivageEteRepository.deleteById(id);
    }

    @Override
    public List<DossierEstivageEte> getDossierEstivageEtesByAdherent(Integer matricule) {
        return dossierEstivageEteRepository.findDossierEstivageEtesByMatricule(matricule);
    }

    @Override
    public Map<String, Object> calculerStatsBenefices(Integer matricule) {
        SituationAdherent situationAdherent = situationAdherentRepository.findSituationAdherentByMatricule(matricule);
        Integer nbr_enfants = situationAdherent.getNbrEnfants();

        // Récupérer tous les bénéfices de l'adhérent depuis la nouvelle table
        List<BeneficeEstivage> benefices = beneficeEstivageRepository.findBeneficeEstivagesByMatricule(matricule);

        int nombreBenefices = benefices.size();

        // Trouver la dernière année de bénéfice
        Integer derniereAnnee = benefices.stream()
                .map(BeneficeEstivage::getAnnee)
                .max(Integer::compareTo)
                .orElse(null);

        // Préparer la réponse
        Map<String, Object> stats = new HashMap<>();
        stats.put("nbBenefice", nombreBenefices);
        stats.put("anneeDernierBenefice", derniereAnnee);
        stats.put("aJamaisBeneficie", nombreBenefices > 0);
        stats.put("nbEnfants", nbr_enfants);

        // Ajouter le détail des années si demandé
        List<Integer> anneesBenefice = benefices.stream()
                .map(BeneficeEstivage::getAnnee)
                .sorted()
                .collect(Collectors.toList());
        stats.put("anneesBenefice", anneesBenefice);

        return stats;
    }

    @Override
    public DossierEstivageEte refuserDossierById(Long id, String motif) throws ElementNotFoundException {
        DossierEstivageEte dossierEstivageEte = getDossierEstivageEteById(id);
        dossierEstivageEte.setDernierStatut("REJETE_AVANT_SELECTION");
        dossierEstivageEte.setMotif(motif);
        DossierEstivageEte savedDossier = dossierEstivageEteRepository.save(dossierEstivageEte);
        HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
        historique.setDossier(savedDossier);
        historique.setNumeroDossier(savedDossier.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(savedDossier.getDernierStatut());
        historique.setDetail(dossierEstivageEte.getMotif());
        historiqueDossierEstivageRepository.save(historique);
        return savedDossier;
    }

    private boolean dossierActifsByAdherent(Adherent adherent) {
        List<DossierEstivageEte> dossiersAnciens = getDossierEstivageEtesByAdherent(adherent.getMatricule());

        // Récupérer l'année courante
        int anneeCourante = java.time.Year.now().getValue();

        // Vérifier s'il y a une demande en cours (statut différent de TERMINE, ANNULE, REJETE)
        boolean demandeEnCours = dossiersAnciens.stream()
                .anyMatch(d -> {
                    String dernierStatut = d.getDernierStatut(); // ou getStatut() selon votre modèle
                    return !"TERMINE".equals(dernierStatut) &&
                            !"ANNULE".equals(dernierStatut) &&
                            !"VIRE".equals(dernierStatut) &&
                            !"PAYE".equals(dernierStatut) &&
                            !"REJETE_AVANT_SELECTION".equals(dernierStatut) &&
                            !"REJETE".equals(dernierStatut) &&
                            !"REJETE_ADHERENT".equals(dernierStatut) &&
                            !"REJETE_APRES_SELECTION".equals(dernierStatut) &&
                            !"REJET_DEFINITIF".equalsIgnoreCase(dernierStatut);
                });

        // Vérifier s'il a déjà bénéficié cette année
        boolean dejaBeneficieCetteAnnee = dossiersAnciens.stream()
                .anyMatch(d ->
                        d.getAnnee() == anneeCourante &&
                                !"ANNULE".equals(d.getDernierStatut()) &&
                                !"REJETE_AVANT_SELECTION".equals(d.getDernierStatut()) &&
                                !"REJETE".equals(d.getDernierStatut()) &&
                                !"REJETE_ADHERENT".equals(d.getDernierStatut()) &&
                                !"REJETE_APRES_SELECTION".equals(d.getDernierStatut()) &&
                                !"REJET_DEFINITIF".equalsIgnoreCase(d.getDernierStatut())
                );

        return demandeEnCours || dejaBeneficieCetteAnnee;
    }

    @Override
    public DossierEstivageEte annulerDossierPourAdherentById(Long id, String motif) throws CantProceedException, ElementNotFoundException {
        DossierEstivageEte dossierEstivageEte = getDossierEstivageEteById(id);
        List<DossierEstivageEte> dossierEstivageEtes = dossierEstivageEteRepository.findByAnneeAndDernierStatutIn(dossierEstivageEte.getAnnee(), Collections.singletonList("REJETE_ADHERENT"));
        if (dossierEstivageEte.getEstivagePrestation().getMaxRejetAdherent() <= dossierEstivageEtes.size()) {
            throw new CantProceedException("Impossible de rejeter ce dossier, maximum atteint.");
        }
        dossierEstivageEte.setDernierStatut("REJETE_ADHERENT");
        dossierEstivageEte.setMotif(motif);
        DossierEstivageEte savedDossier = dossierEstivageEteRepository.save(dossierEstivageEte);
        HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
        historique.setDossier(savedDossier);
        historique.setNumeroDossier(savedDossier.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(savedDossier.getDernierStatut());
        historique.setDetail(dossierEstivageEte.getMotif());
        historiqueDossierEstivageRepository.save(historique);
        return savedDossier;
    }

    @Override
    public DossierEstivageEte viserDossier(Long id) throws ElementNotFoundException {
        DossierEstivageEte dossierEstivageEte = getDossierEstivageEteById(id);
        dossierEstivageEte.setDernierStatut("VISE");
        DossierEstivageEte savedDossier = dossierEstivageEteRepository.save(dossierEstivageEte);
        HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
        historique.setDossier(savedDossier);
        historique.setNumeroDossier(savedDossier.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(savedDossier.getDernierStatut());
        historique.setDetail("Dossier visé");
        historiqueDossierEstivageRepository.save(historique);
        return savedDossier;
    }

    @Override
    public DossierEstivageEte getDossierByNumeroDossier(String numero) {

        return dossierEstivageEteRepository.findDossierEstivageEteByNumeroDossier(numero);
    }
}
