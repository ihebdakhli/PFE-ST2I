package tn.st2i.calendrier.mapper;

import tn.st2i.calendrier.dto.*;
import tn.st2i.calendrier.entity.*;
import java.util.stream.Collectors;

public class SchoolYearMapper {

    // SchoolYearDto → SchoolYear
    public static SchoolYear toEntity(SchoolYearDto dto) {
        if (dto == null) return null;

        SchoolYear entity = new SchoolYear();
        entity.setId(dto.getId());
        entity.setYear(dto.getYear());
        entity.setStartDate(dto.getStartDate());
        entity.setEndDate(dto.getEndDate());
        entity.setDivisionType(dto.getDivisionType());

        // 🔑 Lier les holidays
        if (dto.getHolidays() != null) {
            for (HolidayDto hDto : dto.getHolidays()) {
                Holiday h = toEntity(hDto);
                h.setSchoolYear(entity);
                entity.getHolidays().add(h);
            }
        }

        // 🔑 Lier les semesters
        if (dto.getSemesters() != null) {
            for (SemesterDto sDto : dto.getSemesters()) {
                Semester s = toEntity(sDto);
                s.setSchoolYear(entity);
                entity.getSemesters().add(s);
            }
        }

        // 🔥 Lier les events
        if (dto.getEvents() != null) {
            for (EventDto eDto : dto.getEvents()) {
                Event e = toEntity(eDto);
                e.setSchoolYear(entity);
                entity.getEvents().add(e);
            }
        }

        // 🔥 Lier les exam periods
        if (dto.getExamsPeriod() != null) {
            for (ExamPeriodDto epDto : dto.getExamsPeriod()) {
                ExamPeriod ep = toEntity(epDto);
                ep.setSchoolYear(entity);
                entity.getExamsPeriod().add(ep);
            }
        }

        return entity;
    }

    // SchoolYear → SchoolYearDto
    public static SchoolYearDto toDto(SchoolYear entity) {
        if (entity == null) return null;

        SchoolYearDto dto = new SchoolYearDto();
        dto.setId(entity.getId());
        dto.setYear(entity.getYear());
        dto.setStartDate(entity.getStartDate());
        dto.setEndDate(entity.getEndDate());
        dto.setDivisionType(entity.getDivisionType());

        if (entity.getHolidays() != null) {
            dto.setHolidays(
                    entity.getHolidays().stream()
                            .map(SchoolYearMapper::toDto)
                            .collect(Collectors.toList())
            );
        }

        if (entity.getSemesters() != null) {
            dto.setSemesters(
                    entity.getSemesters().stream()
                            .map(SchoolYearMapper::toDto)
                            .collect(Collectors.toList())
            );
        }

        // 🔥 Mapper events
        if (entity.getEvents() != null) {
            dto.setEvents(
                    entity.getEvents().stream()
                            .map(SchoolYearMapper::toDto)
                            .collect(Collectors.toList())
            );
        }

        // 🔥 Mapper exam periods (note: le champ s'appelle "examsPeriod" dans le DTO)
        if (entity.getExamsPeriod() != null) {
            dto.setExamsPeriod(
                    entity.getExamsPeriod().stream()
                            .map(SchoolYearMapper::toDto)
                            .collect(Collectors.toList())
            );
        }

        return dto;
    }

    // ========== Holiday ==========
    public static Holiday toEntity(HolidayDto dto) {
        if (dto == null) return null;
        Holiday entity = new Holiday();
        entity.setId(dto.getId());
        entity.setName(dto.getName());
        entity.setStartDate(dto.getStartDate());
        entity.setEndDate(dto.getEndDate());
        entity.setType(dto.getType());
        entity.setColor(dto.getColor());
        return entity;
    }

    public static HolidayDto toDto(Holiday entity) {
        if (entity == null) return null;
        HolidayDto dto = new HolidayDto();
        dto.setId(entity.getId());
        dto.setName(entity.getName());
        dto.setStartDate(entity.getStartDate());
        dto.setEndDate(entity.getEndDate());
        dto.setType(entity.getType());
        dto.setColor(entity.getColor());
        return dto;
    }

    // ========== Semester ==========
    public static Semester toEntity(SemesterDto dto) {
        if (dto == null) return null;
        Semester entity = new Semester();
        entity.setId(dto.getId());
        entity.setName(dto.getName());
        entity.setStartDate(dto.getStartDate());
        entity.setEndDate(dto.getEndDate());
        return entity;
    }

    public static SemesterDto toDto(Semester entity) {
        if (entity == null) return null;
        SemesterDto dto = new SemesterDto();
        dto.setId(entity.getId());
        dto.setName(entity.getName());
        dto.setStartDate(entity.getStartDate());
        dto.setEndDate(entity.getEndDate());
        return dto;
    }

    // ========== Event ==========
    public static Event toEntity(EventDto dto) {
        if (dto == null) return null;
        Event entity = new Event();
        entity.setId(dto.getId());
        entity.setName(dto.getName());
        entity.setStartDate(dto.getStartDate());
        entity.setEndDate(dto.getEndDate());
        entity.setDescription(dto.getDescription());
        return entity;
    }

    public static EventDto toDto(Event entity) {
        if (entity == null) return null;
        EventDto dto = new EventDto();
        dto.setId(entity.getId());
        dto.setName(entity.getName());
        dto.setStartDate(entity.getStartDate());
        dto.setEndDate(entity.getEndDate());
        dto.setDescription(entity.getDescription());
        return dto;
    }

    // ========== ExamPeriod ==========
    public static ExamPeriod toEntity(ExamPeriodDto dto) {
        if (dto == null) return null;
        ExamPeriod entity = new ExamPeriod();
        entity.setId(dto.getId());
        entity.setName(dto.getName());
        entity.setStartDate(dto.getStartDate());
        entity.setEndDate(dto.getEndDate());
        entity.setDescription(dto.getDescription());
        return entity;
    }

    public static ExamPeriodDto toDto(ExamPeriod entity) {
        if (entity == null) return null;
        ExamPeriodDto dto = new ExamPeriodDto();
        dto.setId(entity.getId());
        dto.setName(entity.getName());
        dto.setStartDate(entity.getStartDate());
        dto.setEndDate(entity.getEndDate());
        dto.setDescription(entity.getDescription());
        return dto;
    }
}