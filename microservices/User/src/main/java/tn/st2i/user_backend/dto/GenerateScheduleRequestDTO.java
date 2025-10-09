package tn.st2i.user_backend.dto;

public class GenerateScheduleRequestDTO {
    private Long classeId;
    private Long programmeId;

    // Constructeur par défaut obligatoire pour Jackson
    public GenerateScheduleRequestDTO() {}

    public Long getClasseId() {
        return classeId;
    }

    public void setClasseId(Long classeId) {
        this.classeId = classeId;
    }

    public Long getProgrammeId() {
        return programmeId;
    }

    public void setProgrammeId(Long programmeId) {
        this.programmeId = programmeId;
    }
}
