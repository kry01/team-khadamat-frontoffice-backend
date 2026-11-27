package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.model.EstivagePrestation;
import ma.gov.finances.fos.backendprestation.model.Vacance;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

@Component
public class ReservationHorsEteValidationService {

    private final VacanceService vacanceService;

    public ReservationHorsEteValidationService(VacanceService vacanceService) {
        this.vacanceService = vacanceService;
    }


    public void validerDates(Date dateEntreeD, Date dateDepartD, EstivagePrestation prestation)
            throws CantProceedException {

        LocalDate dateEntree = toLocalDate(dateEntreeD);
        LocalDate dateDepart = toLocalDate(dateDepartD);
        LocalDate aujourdHui = LocalDate.now();

        if (!dateDepart.isAfter(dateEntree)) {
            throw new CantProceedException("La date de départ doit être postérieure à la date d'entrée.");
        }
        if (ChronoUnit.DAYS.between(dateEntree, dateDepart) < 1) {
            throw new CantProceedException("Le séjour minimum est de 1 nuitée.");
        }
        if (prestation.getDateDebut() != null && dateEntree.isBefore(prestation.getDateDebut())) {
            throw new CantProceedException("La date d'entrée est antérieure à la période de la prestation.");
        }
        if (prestation.getDateFin() != null && dateDepart.isAfter(prestation.getDateFin())) {
            throw new CantProceedException("La date de départ dépasse la période de la prestation.");
        }
        if (!dateEntree.isAfter(aujourdHui)) {
            throw new CantProceedException("La date d'entrée doit être au moins demain.");
        }
        if (dateEntree.isAfter(aujourdHui.plusDays((long) (prestation.getMaxMoisReservation()*30)))) {
            throw new CantProceedException(
                    "La réservation ne peut être effectuée que dans les " + prestation.getMaxMoisReservation() +
                            " mois précédant la date d'entrée souhaitée.");
        }
        if (dateDepart.isAfter(aujourdHui.plusDays((long) (prestation.getMaxMoisReservation()*30)))) {
            throw new CantProceedException(
                    "La réservation ne peut être effectuée que dans les " + prestation.getMaxMoisReservation() +
                            " mois précédant la date de sortie souhaitée.");
        }
    }

    /**
     * Diminution retraité applicable uniquement lundi/mardi/mercredi/jeudi.
     * Les autres jours (ven/sam/dim) sont facturés au tarif plein.
     */
    public double calculerMontantSejour(double prixNuitee, LocalDate dateEntree, LocalDate dateDepart,
                                        boolean estRetraite, Double pourcentDiminution) {

        List<Vacance> vacances = vacanceService.getVacancesPertinentes(dateEntree);

        double total = 0;
        LocalDate courant = dateEntree;
        while (courant.isBefore(dateDepart)) {
            double prixNuit = prixNuitee;
            DayOfWeek jour = courant.getDayOfWeek();
            boolean estWeekend = jour == DayOfWeek.FRIDAY || jour == DayOfWeek.SATURDAY;
            boolean enVacances = vacanceService.estEnPeriodeVacances(courant, vacances);
            boolean dernierJourVacances = enVacances && vacanceService.estDernierJourVacances(courant, vacances);

            if (estRetraite && dernierJourVacances && !estWeekend  && pourcentDiminution != null && pourcentDiminution > 0) {
                // Dernier jour de vacances, hors weekend : demi-tarif
                prixNuit = prixNuit * (1 - pourcentDiminution / 100.0);
            } else if (estRetraite && pourcentDiminution != null && pourcentDiminution > 0 && !enVacances) {
                boolean joursEligibles = jour == DayOfWeek.SUNDAY || jour == DayOfWeek.MONDAY
                        || jour == DayOfWeek.TUESDAY || jour == DayOfWeek.WEDNESDAY || jour == DayOfWeek.THURSDAY;
                if (joursEligibles) {
                    prixNuit = prixNuit * (1 - pourcentDiminution / 100.0);
                }
            }
            total += prixNuit;
            courant = courant.plusDays(1);
        }
        return total;
    }
//    public double calculerMontantSejour(double prixNuitee, LocalDate dateEntree, LocalDate dateDepart,
//                                        boolean estRetraite, Double pourcentDiminution) {
//
//        List<Vacance> vacances = vacanceService.getVacancesPertinentes(dateEntree);
//
//        double total = 0;
//        LocalDate courant = dateEntree;
//        while (courant.isBefore(dateDepart)) {
//            double prixNuit = prixNuitee;
//            boolean enVacances = vacanceService.estEnPeriodeVacances(courant, vacances);
//
//            if (estRetraite && pourcentDiminution != null && pourcentDiminution > 0 && !enVacances) {
//                DayOfWeek jour = courant.getDayOfWeek();
//                boolean joursEligibles = jour == DayOfWeek.SUNDAY || jour == DayOfWeek.MONDAY
//                        || jour == DayOfWeek.TUESDAY || jour == DayOfWeek.WEDNESDAY || jour == DayOfWeek.THURSDAY;
//                if (joursEligibles) {
//                    prixNuit = prixNuit * (1 - pourcentDiminution / 100.0);
//                }
//            }
//            total += prixNuit;
//            courant = courant.plusDays(1);
//        }
//        return total;
//    }

    public LocalDate toLocalDate(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}