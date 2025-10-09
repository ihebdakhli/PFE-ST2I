package tn.st2i.user_backend.controller;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tn.st2i.user_backend.entity.CreateScheduleRequest;
import tn.st2i.user_backend.service.ScheduleService;
import tn.st2i.user_backend.dto.*;
import tn.st2i.user_backend.entity.*;
@RestController
@RequestMapping("/api/schedules")
public class ScheduleController {
  private final ScheduleService service;
  public ScheduleController(ScheduleService service) { this.service = service; }
  @GetMapping("/{classeId}/exists")
    public ResponseEntity<?> HasSchedule(@PathVariable Long classeId) {
    return ResponseEntity.ok(service.hasSchedule(classeId));
    }
  @PostMapping
  public ResponseEntity<?> create(@RequestBody GenerateScheduleRequestDTO request) {
    try {
      Long scheduleId = service.generateSchedule(request.getClasseId(), request.getProgrammeId());
      return ResponseEntity.ok(java.util.Map.of("scheduleId", scheduleId));
    } catch (Exception e) {
      return ResponseEntity.badRequest().body(e.getMessage());
    }
  }

  @GetMapping("/{programmeId}/pdf/{scheduleId}")
  public ResponseEntity<byte[]> getPdfForProgramme(
          @PathVariable Long programmeId,
          @PathVariable Long scheduleId) {

    // 2. Générer le PDF avec le scheduleId
    byte[] pdf = service.generateSchedulePdf(scheduleId);

    return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition", "inline; filename=\"emploi_programme_" + programmeId + ".pdf\"")
            .body(pdf);
  }

  @GetMapping("/teachers/{teacherId}")
  public ResponseEntity<?> teacherView(@PathVariable Long teacherId,
                                       @RequestParam String year) {
    return ResponseEntity.ok(service.getTeacherSchedule(teacherId, year));
  }
  @GetMapping
public ResponseEntity<?> getSchedulesByClassId(@RequestParam Long classId, @RequestParam String year) {
    return ResponseEntity.ok(service.getSchedulesByClassId(classId, year));
}
}
