package com.bugscope.service;

import com.bugscope.model.*;
import com.bugscope.repository.BugRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * SimilarBugService unit testleri.
 * Kelime cikarma (kok + esanlamli) ve Jaccard benzerligi kurallari test edilir.
 */
@ExtendWith(MockitoExtension.class)
class SimilarBugServiceTest {

    @Mock
    private BugRepository bugRepository;

    private SimilarBugService similarBugService;

    private User tester;
    private Project project;

    @BeforeEach
    void setUp() {
        similarBugService = new SimilarBugService(bugRepository);
        tester = TestData.user(4, Role.TESTER);
        project = TestData.project(1, tester);
    }

    private Bug bug(long id, String title, String description) {
        Bug b = TestData.bug(id, project, tester, BugStatus.OPEN);
        b.setTitle(title);
        b.setDescription(description);
        return b;
    }

    // ---- keywords(): metni anahtar kelimelere cevirme ----

    @Test
    @DisplayName("Turkce karakterler sadelestirilir ve kelimelerin ilk 4 harfi kok olur")
    void keywordsNormalizesTurkishAndTakesRoots() {
        Set<String> words = SimilarBugService.keywords("Ödeme ekranı ÇÖKÜYOR");

        // odeme -> odem, ekrani -> ekra, cokuyor -> coku -> (esanlamli) hata
        assertThat(words).containsExactlyInAnyOrder("odem", "ekra", "hata");
    }

    @Test
    @DisplayName("Esanlamlilar ayni koke iner: login = giris, password = sifre, page = sayfa")
    void synonymsAreMappedToSameRoot() {
        assertThat(SimilarBugService.keywords("login")).isEqualTo(SimilarBugService.keywords("giriş"));
        assertThat(SimilarBugService.keywords("password")).isEqualTo(SimilarBugService.keywords("şifre"));
        assertThat(SimilarBugService.keywords("page")).isEqualTo(SimilarBugService.keywords("sayfa"));
        assertThat(SimilarBugService.keywords("error")).isEqualTo(SimilarBugService.keywords("hata"));
    }

    @Test
    @DisplayName("Anlamsiz kelimeler (ve, ile, bir) ve 3 harften kisa kelimeler atilir")
    void stopWordsAndShortWordsAreIgnored() {
        Set<String> words = SimilarBugService.keywords("ve ile bir ok ab giris");

        assertThat(words).containsExactly("giri");
    }

    @Test
    @DisplayName("Bos veya null metin bos kume dondurur")
    void nullTextGivesEmptySet() {
        assertThat(SimilarBugService.keywords(null)).isEmpty();
        assertThat(SimilarBugService.keywords("   ")).isEmpty();
    }

    // ---- similarity(): Jaccard benzerligi ----

    @Test
    @DisplayName("Jaccard benzerligi = ortak kelime / toplam kelime")
    void similarityIsJaccard() {
        assertThat(SimilarBugService.similarity(Set.of("a", "b", "c"), Set.of("b", "c", "d")))
                .isCloseTo(0.5, within(0.0001)); // ortak 2 / toplam 4
        assertThat(SimilarBugService.similarity(Set.of("a"), Set.of("a"))).isEqualTo(1.0);
        assertThat(SimilarBugService.similarity(Set.of("a"), Set.of("b"))).isEqualTo(0.0);
        assertThat(SimilarBugService.similarity(Set.of(), Set.of("a"))).isEqualTo(0.0);
    }

    // ---- findSimilar(): projedeki benzer hatalari bulma ----

    @Test
    @DisplayName("Farkli kelimelerle yazilsa da (login/giris, sifre/parola) benzer hata bulunur")
    void findsSimilarBugWithSynonyms() {
        Bug existing = bug(10, "Giriş ekranında hata", "Yanlış parola girince sistem çöküyor");
        when(bugRepository.findByProjectOrderByCreatedAtDesc(project)).thenReturn(List.of(existing));

        List<Bug> result = similarBugService.findSimilar(project, "Login page crash", "Wrong password");

        assertThat(result).containsExactly(existing);
    }

    @Test
    @DisplayName("Esik degerinin (%30) altinda kalan hatalar listelenmez")
    void bugsBelowThresholdAreNotReturned() {
        Bug unrelated = bug(11, "Rapor PDF indirilemiyor", "Raporlar menusunden indirme calismiyor");
        when(bugRepository.findByProjectOrderByCreatedAtDesc(project)).thenReturn(List.of(unrelated));

        List<Bug> result = similarBugService.findSimilar(project, "Login ekrani acilmiyor", "Giris butonu calismiyor");

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Sonuclar en benzerden baslayarak siralanir")
    void resultsAreSortedBySimilarity() {
        Bug lessSimilar = bug(12, "Giris ekrani yavas", "Profil fotografi yuklenmiyor");
        Bug mostSimilar = bug(13, "Giris ekrani yavas", "Giris ekrani yavas");
        when(bugRepository.findByProjectOrderByCreatedAtDesc(project)).thenReturn(List.of(lessSimilar, mostSimilar));

        List<Bug> result = similarBugService.findSimilar(project, "Giris ekrani yavas", "");

        assertThat(result).containsExactly(mostSimilar, lessSimilar);
    }

    @Test
    @DisplayName("En fazla 5 benzer hata dondurulur")
    void returnsAtMostFiveResults() {
        List<Bug> bugs = new ArrayList<>();
        for (long i = 1; i <= 7; i++) {
            bugs.add(bug(i, "Login sayfasi hata", "Login sayfasi hata"));
        }
        when(bugRepository.findByProjectOrderByCreatedAtDesc(project)).thenReturn(bugs);

        assertThat(similarBugService.findSimilar(project, "Login sayfasi hata", "")).hasSize(5);
    }

    @Test
    @DisplayName("Yeni raporda anlamli kelime yoksa veritabanina hic sorgu atilmaz")
    void emptyInputDoesNotQueryRepository() {
        List<Bug> result = similarBugService.findSimilar(project, "ve bir", "ile");

        assertThat(result).isEmpty();
        verify(bugRepository, never()).findByProjectOrderByCreatedAtDesc(any());
    }
}
