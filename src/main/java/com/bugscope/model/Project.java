package com.bugscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/**
 * Hatalarin bagli oldugu yazilim projesi.
 * members: projeye atanmis tester ve developer'lar (project_members tablosu).
 * Uye olmayan kullanici projenin hatalarini goremez.
 */
@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 1000)
    private String description;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "project_members",
            joinColumns = @JoinColumn(name = "project_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> members = new HashSet<>();

    public Project(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public boolean hasMember(User user) {
        return user != null && members.stream().anyMatch(m -> m.getId().equals(user.getId()));
    }
}
