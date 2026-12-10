package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Service
public class DossierEstivageHorsEteServiceImpl implements DossierEstivageHorsEteService {

    private final DossierEstivageHorsEteRepository repository;
    private final EstivagePrestationRepository estivagePrestationRepository;
    private final AdherentServiceImpl adherentService;
    private final HistoriqueDossierEstivageHorsEteRepository historiqueRepository;

    private final AppartementRepository appartementRepository;

    public DossierEstivageHorsEteServiceImpl(DossierEstivageHorsEteRepository repository, EstivagePrestationRepository estivagePrestationRepository, AdherentServiceImpl adherentService, HistoriqueDossierEstivageHorsEteRepository historiqueRepository, AppartementRepository appartementRepository) {
        this.repository = repository;
        this.estivagePrestationRepository = estivagePrestationRepository;
        this.adherentService = adherentService;
        this.historiqueRepository = historiqueRepository;
        this.appartementRepository = appartementRepository;
    }

    @Override
    public DossierEstivageHorsEte getDossierEstivageHorsEteById(Long id) throws ElementNotFoundException {
        return repository.findById(id).orElseThrow(() -> new ElementNotFoundException("Aucun dossier trouvé !"));
    }

    @Override
    public DossierEstivageHorsEte getDossierEstivageHorsEteByNumeroDossier(String numero) {
        return repository.findDossierEstivageHorsEteByNumeroDossier(numero);
    }

    @Override
    public List<DossierEstivageHorsEte> getDossiersEstivageHorsEteByMatricule(Integer matricule) {
        return repository.findDossierEstivageHorsEtesByMatricule(matricule);
    }

    @Override
    @Transactional
    public DossierEstivageHorsEte createDossierEstivageHorsEte(
            DossierEstivageHorsEte dossierEstivageHorsEte)
            throws ElementNotFoundException, CantProceedException {

        // Vérification de la prestation
        if (dossierEstivageHorsEte.getEstivagePrestation() == null
                || dossierEstivageHorsEte.getEstivagePrestation().getId() == null) {
            throw new ElementNotFoundException("Une prestation doit être associée au dossier.");
        }

        // Vérification de l'adhérent
        Adherent adherent = adherentService.getAdherentByNumPpr(
                dossierEstivageHorsEte.getMatricule());

        Adherent adherentById = adherentService.getAdherentById(
                Long.valueOf(dossierEstivageHorsEte.getAdherentId()));

        if (!adherent.getId().equals(adherentById.getId())) {
            throw new CantProceedException("L'ID et le matricule ne concernent pas le même adhérent.");
        }if (!adherent.getPosition().isDroit() || adherent.getDirection().equalsIgnoreCase("douanes")) {
            throw new CantProceedException("Vous n'avez pas le droit");
        } else if (adherentService.adherentAvecImpayes(adherent.getMatricule())) {
            throw new CantProceedException("Vous avez des impayés");
        }

        Appartement appartement=appartementRepository.findById(dossierEstivageHorsEte.getAppartementId())
                .orElseThrow(()-> new ElementNotFoundException("Appartement introuvable."));
        if(!Objects.equals(appartement.getCentreEstivage().getId(), dossierEstivageHorsEte.getCentreId())){
            throw new CantProceedException("L'appartement choisi n'appartient pas au centre sémectionné.");
        }

        // Récupération de la prestation avec verrou
        EstivagePrestation prestation = estivagePrestationRepository
                .findByIdWithLock(dossierEstivageHorsEte.getEstivagePrestation().getId())
                .orElseThrow(() -> new ElementNotFoundException("Prestation introuvable."));

        // Vérification des droits
        if (!adherent.getPosition().isDroit()
                || "douanes".equalsIgnoreCase(adherent.getDirection())) {
            throw new CantProceedException("Vous n'avez pas le droit de bénéficier de cette prestation.");
        }

        if (repository.findDossierEstivageHorsEtesByMatricule(adherent.getMatricule())
                .stream()
                .anyMatch(dossier -> "ENVOYE".equalsIgnoreCase(dossier.getDernierStatut()))){
                throw new CantProceedException("Vous avez déjà une réservation en cours. Veuillez attendre la fin du traitement de votre demande actuelle avant d'en soumettre une nouvelle.");
        }

        // Génération du numéro de dossier
        String numeroDossier = genererNumeroDossierEstivageHorsEteUnique(prestation);

        // Initialisation des informations du dossier
        dossierEstivageHorsEte.setNumeroDossier(numeroDossier);
        dossierEstivageHorsEte.setDateCreation(new Date());
        dossierEstivageHorsEte.setDernierStatut("ENVOYE");
        dossierEstivageHorsEte.setAnnee(Calendar.getInstance().get(Calendar.YEAR));

        dossierEstivageHorsEte.setNom(adherent.getNom_adherent());
        dossierEstivageHorsEte.setPrenom(adherent.getPrenom_adherent());
        dossierEstivageHorsEte.setNomPrenom(adherent.getNom_prenom_adherent());
        dossierEstivageHorsEte.setTelephone(adherent.getGsm());
        dossierEstivageHorsEte.setEmail(adherent.getEmail());
        dossierEstivageHorsEte.setActifRetraite(adherent.getPosition().getType());

        dossierEstivageHorsEte.setEstivagePrestation(prestation);
        dossierEstivageHorsEte.setDirection(adherent.getDirection());
        dossierEstivageHorsEte.setPosition(adherent.getPosition().getPos());
        dossierEstivageHorsEte.setEchelle(Integer.valueOf(adherent.getEchelle()));
        dossierEstivageHorsEte.setEchelon(Integer.valueOf(adherent.getEchelon()));
        //dossierEstivageHorsEte.setRegion(adherent.getRegion());
        // Sauvegarde
        DossierEstivageHorsEte savedDossier = repository.save(dossierEstivageHorsEte);
        // Créer l'historique
        HistoriqueDossierEstivageHorsEte historique = new HistoriqueDossierEstivageHorsEte();
        historique.setDossier(savedDossier);
        historique.setNumeroDossier(savedDossier.getNumeroDossier());
        historique.setDateModif(savedDossier.getDateCreation());
        historique.setStatut(savedDossier.getDernierStatut());
        historique.setDetail("Création de dossier");
        historiqueRepository.save(historique);

        return savedDossier;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String genererNumeroDossierEstivageHorsEteUnique(EstivagePrestation prestation) {
        Long numero = prestation.getProchainNumero();
        String prefixe = prestation.getCodePrefixe();
        prestation.setProchainNumero(numero + 1);
        estivagePrestationRepository.save(prestation);
        return String.format("%s%05d", prefixe, numero);
    }
}
