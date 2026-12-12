package com.bugscope.repository;

import com.bugscope.model.Bug;
import com.bugscope.model.BugStatusHistory;
import com.bugscope.model.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BugStatusHistoryRepository extends JpaRepository<BugStatusHistory, Long> {

    List<BugStatusHistory> findByBugOrderByChangedAtAsc(Bug bug);

    void deleteByBugProject(Project project);
}
