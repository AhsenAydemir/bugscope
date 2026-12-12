package com.bugscope.repository;

import com.bugscope.model.Bug;
import com.bugscope.model.BugStatus;
import com.bugscope.model.Project;
import com.bugscope.model.Severity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BugRepository extends JpaRepository<Bug, Long> {

    List<Bug> findByProjectOrderByCreatedAtDesc(Project project);

    List<Bug> findByProjectAndSeverityOrderByCreatedAtDesc(Project project, Severity severity);

    /** Ayni projede ayni basliga sahip, hala aktif bir hata var mi? (mukerrer kayit kontrolu) */
    boolean existsByProjectAndTitleIgnoreCaseAndStatusNotIn(Project project, String title, Collection<BugStatus> statuses);
}
