package com.platform.modules.review;

import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.review.dto.ReviewAnswerResponse;
import com.platform.modules.review.dto.ReviewQuestionsResponse;
import com.platform.modules.review.dto.ReviewSummaryResponse;
import com.platform.modules.review.dto.SubmitReviewAnswerRequest;
import com.platform.modules.review.entity.QuestionReview;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReviewServiceTest {

    @Mock QuestionReviewRepository repository;
    @Mock QuestionRepository questionRepository;
    @Mock ExamRepository examRepository;
    @Mock UserRepository userRepository;

    private ReviewService service() {
        return new ReviewService(repository, questionRepository, examRepository, userRepository,
            org.mockito.Mockito.mock(com.platform.shared.service.StudyStreakService.class));
    }

    private final UUID uid = UUID.randomUUID();
    private final UUID qid = UUID.randomUUID();
    private final UUID aId = UUID.randomUUID(); // correta
    private final UUID bId = UUID.randomUUID(); // errada

    private void withUser() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(
            User.builder().id(uid).name("Ana").email("ana@x.com").passwordHash("h").build()));
    }

    private Question question(String type) {
        QuestionOption a = new QuestionOption();
        a.setAnswerId(aId); a.setLabel("A"); a.setStatement("Alt A");
        a.setCorrect(true); a.setPosition(0); a.setComment("por isso A");
        QuestionOption b = new QuestionOption();
        b.setAnswerId(bId); b.setLabel("B"); b.setStatement("Alt B");
        b.setCorrect(false); b.setPosition(1); b.setComment("B errada");
        Question q = new Question();
        q.setQuestionId(qid); q.setStatement("stmt"); q.setSubject("Matemática");
        q.setDifficulty("MEDIUM"); q.setQuestionType(type); q.setOptions(List.of(a, b));
        return q;
    }

    private QuestionReview review(int box) {
        return QuestionReview.builder().userId(uid).questionId(qid).box(box)
            .nextDueAt(Instant.now()).wrongCount(1).build();
    }

    // ── recordWrong ──
    @Test
    void recordWrong_novo_criaCaixa1() {
        when(repository.findByUserIdAndQuestionId(uid, qid)).thenReturn(Optional.empty());
        ArgumentCaptor<QuestionReview> cap = ArgumentCaptor.forClass(QuestionReview.class);

        service().recordWrong(uid, qid, ReviewService.SRC_SIMULADO);

        verify(repository).save(cap.capture());
        assertEquals(1, cap.getValue().getBox());
        assertEquals(1, cap.getValue().getWrongCount());
        assertEquals(ReviewService.SRC_SIMULADO, cap.getValue().getLastSource());
        assertNull(cap.getValue().getMasteredAt());
    }

    @Test
    void recordWrong_existente_resetaParaCaixa1() {
        QuestionReview r = review(4);
        r.setMasteredAt(Instant.now());
        r.setWrongCount(2);
        when(repository.findByUserIdAndQuestionId(uid, qid)).thenReturn(Optional.of(r));

        service().recordWrong(uid, qid, ReviewService.SRC_TRILHA);

        assertEquals(1, r.getBox());
        assertNull(r.getMasteredAt());
        assertEquals(3, r.getWrongCount());
        verify(repository).save(r);
    }

    @Test
    void recordWrong_nulo_naoFazNada() {
        service().recordWrong(null, qid, ReviewService.SRC_DAILY);
        verifyNoInteractions(repository);
    }

    // ── getSummary ──
    @Test
    void getSummary_contaDueETotal() {
        withUser();
        when(repository.countByUserIdAndMasteredAtIsNull(uid)).thenReturn(5L);
        when(repository.countByUserIdAndMasteredAtIsNullAndNextDueAtLessThanEqual(eq(uid), any())).thenReturn(3L);

        ReviewSummaryResponse s = service().getSummary("ana@x.com");

        assertEquals(3L, s.due());
        assertEquals(5L, s.total());
    }

    // ── getNext ── (sem gabarito)
    @Test
    void getNext_devolveQuestoesSemGabarito() {
        withUser();
        when(repository.findByUserIdAndMasteredAtIsNullAndNextDueAtLessThanEqualOrderByNextDueAtAsc(eq(uid), any(), any()))
            .thenReturn(List.of(review(1)));
        when(questionRepository.findWithOptionsByIds(anyList())).thenReturn(List.of(question("single")));

        ReviewQuestionsResponse res = service().getNext("ana@x.com", 20);

        assertEquals(1, res.items().size());
        assertEquals(2, res.items().get(0).options().size());
        assertEquals("Matemática", res.items().get(0).subject());
    }

    // ── answer: SRS ──
    @Test
    void answer_correto_sobeCaixa() {
        withUser();
        QuestionReview r = review(2);
        when(repository.findByUserIdAndQuestionId(uid, qid)).thenReturn(Optional.of(r));
        when(questionRepository.findWithOptionsById(qid)).thenReturn(Optional.of(question("single")));

        ReviewAnswerResponse res = service().answer("ana@x.com", qid.toString(),
            new SubmitReviewAnswerRequest(aId.toString(), null));

        assertTrue(res.correct());
        assertFalse(res.mastered());
        assertEquals(3, r.getBox());          // 2 -> 3
        assertEquals(aId.toString(), res.correctOptionId());
    }

    @Test
    void answer_correto_naUltimaCaixa_domina() {
        withUser();
        QuestionReview r = review(5);
        when(repository.findByUserIdAndQuestionId(uid, qid)).thenReturn(Optional.of(r));
        when(questionRepository.findWithOptionsById(qid)).thenReturn(Optional.of(question("single")));

        ReviewAnswerResponse res = service().answer("ana@x.com", qid.toString(),
            new SubmitReviewAnswerRequest(aId.toString(), null));

        assertTrue(res.correct());
        assertTrue(res.mastered());
        assertNotNull(r.getMasteredAt());
    }

    @Test
    void answer_errado_resetaCaixa1() {
        withUser();
        QuestionReview r = review(4);
        when(repository.findByUserIdAndQuestionId(uid, qid)).thenReturn(Optional.of(r));
        when(questionRepository.findWithOptionsById(qid)).thenReturn(Optional.of(question("single")));

        ReviewAnswerResponse res = service().answer("ana@x.com", qid.toString(),
            new SubmitReviewAnswerRequest(bId.toString(), null)); // marca a errada

        assertFalse(res.correct());
        assertFalse(res.mastered());
        assertEquals(1, r.getBox());
        // gabarito + comentário revelados
        assertTrue(res.options().stream().anyMatch(o -> o.correct() && o.comment() != null));
    }
}
