package tn.st2i.calendrier.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.st2i.calendrier.dto.SchoolYearDto;
import tn.st2i.calendrier.entity.SchoolYear;
import tn.st2i.calendrier.mapper.SchoolYearMapper;
import tn.st2i.calendrier.repository.SchoolYearRepository;

import java.util.List;

@Service
public class SchoolYearService {

    private final SchoolYearRepository repo;

    public SchoolYearService(SchoolYearRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public SchoolYearDto create(SchoolYearDto dto) {
        // 🔥 Supprimer tous les calendriers existants (car il n'y a qu'un seul calendrier global)
        repo.deleteAll();

        // Mapper vers entité
        SchoolYear entity = SchoolYearMapper.toEntity(dto);

        // Sauvegarder le nouveau
        SchoolYear saved = repo.save(entity);

        return SchoolYearMapper.toDto(saved);
    }

    public List<SchoolYearDto> getAll() {
        return repo.findAll().stream()
                .map(SchoolYearMapper::toDto)
                .toList();
    }

    public SchoolYearDto getById(Long id) {
        return SchoolYearMapper.toDto(repo.findById(id).orElseThrow());
    }

    @Transactional
    public SchoolYearDto update(Long id, SchoolYearDto dto) {
        SchoolYear existing = repo.findById(id).orElseThrow();

        existing.setYear(dto.getYear());
        existing.setStartDate(dto.getStartDate());
        existing.setEndDate(dto.getEndDate());
        existing.setDivisionType(dto.getDivisionType());

        // 🔥 Supprimer TOUS les anciens enfants
        existing.getHolidays().clear();
        existing.getSemesters().clear();
        existing.getEvents().clear();
        existing.getExamsPeriod().clear();

        // 🔥 Recréer tous les enfants depuis le DTO
        if (dto.getHolidays() != null) {
            for (var hDto : dto.getHolidays()) {
                var h = SchoolYearMapper.toEntity(hDto);
                h.setSchoolYear(existing);
                existing.getHolidays().add(h);
            }
        }

        if (dto.getSemesters() != null) {
            for (var sDto : dto.getSemesters()) {
                var s = SchoolYearMapper.toEntity(sDto);
                s.setSchoolYear(existing);
                existing.getSemesters().add(s);
            }
        }

        if (dto.getEvents() != null) {
            for (var eDto : dto.getEvents()) {
                var e = SchoolYearMapper.toEntity(eDto);
                e.setSchoolYear(existing);
                existing.getEvents().add(e);
            }
        }

        if (dto.getExamsPeriod() != null) {
            for (var epDto : dto.getExamsPeriod()) {
                var ep = SchoolYearMapper.toEntity(epDto);
                ep.setSchoolYear(existing);
                existing.getExamsPeriod().add(ep);
            }
        }

        SchoolYear updated = repo.save(existing);
        return SchoolYearMapper.toDto(updated);
    }

    @Transactional
    public void delete(Long id) {
        repo.deleteById(id);
    }
}