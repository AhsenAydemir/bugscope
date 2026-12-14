package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.*;
import com.bugscope.repository.CommentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** CommentService unit testleri: kim yorum yazabilir, bos yorum engeli. */
@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepository;
    @Mock
    private BugService bugService;

    private CommentService commentService;

    private User developer;
    private User reporter;
    private User otherTester;
    private Bug bug;

    @BeforeEach
    void setUp() {
        commentService = new CommentService(commentRepository, bugService);
        developer = TestData.user(2, Role.DEVELOPER);
        reporter = TestData.user(4, Role.TESTER);
        otherTester = TestData.user(5, Role.TESTER);
        Project project = TestData.project(1, developer, reporter, otherTester);
        bug = TestData.bug(10, project, reporter, BugStatus.OPEN);
    }

    @Test
    @DisplayName("Hatayi raporlayan tester kendi raporuna yorum yazabilir; bosluklar kirpilir")
    void reporterCanComment() {
        when(bugService.getBug(10L, reporter)).thenReturn(bug);
        when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> inv.getArgument(0));

        Comment comment = commentService.addComment(10L, "  Hala tekrar ediyor  ", reporter);

        assertThat(comment.getContent()).isEqualTo("Hala tekrar ediyor");
        assertThat(comment.getAuthor()).isEqualTo(reporter);
        assertThat(comment.getBug()).isEqualTo(bug);
    }

    @Test
    @DisplayName("DEVELOPER erisebildigi hataya yorum yazabilir")
    void developerCanComment() {
        when(bugService.getBug(10L, developer)).thenReturn(bug);
        when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> inv.getArgument(0));

        Comment comment = commentService.addComment(10L, "Inceliyorum", developer);

        assertThat(comment.getAuthor()).isEqualTo(developer);
    }

    @Test
    @DisplayName("TESTER baskasinin raporuna yorum yazamaz")
    void otherTesterCannotComment() {
        // getBug bu tester'i zaten engeller; burada CommentService'in kendi kontrolunu de test ediyoruz
        when(bugService.getBug(10L, otherTester)).thenReturn(bug);

        assertThatThrownBy(() -> commentService.addComment(10L, "Bende de oluyor", otherTester))
                .isInstanceOf(AccessDeniedException.class);
        verify(commentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Bos veya sadece bosluktan olusan yorum kaydedilmez")
    void blankCommentIsRejected() {
        when(bugService.getBug(10L, developer)).thenReturn(bug);

        assertThatThrownBy(() -> commentService.addComment(10L, "   ", developer))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> commentService.addComment(10L, null, developer))
                .isInstanceOf(BusinessException.class);
        verify(commentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Hataya erisimi olmayan kullanici yorum yazamaz (BugService engeller)")
    void noAccessToBugMeansNoComment() {
        when(bugService.getBug(10L, otherTester)).thenThrow(new AccessDeniedException("yetki yok"));

        assertThatThrownBy(() -> commentService.addComment(10L, "Yorum", otherTester))
                .isInstanceOf(AccessDeniedException.class);
        verify(commentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Yorumlar repository'den eskiden yeniye sirali gelir")
    void getCommentsDelegatesToRepository() {
        Comment c1 = new Comment(bug, reporter, "ilk");
        Comment c2 = new Comment(bug, developer, "ikinci");
        when(commentRepository.findByBugOrderByCreatedAtAsc(bug)).thenReturn(List.of(c1, c2));

        assertThat(commentService.getComments(bug)).containsExactly(c1, c2);
    }
}
