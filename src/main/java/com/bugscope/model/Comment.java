package com.bugscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Hata kaydina yazilan yorum. */
@Entity
@Table(name = "comments")
@Getter
@Setter
@NoArgsConstructor
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Bug bug;

    @ManyToOne(optional = false)
    private User author;

    @Column(nullable = false, length = 2000)
    private String content;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public Comment(Bug bug, User author, String content) {
        this.bug = bug;
        this.author = author;
        this.content = content;
        this.createdAt = LocalDateTime.now();
    }
}
