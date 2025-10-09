package tn.st2i.user_backend.service;

import java.io.ByteArrayOutputStream;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional; // Correct import for Spring's Transactional

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.VerticalAlignment;

import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import tn.st2i.user_backend.entity.Classe;
import tn.st2i.user_backend.entity.CreateScheduleRequest;
import tn.st2i.user_backend.entity.Discipline;
import tn.st2i.user_backend.entity.Schedule;
import tn.st2i.user_backend.entity.ScheduleItem;
import tn.st2i.user_backend.entity.TeacherScheduleResponse;
import tn.st2i.user_backend.entity.User;
import tn.st2i.user_backend.repository.ClasseRepository;
import tn.st2i.user_backend.repository.DisciplineRepository;
import tn.st2i.user_backend.repository.ScheduleItemRepository;
import tn.st2i.user_backend.repository.ScheduleRepository;
import tn.st2i.user_backend.repository.UserRepository;
import tn.st2i.user_backend.util.Roles;

@Service
public class ScheduleService {
    private static final Logger log = LoggerFactory.getLogger(ScheduleService.class);

    private final ScheduleRepository scheduleRepo;
    private final ScheduleItemRepository itemRepo;
    private final ClasseRepository classeRepo;
    private final DisciplineRepository disciplineRepo;
    private final UserRepository userRepo;
    private final RestTemplate restTemplate;

    public ScheduleService(
            ScheduleRepository scheduleRepo,
            ScheduleItemRepository itemRepo,
            ClasseRepository classeRepo,
            DisciplineRepository disciplineRepo,
            UserRepository userRepo,
            RestTemplate restTemplate
    ) {
        this.scheduleRepo = scheduleRepo;
        this.itemRepo = itemRepo;
        this.classeRepo = classeRepo;
    this.disciplineRepo = disciplineRepo;
    this.userRepo = userRepo;
        this.restTemplate = restTemplate;

    }

    @Transactional
    public Long createSchedule(CreateScheduleRequest req) {
        try {
            // Find class or throw
            Classe classe = classeRepo.findById(req.classeId())
                    .orElseThrow(() -> new IllegalArgumentException("Classe not found: " + req.classeId()));

            // Check for existing schedule
            scheduleRepo.findByClasseIdAndAcademicYear(req.classeId(), req.academicYear())
                    .ifPresent(s -> { throw new IllegalStateException("Schedule already exists for class " + req.classeId() + " and year " + req.academicYear()); });

            // Create new schedule
            Schedule schedule = new Schedule();
            schedule.setClasse(classe);
            schedule.setAcademicYear(req.academicYear());
            schedule.setTitle(req.title());
            if (schedule.getItems() == null) {
                schedule.setItems(new ArrayList<>());
            }

            // Process each item
            for (CreateScheduleRequest.Item i : req.items()) {
                // Normalize and parse day
                String dayStr = i.dayOfWeek().toUpperCase();
                DayOfWeek day = DayOfWeek.valueOf(dayStr);

                // Parse times
                LocalTime start = LocalTime.parse(i.startTime());
                LocalTime end = LocalTime.parse(i.endTime());
                if (!end.isAfter(start)) {
                    throw new IllegalArgumentException("End must be after start for " + day);
                }

                // Find discipline and teacher
                Discipline d = disciplineRepo.findById(i.disciplineId())
                        .orElseThrow(() -> new IllegalArgumentException("Discipline not found: " + i.disciplineId()));
                User teacher = userRepo.findById(i.teacherId())
                        .orElseThrow(() -> new IllegalArgumentException("Teacher not found: " + i.teacherId()));

                // Role check
                if (teacher.getRole() == null || !Roles.ENSEIGNANT.equalsIgnoreCase(teacher.getRole().getName())) {
                    throw new IllegalArgumentException("User " + i.teacherId() + " is not a TEACHER");
                }

                // Check class overlap in payload
                boolean classPayloadOverlap = schedule.getItems().stream().anyMatch(
                        si -> si.getDayOfWeek() == day &&
                                si.getStartTime().isBefore(end) && si.getEndTime().isAfter(start)
                );
                if (classPayloadOverlap) {
                    throw new IllegalArgumentException("Class overlap within payload on " + day);
                }

                // Check teacher overlap in payload
                boolean teacherPayloadOverlap = schedule.getItems().stream().anyMatch(
                        si -> si.getTeacher().getId().equals(teacher.getId()) &&
                                si.getDayOfWeek() == day &&
                                si.getStartTime().isBefore(end) && si.getEndTime().isAfter(start)
                );
                if (teacherPayloadOverlap) {
                    throw new IllegalArgumentException("Teacher overlap within payload on " + day);
                }

                // Check room overlap in payload (assuming room is unique and not null)
                if (i.room() != null && !i.room().isEmpty()) {
                    boolean roomPayloadOverlap = schedule.getItems().stream().anyMatch(
                            si -> si.getRoom() != null && si.getRoom().equals(i.room()) &&
                                    si.getDayOfWeek() == day &&
                                    si.getStartTime().isBefore(end) && si.getEndTime().isAfter(start)
                    );
                    if (roomPayloadOverlap) {
                        throw new IllegalArgumentException("Room overlap within payload on " + day);
                    }
                }

                // Create item
                ScheduleItem si = new ScheduleItem();
                si.setDayOfWeek(day);
                si.setStartTime(start);
                si.setEndTime(end);
                si.setDiscipline(d);
                si.setTeacher(teacher);
                si.setRoom(i.room());

                // Set bidirectional relationship
                si.setSchedule(schedule);
                schedule.addItem(si);

                log.debug("Added item for {}: {} - {} with teacher {}", day, start, end, teacher.getId());
            }

            // Save schedule
            Schedule savedSchedule = scheduleRepo.save(schedule);
            scheduleRepo.flush();

            // Post-save checks for teacher conflicts with existing schedules
            for (ScheduleItem si : savedSchedule.getItems()) {
                boolean teacherConflict = itemRepo.existsOverlapForTeacherExcluding(
                        si.getTeacher().getId(),
                        savedSchedule.getAcademicYear(),
                        si.getDayOfWeek(),
                        si.getStartTime(),
                        si.getEndTime(),
                        si.getId()
                );
                if (teacherConflict) {
                    throw new IllegalStateException("Teacher overlap with existing schedule for " + si.getTeacher().getFirstName());
                }

                // Added: Post-save check for room conflicts with existing schedules
                if (si.getRoom() != null && !si.getRoom().isEmpty()) {
                    boolean roomConflict = itemRepo.existsOverlapForRoomExcluding(
                            si.getDayOfWeek(),
                            si.getStartTime(),
                            si.getEndTime(),
                            si.getRoom(),
                            si.getId()
                    );
                    if (roomConflict) {
                        throw new IllegalStateException("Room overlap with existing schedule on " + si.getDayOfWeek());
                    }
                }
            }

            log.info("Schedule created successfully with ID: {}", savedSchedule.getId());
            return savedSchedule.getId();

        } catch (DataIntegrityViolationException e) {
            log.error("Data integrity violation during schedule save: {}", e.getMessage(), e);
            throw new IllegalStateException("Database constraint violated (e.g., null foreign key). Check relationships.", e);
        } catch (Exception e) {
            log.error("Unexpected error creating schedule: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to create schedule: " + e.getMessage(), e);
        }
    }

    public Map<String, Object> getProgrammeWithDisciplines(Long programmeId) {
        String url = "http://localhost:8089/api/programmes/"+ programmeId;
        ResponseEntity<Map> response = restTemplate.getForEntity(url, Map.class);
        System.out.println("ddddddddddddddddd "+response);
        return response.getBody();
    }


    @Transactional
    public Long generateSchedule(Long classeId, Long programmeId) {
        String academicYear = "2025-2026";

        // 🔹 1. Vérifier existence (classe + programme + année)
        Optional<Schedule> existing = scheduleRepo
                .findByClasseIdAndProgrammeIdAndAcademicYear(classeId, programmeId, academicYear);
        if (existing.isPresent()) {
            return existing.get().getId();
        }

        // 🔹 2. Charger la classe
        Classe classe = classeRepo.findById(classeId)
                .orElseThrow(() -> new IllegalArgumentException("Classe non trouvée: " + classeId));
        Long etablissementId = classe.getEtablissement().getId();

        // 🔹 3. Charger le programme
        Map<String, Object> prog = getProgrammeWithDisciplines(programmeId);
        if (prog == null) throw new IllegalArgumentException("Programme non trouvé: " + programmeId);

        String progNom = (String) prog.get("nom");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> disciplinesData = (List<Map<String, Object>>) prog.get("disciplines");
        if (disciplinesData == null || disciplinesData.isEmpty()) {
            throw new IllegalArgumentException("Aucune discipline dans le programme " + programmeId);
        }

        // 🔹 4. Vérifier chaque matière a au moins 1 prof
        List<DisciplineAssignment> assignments = new ArrayList<>();
        for (Map<String, Object> disc : disciplinesData) {
            Long disciplineId = ((Number) disc.get("disciplineId")).longValue();
            Integer hours = ((Number) disc.get("hoursPerWeek")).intValue();

            Discipline localDisc = disciplineRepo.findById(disciplineId)
                    .orElseThrow(() -> new IllegalArgumentException("Discipline non trouvée: " + disciplineId));

            // ✅ Vérifier les enseignants pour cette matière + établissement
            List<User> teachers = userRepo.findTeachersByDisciplineAndEtablissement(disciplineId, etablissementId);
            if (teachers.isEmpty()) {
                throw new IllegalStateException(
                        "Aucun enseignant trouvé pour la matière '" + localDisc.getNom() +
                                "' dans l'établissement " + etablissementId
                );
            }
            assignments.add(new DisciplineAssignment(localDisc, hours, teachers));
        }

        // 🔹 5. Créneaux (lundi-samedi, sans 12-13h)
        List<LocalTime> slots = new ArrayList<>();
        for (int h = 8; h < 12; h++) slots.add(LocalTime.of(h, 0)); // 8-11h
        for (int h = 13; h < 17; h++) slots.add(LocalTime.of(h, 0)); // 13-16h

        DayOfWeek[] days = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY};
        List<String> rooms = List.of("Salle 1", "Salle 2", "Salle 3", "Labo", "Amphi");
        Random random = new Random();

        // 🔹 6. Créer l'emploi
        Schedule schedule = new Schedule();
        schedule.setClasse(classe);
        schedule.setProgrammeId(programmeId);
        schedule.setAcademicYear(academicYear);
        schedule.setTitle("Emploi du temps " + classe.getNom() + " " + academicYear);
        schedule.setItems(new ArrayList<>());

        // 🔹 7. Générer les cours
        for (DisciplineAssignment assignment : assignments) {
            int assigned = 0;
            int attempts = 0;
            int maxAttempts = assignment.hours * 30;

            while (assigned < assignment.hours && attempts < maxAttempts) {
                attempts++;
                DayOfWeek day = days[random.nextInt(days.length)];
                LocalTime start = slots.get(random.nextInt(slots.size()));
                LocalTime end = start.plusHours(1);
                User teacher = assignment.teachers.get(random.nextInt(assignment.teachers.size()));
                String room = rooms.get(random.nextInt(rooms.size()));

                // ✅ Vérifier conflit DANS LE MÊME emploi
                boolean localConflict = schedule.getItems().stream().anyMatch(item ->
                        item.getDayOfWeek() == day &&
                                !item.getStartTime().isAfter(end) &&
                                !item.getEndTime().isBefore(start) &&
                                (item.getTeacher().getId().equals(teacher.getId()) ||
                                        (item.getRoom() != null && item.getRoom().equals(room)))
                );
                if (localConflict) continue;

                // ✅ Vérifier conflit GLOBAL (même prof dans autres emplois)
                if (itemRepo.existsOverlapForTeacherExcluding(
                        teacher.getId(), academicYear, day, start, end, null)) {
                    continue;
                }

                // ✅ Créer le créneau
                ScheduleItem item = new ScheduleItem();
                item.setDayOfWeek(day);
                item.setStartTime(start);
                item.setEndTime(end);
                item.setDiscipline(assignment.discipline);
                item.setTeacher(teacher);
                item.setRoom(room);
                item.setSchedule(schedule);
                schedule.addItem(item);
                assigned++;
            }
        }

        Schedule saved = scheduleRepo.save(schedule);
        return saved.getId();
    }

    // Classe interne
    private static class DisciplineAssignment {
        final Discipline discipline;
        final int hours;
        final List<User> teachers;
        DisciplineAssignment(Discipline discipline, int hours, List<User> teachers) {
            this.discipline = discipline;
            this.hours = hours;
            this.teachers = teachers;
        }
    }



















    @Transactional
    public Long generateScheduleFromProgramme(Long programmeId) {
        String academicYear = "2025-2026";

        // 1. Retourner l'existant
        Optional<Schedule> existing = scheduleRepo.findByProgrammeIdAndAcademicYear(programmeId, academicYear);
        if (existing.isPresent()) {
            return existing.get().getId();
        }

        // 2. Récupérer le programme
        Map<String, Object> programmeData = getProgrammeWithDisciplines(programmeId);
        if (programmeData == null) {
            throw new IllegalArgumentException("Programme non trouvé : " + programmeId);
        }

        String programmeNom = (String) programmeData.get("nom");
        Long etablissementId = ((Number) programmeData.get("etablissementId")).longValue();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> disciplinesData = (List<Map<String, Object>>) programmeData.get("disciplines");
        if (disciplinesData == null || disciplinesData.isEmpty()) {
            throw new IllegalArgumentException("Aucune discipline dans le programme " + programmeId);
        }

        // 3. Pour chaque discipline, vérifier qu'au moins 1 enseignant existe
        List<DisciplineAssignment> assignments = new ArrayList<>();
        for (Map<String, Object> disc : disciplinesData) {
            Long disciplineId = ((Number) disc.get("disciplineId")).longValue();
            Integer hours = ((Number) disc.get("hoursPerWeek")).intValue();

            Discipline localDiscipline = disciplineRepo.findById(disciplineId)
                    .orElseThrow(() -> new IllegalArgumentException("Discipline non trouvée : " + disciplineId));

            // ✅ Vérifier les enseignants pour cette discipline + établissement
            List<User> teachers = userRepo.findTeachersByDisciplineAndEtablissement(disciplineId, etablissementId);
            if (teachers.isEmpty()) {
                throw new IllegalStateException(
                        "Aucun enseignant trouvé pour la discipline '" + localDiscipline.getNom() +
                                "' (ID: " + disciplineId + ") dans l'établissement " + etablissementId
                );
            }

            assignments.add(new DisciplineAssignment(localDiscipline, hours, teachers));
        }

        // 4. Créneaux disponibles (9-12h, 13-16h)
        List<LocalTime> startTimes = new ArrayList<>();
        for (int h = 9; h < 12; h++) startTimes.add(LocalTime.of(h, 0));
        for (int h = 13; h < 17; h++) startTimes.add(LocalTime.of(h, 0));

        DayOfWeek[] days = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY};
        List<String> rooms = List.of("Salle 1", "Salle 2", "Salle 3", "Labo", "Amphi");
        Random random = new Random();

        // 5. Créer le schedule
        Schedule schedule = new Schedule();
        schedule.setProgrammeId(programmeId);
        schedule.setAcademicYear(academicYear);
        schedule.setTitle("Emploi du temps - Programme: " + programmeNom);
        schedule.setItems(new ArrayList<>());

        // 6. Générer les créneaux
        for (DisciplineAssignment assignment : assignments) {
            Discipline discipline = assignment.discipline;
            int totalHours = assignment.hours;
            List<User> eligibleTeachers = assignment.teachers;
            int assigned = 0;
            int attempts = 0;
            int maxAttempts = totalHours * 30;

            while (assigned < totalHours && attempts < maxAttempts) {
                attempts++;
                DayOfWeek day = days[random.nextInt(days.length)];
                LocalTime start = startTimes.get(random.nextInt(startTimes.size()));
                LocalTime end = start.plusHours(1);
                User teacher = eligibleTeachers.get(random.nextInt(eligibleTeachers.size()));
                String room = rooms.get(random.nextInt(rooms.size()));

                // Vérifier conflit dans le même emploi
                boolean conflict = schedule.getItems().stream().anyMatch(item ->
                        item.getDayOfWeek() == day &&
                                !item.getStartTime().isAfter(end) &&
                                !item.getEndTime().isBefore(start) &&
                                (item.getTeacher().getId().equals(teacher.getId()) ||
                                        (item.getRoom() != null && item.getRoom().equals(room)))
                );

                if (conflict) continue;

                // ✅ Créer le créneau
                ScheduleItem item = new ScheduleItem();
                item.setDayOfWeek(day);
                item.setStartTime(start);
                item.setEndTime(end);
                item.setDiscipline(discipline);
                item.setTeacher(teacher); // ← Enseignant spécialisé dans cette discipline
                item.setRoom(room);
                item.setSchedule(schedule);
                schedule.addItem(item);
                assigned++;
            }
        }

        Schedule saved = scheduleRepo.save(schedule);
        log.info("✅ Emploi du temps généré avec {} créneaux", saved.getItems().size());
        return saved.getId();
    }

    // Classe interne pour plus de clarté

    private static class DisciplineHours {
        final Discipline discipline;
        final int hours;
        DisciplineHours(Discipline discipline, int hours) {
            this.discipline = discipline;
            this.hours = hours;
        }
    }

    // Classe utilitaire interne



    public Schedule generateScheduleAutomatically(Long classId) {
        String academicYear = "2025-2026";

        Classe classe = classeRepo.findById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Classe not found: " + classId));

        if (scheduleRepo.findByClasseIdAndAcademicYear(classId, academicYear).isPresent()) {
            throw new IllegalStateException("Schedule already exists for class " + classId + " and year " + academicYear);
        }

        Schedule schedule = new Schedule();
        schedule.setClasse(classe);
        schedule.setAcademicYear(academicYear);
        schedule.setTitle("Emploi du temps " + classe.getNom());
        schedule.setItems(new ArrayList<>());

        List<Discipline> disciplines = disciplineRepo.findAllByNiveau(classe.getNiveau());
        List<User> allTeachers = userRepo.findAllByRegion_Id(
                        classe.getEtablissement().getRegion().getId())
                .stream()
                .filter(u -> u.getRole() != null && Roles.ENSEIGNANT.equalsIgnoreCase(u.getRole().getName()))
                .toList();

        List<String> rooms = List.of("Room 101", "Room 102", "Room 103", "Room 104", "Room 105",
                "Room 106", "Room 107", "Room 108", "Room 109", "Room 110");

        DayOfWeek[] days = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY};

        // Créneaux horaires de 9h à 16h en excluant 12h–13h
        List<LocalTime> startTimes = new ArrayList<>();
        for (int h = 9; h < 17; h++) {
            if (h != 12) startTimes.add(LocalTime.of(h, 0));
        }

        Random random = new Random();

        // Générer les cours
        for (Discipline d : disciplines) {
            int requiredHours = d.getRequiredHours() != null ? d.getRequiredHours() : 0;
            int assignedHours = 0;

            List<User> teachers = userRepo.findByDiscipline_IdAndRegion_Id(
                    d.getId(), classe.getEtablissement().getRegion().getId());
            if (teachers.isEmpty()) continue;

            while (assignedHours < requiredHours) {
                DayOfWeek day = days[random.nextInt(days.length)];
                LocalTime start = startTimes.get(random.nextInt(startTimes.size()));
                LocalTime end = start.plusHours(1);
                User teacher = teachers.get(random.nextInt(teachers.size()));
                String room = rooms.get(random.nextInt(rooms.size()));

                // Vérifier si cette discipline n'a pas déjà trop d'heures sur ce jour (ex: max 6h/jour)
                long hoursThisDay = schedule.getItems().stream()
                        .filter(si -> si.getDiscipline().equals(d) && si.getDayOfWeek() == day)
                        .count();
                if (hoursThisDay >= 6) continue;

                // Vérifier conflit avec prof et salle dans le payload
                boolean conflict = schedule.getItems().stream().anyMatch(si ->
                        si.getDayOfWeek() == day &&
                                si.getStartTime().isBefore(end) &&
                                si.getEndTime().isAfter(start) &&
                                (si.getTeacher().equals(teacher) || si.getRoom().equals(room))
                );
                if (conflict) continue;

                // Ajouter le cours
                ScheduleItem si = new ScheduleItem();
                si.setDayOfWeek(day);
                si.setStartTime(start);
                si.setEndTime(end);
                si.setDiscipline(d);
                si.setTeacher(teacher);
                si.setRoom(room);
                si.setSchedule(schedule);
                schedule.addItem(si);

                assignedHours++;
            }
        }

        return scheduleRepo.save(schedule);
    }


    public byte[] generateSchedulePdf(Long scheduleId) {
        try {
            // 1. Récupérer l'emploi
            Schedule schedule = scheduleRepo.findById(scheduleId)
                    .orElseThrow(() -> new IllegalArgumentException("Emploi non trouvé"));

            // 2. Déterminer le titre
            String titleText;
            if (schedule.getProgrammeId() != null) {
                Map<String, Object> prog = getProgrammeWithDisciplines(schedule.getProgrammeId());
                String progNom = (prog != null && prog.containsKey("nom"))
                        ? (String) prog.get("nom")
                        : "Programme " + schedule.getProgrammeId();
                titleText = "Emploi du temps - " + progNom + " (" + schedule.getAcademicYear() + ")";
            } else if (schedule.getClasse() != null) {
                titleText = "Emploi du temps - " + schedule.getClasse().getNom() + " (" + schedule.getAcademicYear() + ")";
            } else {
                titleText = "Emploi du temps - Année scolaire " + schedule.getAcademicYear();
            }

            // 3. Préparer le PDF
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdf = new PdfDocument(writer);
            // Augmenter la taille de la page pour plus de lisibilité
            pdf.setDefaultPageSize(com.itextpdf.kernel.geom.PageSize.A4.rotate()); // Paysage
            Document document = new Document(pdf);

            // 4. Ajouter le titre (plus grand et centré)
            Paragraph title = new Paragraph(titleText);
            title.setFontSize(20).setBold().setTextAlignment(TextAlignment.CENTER).setMarginBottom(20);
            document.add(title);

            // 5. Créer le tableau (7 colonnes: Heure + Lundi à Samedi)
            float[] widths = {1.2f, 1.8f, 1.8f, 1.8f, 1.8f, 1.8f, 1.8f};
            Table table = new Table(widths);
            table.setWidth(100f);
            table.setMarginBottom(20);

            // 6. En-têtes (Lundi à Samedi) - style amélioré
            String[] headers = {"Heure", "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi"};
            for (String header : headers) {
                Cell cell = new Cell()
                        .add(new Paragraph(header))
                        .setBold()
                        .setTextAlignment(TextAlignment.CENTER)
                        .setVerticalAlignment(VerticalAlignment.MIDDLE)
                        .setFontColor(com.itextpdf.kernel.colors.ColorConstants.WHITE)
                        .setBackgroundColor(new com.itextpdf.kernel.colors.DeviceRgb(74, 144, 226)) // Bleu
                        .setPadding(8);
                table.addCell(cell);
            }

            // 7. Tous les créneaux de 8h à 17h (INCLUANT 12h pour la pause)
            List<LocalTime> timeSlots = new ArrayList<>();
            for (int h = 8; h < 17; h++) {
                timeSlots.add(LocalTime.of(h, 0));
            }

            // 8. Jours de la semaine (lundi à samedi)
            DayOfWeek[] days = {
                    DayOfWeek.MONDAY,
                    DayOfWeek.TUESDAY,
                    DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY,
                    DayOfWeek.FRIDAY,
                    DayOfWeek.SATURDAY
            };

            // 9. Remplir le tableau
            for (LocalTime start : timeSlots) {
                LocalTime end = start.plusHours(1);
                String timeSlot = start.toString().substring(0, 5) + " - " + end.toString().substring(0, 5);

                // Cellule heure
                Cell timeCell = new Cell()
                        .add(new Paragraph(timeSlot))
                        .setTextAlignment(TextAlignment.CENTER)
                        .setVerticalAlignment(VerticalAlignment.MIDDLE)
                        .setPadding(6)
                        .setFontColor(com.itextpdf.kernel.colors.ColorConstants.DARK_GRAY);
                table.addCell(timeCell);

                // Cellules par jour (lundi à samedi)
                for (DayOfWeek day : days) {
                    String content;

                    // ✅ Afficher "Pause déjeuner" de 12h à 13h
                    if (start.equals(LocalTime.of(12, 0))) {
                        content = "Pause\ndéjeuner";
                        Cell pauseCell = new Cell()
                                .add(new Paragraph(content))
                                .setTextAlignment(TextAlignment.CENTER)
                                .setVerticalAlignment(VerticalAlignment.MIDDLE)
                                .setFontColor(com.itextpdf.kernel.colors.ColorConstants.WHITE)
                                .setBackgroundColor(new com.itextpdf.kernel.colors.DeviceRgb(239, 68, 68)) // Rouge
                                .setPadding(6);
                        table.addCell(pauseCell);
                        continue;
                    }

                    // Chercher un cours réel
                    Optional<ScheduleItem> itemOpt = schedule.getItems().stream()
                            .filter(item -> item.getDayOfWeek() == day && item.getStartTime().equals(start))
                            .findFirst();

                    if (itemOpt.isPresent()) {
                        ScheduleItem item = itemOpt.get();
                        String teacherName = Stream.of(
                                item.getTeacher().getFirstName(),
                                item.getTeacher().getLastName()
                        ).filter(Objects::nonNull).collect(Collectors.joining(" "));
                        content = item.getDiscipline().getNom() + "\n" + teacherName + "\n" + item.getRoom();
                        Cell courseCell = new Cell()
                                .add(new Paragraph(content))
                                .setTextAlignment(TextAlignment.CENTER)
                                .setVerticalAlignment(VerticalAlignment.MIDDLE)
                                .setBackgroundColor(new com.itextpdf.kernel.colors.DeviceRgb(220, 237, 200)) // Vert clair
                                .setPadding(6);
                        table.addCell(courseCell);
                    } else {
                        // Cellule vide
                        Cell emptyCell = new Cell()
                                .add(new Paragraph(""))
                                .setTextAlignment(TextAlignment.CENTER)
                                .setVerticalAlignment(VerticalAlignment.MIDDLE)
                                .setPadding(6);
                        table.addCell(emptyCell);
                    }
                }
            }

            document.add(table);
            document.close();
            log.info("PDF généré pour emploi {}", scheduleId);
            return baos.toByteArray();

        } catch (Exception e) {
            log.error("Erreur génération PDF pour emploi {}: {}", scheduleId, e.getMessage(), e);
            throw new RuntimeException("Échec génération PDF", e);
        }
    }
    public TeacherScheduleResponse getTeacherSchedule(Long teacherId, String year) {
        User teacher = userRepo.findById(teacherId)
                .orElseThrow(() -> new IllegalArgumentException("Teacher not found"));
        var items = itemRepo.findForTeacher(teacherId, year);

        var slots = items.stream()
                .map(si -> new TeacherScheduleResponse.Slot(
                        si.getDayOfWeek().name(),
                        si.getStartTime().toString(),
                        si.getEndTime().toString(),
                        si.getSchedule().getClasse().getNom(),
                        si.getDiscipline().getNom(),
                        si.getRoom()
                )).toList();

        String teacherName = (teacher.getFirstName() != null ? teacher.getFirstName() : "")
                + " "
                + (teacher.getLastName() != null ? teacher.getLastName() : "");
        return new TeacherScheduleResponse(teacherId, teacherName.trim(), year, slots);
    }

    public List<ScheduleItem> getSchedulesByClassId(Long classId, String year) {
        Schedule schedule = scheduleRepo.findByClasseIdAndAcademicYear(classId, year)
                .orElseThrow(() -> new IllegalArgumentException("No schedule found for classId " + classId + " and year " + year));
        return new ArrayList<>(schedule.getItems());
    }
    public Optional<Schedule> getScheduleByClassId(Long classId) {
        return scheduleRepo.getSchedulesByClasseId(classId);
    }
    public List<Schedule> getAllSchedules() {
        return scheduleRepo.findAll();
    }
    public boolean hasSchedule(Long classId) {
        return scheduleRepo.existsByClasse_Id(classId);
    }
}