package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.Bug;
import com.bugscope.model.Comment;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.repository.CommentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final BugService bugService;

    /** TESTER sadece kendi raporuna, DEVELOPER/ADMIN erisebildigi her hataya yorum yazar. */
    @Transactional
    public Comment addComment(Long bugId, String content, User actor) {
        Bug bug = bugService.getBug(bugId, actor);
        if (content == null || content.isBlank()) {
            throw new BusinessException("Yorum bos olamaz.");
        }
        if (actor.getRole() == Role.TESTER && !bug.getReporter().getId().equals(actor.getId())) {
            throw new AccessDeniedException("TESTER sadece kendi raporuna yorum yazabilir.");
        }
        return commentRepository.save(new Comment(bug, actor, content.trim()));
    }

    public List<Comment> getComments(Bug bug) {
        return commentRepository.findByBugOrderByCreatedAtAsc(bug);
    }
}
