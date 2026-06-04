package egov.scholarship.escholar.scholarship.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Defines an essay question for a scholarship program. */
@Entity
@Table(
        name = "scholarship_essay_prompts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_essay_order",
                        columnNames = {"scholarship_id", "sort_order"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ScholarshipEssayPrompt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Scholarship program that asks this essay prompt. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scholarship_id", nullable = false)
    private Scholarship scholarship;

    @Column(nullable = false, length = 500)
    private String prompt;

    @Column(name = "max_words", nullable = false)
    private Integer maxWords = 500;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;
}