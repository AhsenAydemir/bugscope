package com.bugscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Her durum degisikligi tarih ve kullanici bilgisiyle burada saklanir (dokuman 4.3). */
@Entity
@Table(name = "bug_status_history")
@Getter
@Setter
@NoArgsConstructor
public class BugStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Bug bug;

    /** Ilk kayitta (hata olusturulurken) bos olur. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private BugStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BugStatus toStatus;

    @ManyToOne(optional = false)
    private User changedBy;

    @Column(nullable = false)
    private LocalDateTime changedAt;

    @Column(length = 1000)
    private String note;

    public BugStatusHistory(Bug bug, BugStatus fromStatus, BugStatus toStatus, User changedBy, String note) {
        this.bug = bug;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.note = note;
        this.changedAt = LocalDateTime.now();
    }
}
