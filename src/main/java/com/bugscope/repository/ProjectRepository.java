package com.bugscope.repository;

import com.bugscope.model.Project;
import com.bugscope.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    /** Kullanicinin uye oldugu projeler. */
    List<Project> findByMembersContaining(User user);

    boolean existsByNameIgnoreCase(String name);
}
