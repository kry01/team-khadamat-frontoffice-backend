package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.dto.ReservationHorsEteRequestDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Service
public class ReservationHorsEteServiceImpl implements ReservationHorsEteService {

    private final ReservationHorsEteRepository reservationRepository;
    private final AppartementRepository appartementRepository;
    private final DossierEstivageHorsEteRepository dossierRepository;
    private final ReservationHorsEteValidationService validationService;
    private final HistoriqueDossierEstivageHorsEteRepository historiqueRepository;
    private final EmailService emailService;
    private final AdherentRepository adherentRepository;

    @Value("${reservation.montant.min}")
    private double montantMin;

    public ReservationHorsEteServiceImpl(
            ReservationHorsEteRepository reservationRepository,
            AppartementRepository appartementRepository,
            DossierEstivageHorsEteRepository dossierRepository, ReservationHorsEteValidationService validationService, HistoriqueDossierEstivageHorsEteRepository historiqueRepository, EmailService emailService, AdherentRepository adherentRepository) {
        this.reservationRepository = reservationRepository;
        this.appartementRepository = appartementRepository;
        this.dossierRepository = dossierRepository;
        this.validationService = validationService;
        this.historiqueRepository = historiqueRepository;
        this.emailService = emailService;
        this.adherentRepository = adherentRepository;
    }

    // Créer une réservation
    @Transactional
    @Override
    public ReservationHorsEte createReservation(ReservationHorsEteRequestDTO requestDTO)
            throws ElementNotFoundException, CantProceedException {

        DossierEstivageHorsEte dossier = dossierRepository.findById(requestDTO.getDossierId())
                .orElseThrow(() -> new ElementNotFoundException("Dossier non trouvé"));

        Appartement appartement = appartementRepository.findById(requestDTO.getAppartementId())
                .orElseThrow(() -> new ElementNotFoundException("Appartement non trouvé"));

        if (appartement.getNbPlaces() != requestDTO.getNbPlaces()) {
            throw new CantProceedException("Le nombre de places ne correspond pas à l'appartement");
        }
        if(requestDTO.getMontantTotal()<=0){
            throw new CantProceedException("Montant insuffisant, vous ne pouvez pas procéder au procéder.");
        }
        if(requestDTO.getMontantTotal()<montantMin){
            throw new CantProceedException("Montant insuffisant.");
        }

        EstivagePrestation prestation = dossier.getEstivagePrestation();
        validationService.validerDates(requestDTO.getDateEntree(), requestDTO.getDateDepart(), prestation);

        boolean disponible = reservationRepository.isAppartementDisponible(
                requestDTO.getAppartementId(), requestDTO.getDateEntree(), requestDTO.getDateDepart());
        if (!disponible) {
            throw new CantProceedException("L'appartement n'est pas disponible pour ces dates");
        }

        boolean estRetraite = "ret".equalsIgnoreCase(dossier.getActifRetraite());
        double montantSejour = validationService.calculerMontantSejour(
                appartement.getPrix2(),
                validationService.toLocalDate(requestDTO.getDateEntree()),
                validationService.toLocalDate(requestDTO.getDateDepart()),
                estRetraite,
                prestation.getPourcentDiminutionRet()
        );

        double montantNettoyage = Boolean.TRUE.equals(requestDTO.getServiceNettoyage())
                ? (requestDTO.getMontantServiceNettoyage() != null ? requestDTO.getMontantServiceNettoyage() : 0.0)
                : 0.0;

        ReservationHorsEte reservation = new ReservationHorsEte();
        reservation.setDossierId(requestDTO.getDossierId());
        reservation.setAppartementId(requestDTO.getAppartementId());
        reservation.setDateEntree(requestDTO.getDateEntree());
        reservation.setDateDepart(requestDTO.getDateDepart());
        reservation.setNbPlaces(requestDTO.getNbPlaces());
        reservation.setPrixNuitee(appartement.getPrix2());
        reservation.setServiceNettoyage(requestDTO.getServiceNettoyage());
        reservation.setMontantServiceNettoyage(montantNettoyage);
        reservation.setMontantTotal(montantSejour + montantNettoyage);
        reservation.setStatut(ReservationHorsEte.StatutReservation.EN_COURS);
        reservation.setDateReservation(requestDTO.getDateReservation() != null ?
                requestDTO.getDateReservation() : new Date());

        ReservationHorsEte saved= reservationRepository.save(reservation);

        if(!Objects.equals(saved.getMontantTotal(), dossier.getMontantTotal())){
            marquerNonPayee(saved.getId(),"Montants incohérent : dossier ("+dossier.getMontantTotal()+"( vs  réservation ("+saved.getMontantTotal()+").");
            throw new CantProceedException("Erreur signalé dans le montant de la réservation.");
        }
        return saved;
    }

    // Récupérer une réservation par ID
    @Override
    public ReservationHorsEte getReservationById(Long id) throws ElementNotFoundException {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));
    }

    // Récupérer les réservations d'un dossier
    @Override
    public List<ReservationHorsEte> getReservationsByDossier(Long dossierId) {
        return reservationRepository.findByDossierId(dossierId);
    }

    // Récupérer les réservations d'un appartement
    @Override
    public List<ReservationHorsEte> getReservationsByAppartement(Long appartementId) {
        return reservationRepository.findByAppartementId(appartementId);
    }

    // Vérifier la disponibilité
    @Override
    public boolean checkDisponibilite(Long appartementId, Date dateEntree, Date dateDepart) {
        return reservationRepository.isAppartementDisponible(appartementId, dateEntree, dateDepart);
    }

    // Marquer comme payée
    @Override
    @Transactional
    public ReservationHorsEte marquerPayee(Long reservationId, String referencePaiement)
            throws ElementNotFoundException, CantProceedException {

        ReservationHorsEte reservation = reservationRepository.findByIdWithLock(reservationId)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        if (reservation.getStatut() == ReservationHorsEte.StatutReservation.PAYEE) {
            throw new CantProceedException("Cette réservation est déjà payée");
        }
        if (reservation.getStatut() == ReservationHorsEte.StatutReservation.NON_PAYEE) {
            throw new CantProceedException("Cette réservation est déjà non payée");
        }

        if (reservation.getStatut() == ReservationHorsEte.StatutReservation.ANNULEE) {
            throw new CantProceedException("Cette réservation a été annulée");
        }

        reservation.setStatut(ReservationHorsEte.StatutReservation.PAYEE);
        reservation.setReferencePaiement(referencePaiement);
        reservation.setDatePaiement(new Date());
        DossierEstivageHorsEte dossierEstivageHorsEte = dossierRepository.findById(reservation.getDossierId()).get();
        dossierEstivageHorsEte.setDernierStatut("PAYE");
        dossierEstivageHorsEte = dossierRepository.save(dossierEstivageHorsEte);
        HistoriqueDossierEstivageHorsEte historique = new HistoriqueDossierEstivageHorsEte();
        historique.setDossier(dossierEstivageHorsEte);
        historique.setNumeroDossier(dossierEstivageHorsEte.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(dossierEstivageHorsEte.getDernierStatut());
        historique.setDetail("Paiement effectué avec succès");
        historiqueRepository.save(historique);
        System.out.println("Réservation payée");
        Appartement apt = appartementRepository.findById(reservation.getAppartementId()).get();
        ReservationHorsEte savedReservation = reservationRepository.save(reservation);
        CentreEstivage centre = apt.getCentreEstivage();
        Adherent adherent=adherentRepository.findAdherentByMatricule(dossierEstivageHorsEte.getMatricule());
        String mmeMr=adherent.getGenre().equalsIgnoreCase("M")?"Mr. ": adherent.getGenre().equalsIgnoreCase("F")? "Mme. " : "";
        emailService.sendPaiementConfirmationHorsEte(
                dossierEstivageHorsEte.getEmail(),
                mmeMr,
                dossierEstivageHorsEte.getNomPrenom(),
                dossierEstivageHorsEte.getNumeroDossier(),
                dossierEstivageHorsEte.getMatricule().toString(),
                savedReservation.getReferencePaiement(),
                BigDecimal.valueOf(savedReservation.getMontantTotal()),
                LocalDateTime.now(),
                apt.getNumeroAppartement(),
                centre.getNom(),
                centre.getTypeLogement(),
                centre.getVille(),
                dossierEstivageHorsEte.getDateEntree().toString(),
                dossierEstivageHorsEte.getDateDepart().toString(),
                savedReservation.getServiceNettoyage(),
                savedReservation.getMontantServiceNettoyage()
        );
        if (centre.getEmailGerant() != null && !centre.getEmailGerant().isEmpty()) {
            emailService.sendNotificationGestionnaire(
                    centre.getEmailGerant(),
                    centre.getNomGerant(),
                    centre.getNom(),
                    dossierEstivageHorsEte.getNumeroDossier(),
                    dossierEstivageHorsEte.getNomPrenom(),
                    dossierEstivageHorsEte.getMatricule().toString(),
                    dossierEstivageHorsEte.getTelephone(),
                    dossierEstivageHorsEte.getEmail(),
                    apt.getNumeroAppartement(),
                    apt.getNbPlaces(),
                    dossierEstivageHorsEte.getDateEntree().toString(),
                    dossierEstivageHorsEte.getDateDepart().toString(),
                    dossierEstivageHorsEte.getServiceNettoyage()

            );
        }

        return savedReservation;
    }

    @Transactional
    public void marquerNonPayee(Long id, String motif) throws ElementNotFoundException, CantProceedException {
        ReservationHorsEte reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        if (reservation.getStatut() == ReservationHorsEte.StatutReservation.PAYEE) {
            throw new CantProceedException("Impossible d'annuler une réservation déjà payée");
        }
        Appartement apt = appartementRepository.findById(reservation.getAppartementId()).get();
        CentreEstivage centre = apt.getCentreEstivage();
        reservation.setStatut(ReservationHorsEte.StatutReservation.NON_PAYEE);
        ReservationHorsEte updated = reservationRepository.save(reservation);
        DossierEstivageHorsEte dossierEstivageHorsEte = dossierRepository.findById(reservation.getDossierId()).orElseThrow(() -> new ElementNotFoundException("Aucun dossier trouvé pour cette réservation."));
        dossierEstivageHorsEte.setDernierStatut("NON_PAYE");
        dossierEstivageHorsEte = dossierRepository.save(dossierEstivageHorsEte);
        HistoriqueDossierEstivageHorsEte historique = new HistoriqueDossierEstivageHorsEte();
        historique.setDossier(dossierEstivageHorsEte);
        historique.setNumeroDossier(dossierEstivageHorsEte.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(dossierEstivageHorsEte.getDernierStatut());
        historique.setDetail(motif);
        historiqueRepository.save(historique);
        System.out.println("Réservation non payée");
        Adherent adherent=adherentRepository.findAdherentByMatricule(dossierEstivageHorsEte.getMatricule());
        String mmeMr=adherent.getGenre().equalsIgnoreCase("M")?"Mr. ": adherent.getGenre().equalsIgnoreCase("F")? "Mme. " : "";

        reservationRepository.save(updated);

        emailService.sendEchecPaiementHorsEte(dossierEstivageHorsEte.getEmail(),
                mmeMr,
                dossierEstivageHorsEte.getNomPrenom(),
                dossierEstivageHorsEte.getNumeroDossier(),
                dossierEstivageHorsEte.getMatricule().toString(),
                centre.getNom(),
                apt.getNumeroAppartement(),
                dossierEstivageHorsEte.getDateEntree().toString(),
                dossierEstivageHorsEte.getDateDepart().toString(),
                BigDecimal.valueOf(dossierEstivageHorsEte.getMontantTotal())
                );
    }


    // Marquer comme en cours
    @Override
    @Transactional
    public ReservationHorsEte marquerEnCours(Long reservationId)
            throws ElementNotFoundException {

        ReservationHorsEte reservation = reservationRepository.findByIdWithLock(reservationId)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        reservation.setStatut(ReservationHorsEte.StatutReservation.EN_COURS);
        return reservationRepository.save(reservation);
    }

    // Annuler une réservation
    @Override
    @Transactional
    public ReservationHorsEte annulerReservation(Long reservationId)
            throws ElementNotFoundException, CantProceedException {

        ReservationHorsEte reservation = reservationRepository.findByIdWithLock(reservationId)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        if (reservation.getStatut() == ReservationHorsEte.StatutReservation.PAYEE) {
            throw new CantProceedException("Une réservation payée ne peut pas être annulée");
        }

        reservation.setStatut(ReservationHorsEte.StatutReservation.ANNULEE);
        return reservationRepository.save(reservation);
    }

    // Récupérer les réservations payées par centre
    @Override
    public List<ReservationHorsEte> getReservationsPayeesByCentre(Long centreId) {
        return reservationRepository.findPayeesByCentreId(centreId);
    }

    // Récupérer les réservations par statut
    @Override
    public List<ReservationHorsEte> getReservationsByStatut(ReservationHorsEte.StatutReservation statut) {
        return reservationRepository.findByStatut(statut);
    }
}