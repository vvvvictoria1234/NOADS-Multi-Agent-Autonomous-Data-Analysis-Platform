package com.noads.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Pending or answered Human-in-the-Loop checkpoint. business-layer §3.6.
 *
 * Created when Python emits a `hil_request` SSE event mid-run. Status flips
 * to ANSWERED when the user posts to /sessions/{sid}/hil/{cid}, or TIMEOUT
 * if the configured noads.hil.timeout-seconds elapses (currently disabled
 * by default per business-layer §9.1).
 */
@Entity
@Table(
        name = "hil_requests",
        indexes = {
                @Index(name = "idx_hil_session", columnList = "session_id, checkpoint_no")
        }
)
public class HilRequest {

    public enum Status { PENDING, ANSWERED, TIMEOUT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "checkpoint_no", nullable = false)
    private Integer checkpointNo;

    @Column(columnDefinition = "TEXT")
    private String prompt;

    @Column(name = "context_json", columnDefinition = "TEXT")
    private String contextJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.PENDING;

    @Column(columnDefinition = "TEXT")
    private String answer;

    @Column(name = "answered_at")
    private Instant answeredAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Integer getCheckpointNo() { return checkpointNo; }
    public void setCheckpointNo(Integer checkpointNo) { this.checkpointNo = checkpointNo; }
    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public String getContextJson() { return contextJson; }
    public void setContextJson(String contextJson) { this.contextJson = contextJson; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }
    public Instant getAnsweredAt() { return answeredAt; }
    public void setAnsweredAt(Instant answeredAt) { this.answeredAt = answeredAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
