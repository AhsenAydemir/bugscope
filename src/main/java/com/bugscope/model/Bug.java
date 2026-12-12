package com.bugscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Bir tester'in raporladigi hata kaydi. */
@Entity
@Table(name = "bugs")
@Getter
@Setter
@NoArgsConstructor
public class Bug {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 4000)
    private String description;

    @Column(length = 4000)
    private String stepsToReproduce;

    @Column(length = 2000)
    private String expectedResult;

    @Column(length = 2000)
    private String actualResult;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BugStatus status = BugStatus.OPEN;

    @ManyToOne(optional = false)
    private Project project;

    /** Hatayi raporlayan kullanici (tester). */
    @ManyToOne(optional = false)
    private User reporter;

    /** Hataya atanmis developer (bos olabilir). */
    @ManyToOne
    private User assignee;

    /** Developer'in cozum aciklamasi. */
    @Column(length = 2000)
    private String resolutionNote;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
