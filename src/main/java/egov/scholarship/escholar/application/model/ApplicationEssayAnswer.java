package egov.scholarship.escholar.application.model;

import egov.scholarship.escholar.scholarship.model.ScholarshipEssayPrompt;
import egov.scholarship.escholar.shared.security.AesStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** Stores a student's essay response for an application prompt. */
@Entity
@Table(
        name = "application_essay_answers",
        indexes = {
                @Index(name = "idx_essay_answers_prompt_id", columnList = "prompt_id")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_essay_answer",
                        columnNames = {"application_id", "prompt_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationEssayAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Application that contains this essay response. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    /** Essay prompt being answered. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prompt_id", nullable = false)
    private ScholarshipEssayPrompt prompt;

    /** Encrypted essay response written by the student. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "answer_text", nullable = false, columnDefinition = "TEXT")
    private String answerText;

    @Column(name = "word_count", nullable = false)
    private Integer wordCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;
}