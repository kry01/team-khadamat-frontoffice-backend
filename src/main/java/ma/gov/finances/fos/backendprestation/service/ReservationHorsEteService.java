package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.dto.ReservationHorsEteRequestDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.ReservationHorsEte;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

public interface ReservationHorsEteService {

    @Transactional
    ReservationHorsEte createReservation(ReservationHorsEteRequestDTO requestDTO)
            throws ElementNotFoundException, CantProceedException;

    // Récupérer une réservation par ID
    ReservationHorsEte getReservationById(Long id) throws ElementNotFoundException;

    // Récupérer les réservations d'un dossier
    List<ReservationHorsEte> getReservationsByDossier(Long dossierId);

    // Récupérer les réservations d'un appartement
    List<ReservationHorsEte> getReservationsByAppartement(Long appartementId);

    // Vérifier la disponibilité
    boolean checkDisponibilite(Long appartementId, Date dateEntree, Date dateDepart);

    @Transactional
    ReservationHorsEte marquerPayee(Long reservationId, String referencePaiement)
            throws ElementNotFoundException, CantProceedException;

    @Transactional
    ReservationHorsEte marquerEnCours(Long reservationId)
            throws ElementNotFoundException;

    @Transactional
    ReservationHorsEte annulerReservation(Long reservationId)
            throws ElementNotFoundException, CantProceedException;

    // Récupérer les réservations payées par centre
    List<ReservationHorsEte> getReservationsPayeesByCentre(Long centreId);

    // Récupérer les réservations par statut
    List<ReservationHorsEte> getReservationsByStatut(ReservationHorsEte.StatutReservation statut);
}
