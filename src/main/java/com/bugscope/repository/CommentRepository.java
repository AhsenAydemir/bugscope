package com.bugscope.repository;

import com.bugscope.model.Bug;
import com.bugscope.model.Comment;
import com.bugscope.model.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByBugOrderByCreatedAtAsc(Bug bug);

    void deleteByBugProject(Project project);
}
