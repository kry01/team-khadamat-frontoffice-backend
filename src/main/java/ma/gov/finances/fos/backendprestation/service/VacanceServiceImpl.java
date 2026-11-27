package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.model.Vacance;
import ma.gov.finances.fos.backendprestation.repository.VacanceRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class VacanceServiceImpl implements VacanceService {

    private final VacanceRepository vacanceRepository;

    public VacanceServiceImpl(VacanceRepository vacanceRepository) {
        this.vacanceRepository = vacanceRepository;
    }

    @Override
    public List<Vacance> getVacancesPertinentes(LocalDate depuisDate) {
        return vacanceRepository.findByDateFinGreaterThanEqual(depuisDate);
    }

    @Override
    public boolean estEnPeriodeVacances(LocalDate date, List<Vacance> vacances) {
        return vacances.stream().anyMatch(v ->
                !date.isBefore(v.getDateDebut()) && !date.isAfter(v.getDateFin()));
    }

    @Override
    public boolean estDernierJourVacances(LocalDate date, List<Vacance> vacances) {
        return vacances.stream().anyMatch(v -> date.isEqual(v.getDateFin()));
    }
}