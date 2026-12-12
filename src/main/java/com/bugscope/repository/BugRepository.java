package com.bugscope.repository;

import com.bugscope.model.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BugRepository extends JpaRepository<Bug, Long> {

    List<Bug> findAllByOrderByCreatedAtDesc();

    List<Bug> findByProjectOrderByCreatedAtDesc(Project project);

    List<Bug> findByProjectInOrderByCreatedAtDesc(Collection<Project> projects);

    List<Bug> findByReporterOrderByCreatedAtDesc(User reporter);

    /** Ayni projede ayni basliga sahip, hala aktif bir hata var mi? (mukerrer kayit kontrolu) */
    boolean existsByProjectAndTitleIgnoreCaseAndStatusNotIn(Project project, String title, Collection<BugStatus> statuses);

    void deleteByProject(Project project);
}
