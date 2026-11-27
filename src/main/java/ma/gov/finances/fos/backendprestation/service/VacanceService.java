package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.model.Vacance;

import java.time.LocalDate;
import java.util.List;

public interface VacanceService {
    List<Vacance> getVacancesPertinentes(LocalDate depuisDate);

    boolean estEnPeriodeVacances(LocalDate date, List<Vacance> vacances);

    boolean estDernierJourVacances(LocalDate date, List<Vacance> vacances);
}
