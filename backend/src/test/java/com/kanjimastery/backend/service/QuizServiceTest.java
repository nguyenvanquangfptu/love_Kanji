package com.kanjimastery.backend.service;

import com.kanjimastery.backend.model.JlptLevel;
import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.config.RateLimitProperties;
import com.kanjimastery.backend.dto.QuizQuestionResponse;
import com.kanjimastery.backend.dto.RubySegment;
import com.kanjimastery.backend.exception.BadRequestException;
import com.kanjimastery.backend.exception.TooManyRequestsException;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.User;
import com.kanjimastery.backend.model.QuizWordGroup;
import com.kanjimastery.backend.repository.KanjiRepository;
import com.kanjimastery.backend.service.LearnerHistory.WordHistory;
import com.kanjimastery.backend.service.LearnerHistoryService.PastMistake;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    private static final Long TAG_ID = 5L;
    private static final Long USER_ID = 7L;
    private static final String ADAPTIVE = QuizService.MODE_ADAPTIVE;

    @Mock
    private KanjiRepository kanjiRepository;
    @Mock
    private SentenceGenerationService sentenceGenerationService;
    @Mock
    private RateLimiterService rateLimiter;
    @Mock
    private UserService userService;
    @Mock
    private LearnerHistoryService learnerHistoryService;
    @Mock
    private SrsService srsService;

    private final QuizDistractorGenerator distractors = new QuizDistractorGenerator();
    // Nạp từ điển Kuromoji một lần cho cả lớp test.
    private static final FuriganaService furigana = new FuriganaService();
    private QuizService quizService;

    // 乾く đã thất bại 2 lần gần đây; 渇く chưa có câu; 固い đã có câu ví dụ.
    private final Kanji failedWord = word(1L, "乾く", "かわく", null);
    private final Kanji missingWord = word(2L, "渇く", "かわく", null);
    private final Kanji readyWord = word(3L, "固い", "かたい", "この肉は固い。");

    @BeforeEach
    void setUp() {
        RateLimitProperties properties = new RateLimitProperties();
        properties.getQuiz().setLimit(30);
        properties.getQuiz().setWindowSeconds(60);
        quizService = new QuizService(kanjiRepository, sentenceGenerationService, rateLimiter, properties,
                new QuestionBuilder(kanjiRepository, distractors), userService, learnerHistoryService, srsService,
                furigana);
        lenient().when(userService.getByUsername("taro")).thenReturn(User.builder().id(USER_ID).build());
        lenient().when(learnerHistoryService.load(eq(USER_ID), anyCollection()))
                .thenAnswer(invocation -> LearnerHistory.empty(LocalDateTime.now()));
        lenient().when(learnerHistoryService.pastMistakes(eq(USER_ID), anyCollection())).thenReturn(Map.of());
    }

    @AfterEach
    void tearDown() {
        quizService.shutdownExecutor();
    }

    @Test
    void generate_shouldRejectRequest_whenUserExceedsQuizLimit() {
        when(rateLimiter.tryAcquire("ratelimit:quiz:taro", 30, Duration.ofSeconds(60))).thenReturn(false);

        assertThatThrownBy(() -> quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null))
                .isInstanceOf(TooManyRequestsException.class);
        verifyNoInteractions(kanjiRepository, sentenceGenerationService);
    }

    @Test
    void generate_shouldRejectUnknownMode() {
        assertThatThrownBy(() -> quizService.generate("taro", TAG_ID, null, 10, "hard", false, null))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(rateLimiter, kanjiRepository);
    }

    @Test
    void generate_shouldSplitTheQuizByMode_andTellWhyEachWordWasPicked() {
        givenQuizAllowed();
        List<Kanji> lesson = IntStream.rangeClosed(1, 30)
                .mapToObj(i -> word((long) i, "語" + i, "ご" + i, "語" + i + "を使う。"))
                .toList();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(lesson);
        // 10 từ đầu đang sửa, 20 từ còn lại chưa gặp (không có từ ôn lại - suất đó được bù).
        Map<Long, MistakeTracker.Status> statuses = new HashMap<>();
        for (long id = 1; id <= 10; id++) {
            statuses.put(id, fixing(0));
        }
        when(learnerHistoryService.load(eq(USER_ID), anyCollection())).thenReturn(history(statuses));

        assertThat(groups(quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 3L, QuizWordGroup.NEW, 7L));
        assertThat(groups(quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_FIX, false, null)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 8L, QuizWordGroup.NEW, 2L));
        List<QuizQuestionResponse> newWords = quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_NEW,
                false, null);
        assertThat(groups(newWords))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 2L, QuizWordGroup.NEW, 8L));
        assertThat(newWords).filteredOn(question -> question.getGroup() == QuizWordGroup.FIXING)
                .allSatisfy(question -> assertThat(question.getKanjiId()).isLessThanOrEqualTo(10));
    }

    @Test
    void generate_shouldTakeNewWordsInLessonOrder_forTheChosenLessons() {
        givenQuizAllowed();
        List<Kanji> words = IntStream.rangeClosed(1, 30)
                .mapToObj(i -> word((long) i, "語" + i, "ご" + i, "語" + i + "を使う。"))
                .toList();
        when(kanjiRepository.findAllByTagIds(List.of(40L, 41L))).thenReturn(words);
        // Bài đầu tiên chứa các từ 30, 29, ...: thứ tự bài khác thứ tự id.
        when(kanjiRepository.findIdsInLessonOrder(List.of(40L, 41L)))
                .thenReturn(LongStream.rangeClosed(1, 30).map(i -> 31 - i).boxed().toList());

        List<QuizQuestionResponse> questions = quizService.generate("taro", null, null, 10, QuizService.MODE_NEW,
                false, null, List.of(40L, 41L), QuizService.ANSWER_CHOICE);

        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId)
                .containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(21, 30).boxed().toList());
    }

    @Test
    void generate_shouldRefuse_whenEveryWordOfTheLessonRestsToday() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(failedWord, readyWord));
        MistakeTracker.Status stubborn = new MistakeTracker.Status(MistakeTracker.Stage.STUBBORN,
                LocalDate.now().minusDays(1), 3, 0, 0, false);
        when(learnerHistoryService.load(eq(USER_ID), anyCollection()))
                .thenReturn(history(Map.of(1L, stubborn, 3L, fixingDoneToday())));

        assertThatThrownBy(() -> quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(QuizService.NOTHING_LEFT_TODAY);
        // Ngẫu nhiên vẫn hỏi được.
        assertThat(quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_RANDOM, false, null)).hasSize(2);
    }

    @Test
    void generate_shouldAllowARetryInTheQuiz_onlyWhileTheWordStaysWithinTheDailyLimit() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(failedWord, missingWord, readyWord));
        // Hôm nay 乾く đã trả lời 3 lần, 渇く 4 lần (vẫn chưa xong): hỏi thêm một lần + hỏi lại là 5 và 6 lần.
        when(learnerHistoryService.load(eq(USER_ID), anyCollection()))
                .thenReturn(history(Map.of(1L, fixing(3), 2L, fixing(4))));

        Map<Long, Boolean> retryAllowed = quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null).stream()
                .collect(Collectors.toMap(QuizQuestionResponse::getKanjiId, QuizQuestionResponse::isRetryAllowed));

        assertThat(retryAllowed).containsExactlyInAnyOrderEntriesOf(Map.of(1L, true, 2L, false, 3L, true));
    }

    @Test
    void generate_shouldAskEveryWordWithKanjiToBeTyped_withoutSendingItsReadingOrMeaning() {
        givenQuizAllowed();
        Kanji see = word(4L, "見", "み(る)", null);
        when(kanjiRepository.findAllByFilters(null, TAG_ID))
                .thenReturn(List.of(readyWord, see, kanaWord(5L, "テレビ", "Ti vi")));

        List<QuizQuestionResponse> questions = quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_RANDOM,
                false, null, QuizService.ANSWER_TYPING);

        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId).containsExactlyInAnyOrder(3L, 4L);
        assertThat(questions).allSatisfy(question -> {
            assertThat(question.getDirection()).isEqualTo(QuizDirection.TYPE_READING);
            assertThat(question.getChoices()).isEmpty();
            assertThat(question.getCorrectIndex()).isEqualTo(-1);
            assertThat(question.getReading()).isNull();
            assertThat(question.getMeaning()).isNull();
        });
        // Chữ Hán đơn có đuôi trong ngoặc của cách đọc thì hỏi kèm đuôi; câu ví dụ chứa từ được giữ để gạch chân.
        assertThat(questions).filteredOn(question -> question.getKanjiId() == 4L).singleElement()
                .extracting(QuizQuestionResponse::getPrompt).isEqualTo("見る");
        assertThat(questions).filteredOn(question -> question.getKanjiId() == 3L).singleElement()
                .extracting(QuizQuestionResponse::getSentence).isEqualTo("この肉は固い。");
        // Furigana của từ được gõ chính là đáp án: không gửi, các từ khác trong câu vẫn có.
        assertThat(questions).filteredOn(question -> question.getKanjiId() == 3L).singleElement()
                .extracting(QuizQuestionResponse::getSentenceRuby).asInstanceOf(InstanceOfAssertFactories.list(RubySegment.class))
                .contains(new RubySegment("固い", null, true), new RubySegment("肉", "にく", false))
                .extracting(RubySegment::ruby).doesNotContain("かた", "かたい");
    }

    @Test
    void generate_shouldGiveTheSentenceFurigana_butNotToTheWordWhoseReadingIsAsked() {
        givenQuizAllowed();
        List<Kanji> lesson = IntStream.rangeClosed(1, 30)
                .mapToObj(i -> word((long) i, "語" + i, "ご" + i, "毎日語" + i + "を使う。"))
                .toList();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(lesson);

        List<QuizQuestionResponse> questions = quizService.generate("taro", TAG_ID, null, 30, QuizService.MODE_RANDOM,
                false, null);

        assertThat(questions).extracting(QuizQuestionResponse::getDirection).contains(QuizDirection.KANJI_TO_READING);
        assertThat(questions).allSatisfy(question -> {
            List<RubySegment> segments = question.getSentenceRuby();
            assertThat(segments.stream().map(RubySegment::text).collect(Collectors.joining()))
                    .isEqualTo(question.getSentence());
            assertThat(segments).first().isEqualTo(new RubySegment("毎日", "まいにち", false));
            // Hỏi cách đọc: từ được hỏi không có furigana. Hỏi cách viết: câu đã thay từ đó bằng hiragana.
            assertThat(segments).filteredOn(RubySegment::target).singleElement()
                    .isEqualTo(new RubySegment(question.getPrompt(), null, true));
        });
    }

    @Test
    void generate_shouldBlankTheWordOutOfItsSentence_forClozeQuestions_offeringWordsAsChoices() {
        givenQuizAllowed();
        Kanji angry = word(10L, "怒る", "おこる", "母はとても怒っていた。");
        Kanji cry = word(11L, "泣く", "なく", "子どもが泣いている。");
        Kanji laugh = word(12L, "笑う", "わらう", null);
        Kanji run = word(13L, "走る", "はしる", null);
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(angry, cry, laugh, run));

        List<QuizQuestionResponse> questions = quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_RANDOM,
                false, null, QuizService.ANSWER_CLOZE);

        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId).as("chỉ từ có câu ví dụ")
                .containsExactlyInAnyOrder(10L, 11L);
        QuizQuestionResponse question = questions.stream().filter(q -> q.getKanjiId() == 10L).findFirst().orElseThrow();
        assertThat(question.getDirection()).isEqualTo(QuizDirection.CLOZE);
        assertThat(question.getSentence()).as("che cả phần chia đi kèm").isEqualTo("母はとても（　　）。");
        assertThat(question.getChoices()).hasSize(4).contains("怒る", "泣く", "笑う", "走る");
        assertThat(question.getChoices().get(question.getCorrectIndex())).isEqualTo("怒る");
        assertThat(question.getSentenceRuby()).noneMatch(RubySegment::target)
                .extracting(RubySegment::text).doesNotContain("怒");
        verifyNoInteractions(sentenceGenerationService);
    }

    @Test
    void generate_shouldAskMeaningsWithoutAnySentence_forListeningQuestions() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID))
                .thenReturn(List.of(readyWord, missingWord, kanaWord(5L, "テレビ", "Ti vi"), failedWord));

        List<QuizQuestionResponse> questions = quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_RANDOM,
                false, null, QuizService.ANSWER_LISTENING);

        assertThat(questions).hasSize(4).allSatisfy(question -> {
            assertThat(question.getDirection()).isEqualTo(QuizDirection.LISTENING);
            assertThat(question.getSentence()).isNull();
            assertThat(question.getChoices().get(question.getCorrectIndex())).isEqualTo(question.getMeaning());
        });
        verifyNoInteractions(sentenceGenerationService);
    }

    @Test
    void generate_shouldAskTheWordsOfTheChosenLessons_andRefuseLessonsWithoutWords() {
        givenQuizAllowed();
        List<Kanji> lessons = IntStream.rangeClosed(1, 12)
                .mapToObj(i -> word((long) i, "語" + i, "ご" + i, null))
                .toList();
        when(kanjiRepository.findAllByTagIds(List.of(40L, 41L))).thenReturn(lessons);

        List<QuizQuestionResponse> questions = quizService.generate("taro", null, null, 10, QuizService.MODE_RANDOM,
                false, null, List.of(40L, 41L), QuizService.ANSWER_TYPING);

        assertThat(questions).hasSize(10).allSatisfy(question ->
                assertThat(question.getDirection()).isEqualTo(QuizDirection.TYPE_READING));
        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId).allMatch(id -> id >= 1 && id <= 12);
        verify(kanjiRepository, never()).findAllByFilters(any(), any());

        when(kanjiRepository.findAllByTagIds(List.of(42L))).thenReturn(List.of());
        assertThatThrownBy(() -> quizService.generate("taro", null, null, 10, ADAPTIVE, false, null, List.of(42L),
                QuizService.ANSWER_CHOICE)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void generate_shouldRefuseClozeQuiz_whenNoWordHasASentence() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(failedWord, missingWord));

        assertThatThrownBy(() -> quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null,
                QuizService.ANSWER_CLOZE)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void generate_shouldRefuseTypingQuiz_whenNoWordHasKanji_andUnknownAnswerKinds() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(kanaWord(5L, "テレビ", "Ti vi")));

        assertThatThrownBy(() -> quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null,
                QuizService.ANSWER_TYPING)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null, "voice"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void generate_shouldNotReadLearningHistory_inRandomMode_onlyTodaysAnswersForRetries() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(readyWord, failedWord));
        when(learnerHistoryService.answersToday(eq(USER_ID), anyCollection())).thenReturn(Map.of(3L, 4));

        List<QuizQuestionResponse> questions = quizService.generate("taro", TAG_ID, null, 10, QuizService.MODE_RANDOM,
                false, null);

        assertThat(questions).hasSize(2).allSatisfy(question -> assertThat(question.getGroup()).isNull());
        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId, QuizQuestionResponse::isRetryAllowed)
                .containsExactlyInAnyOrder(tuple(3L, false), tuple(1L, true));
        verify(learnerHistoryService, never()).load(anyLong(), anyCollection());
    }

    @Test
    void generate_shouldOnlyAskTheLearnersHardWords_whenAsked_evenStubbornOnes() {
        givenQuizAllowed();
        when(srsService.hardWordIds(USER_ID)).thenReturn(List.of(1L, 3L));
        when(kanjiRepository.findAllById(List.of(1L, 3L))).thenReturn(List.of(failedWord, readyWord));
        // Từ cứng đầu nghỉ ở trắc nghiệm thường nhưng vẫn được luyện khi người học tự mở trang Từ khó.
        MistakeTracker.Status stubborn = new MistakeTracker.Status(MistakeTracker.Stage.STUBBORN,
                LocalDate.now().minusDays(1), 3, 0, 0, false);
        when(learnerHistoryService.load(eq(USER_ID), anyCollection()))
                .thenReturn(history(Map.of(1L, stubborn, 3L, stubborn)));

        List<QuizQuestionResponse> questions = quizService.generate("taro", TAG_ID, "N3", 10, ADAPTIVE, true, null);

        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId).containsExactlyInAnyOrder(1L, 3L);
        assertThat(questions).allSatisfy(question -> assertThat(question.getGroup()).isNull());
        verify(kanjiRepository, never()).findAllByFilters(any(), any());
    }

    @Test
    void generate_shouldAskExactlyTheGivenWords_withDistractorsFromTheirLessons() {
        givenQuizAllowed();
        when(kanjiRepository.findAllById(Set.of(1L, 3L))).thenReturn(List.of(failedWord, readyWord));
        List<Kanji> lessonmates = IntStream.rangeClosed(10, 20)
                .mapToObj(i -> word((long) i, "語" + i, "ご" + i, null))
                .toList();
        when(kanjiRepository.findLessonmatesOf(Set.of(1L, 3L))).thenReturn(lessonmates);

        List<QuizQuestionResponse> questions = quizService.generate("taro", null, null, 2, ADAPTIVE, false,
                List.of(3L, 1L, 3L));

        assertThat(questions).extracting(QuizQuestionResponse::getKanjiId).containsExactlyInAnyOrder(1L, 3L);
        assertThat(questions).allSatisfy(question -> assertThat(question.getChoices()).hasSize(4));
        verify(srsService, never()).hardWordIds(any());
    }

    @Test
    void generate_shouldRejectHardWordQuiz_whenTheLearnerHasNoHardWords() {
        givenQuizAllowed();
        when(srsService.hardWordIds(USER_ID)).thenReturn(List.of());
        when(kanjiRepository.findAllById(List.of())).thenReturn(List.of());

        assertThatThrownBy(() -> quizService.generate("taro", null, null, 10, ADAPTIVE, true, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void generate_shouldNotSendWordsThatFailedRecently() {
        givenLessonWithGeminiAnswer(Optional.of(Map.of()));

        quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Kanji>> batch = ArgumentCaptor.forClass(List.class);
        verify(sentenceGenerationService).generateSentences(batch.capture());
        assertThat(batch.getValue()).extracting(Kanji::getId).containsExactly(2L);
    }

    @Test
    void generate_shouldRecordFailure_whenGeminiAnsweredWithoutAUsableSentence() {
        givenLessonWithGeminiAnswer(Optional.of(Map.of()));

        quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null);

        verify(rateLimiter).increment("sentence:failures:2", Duration.ofHours(24));
    }

    @Test
    void generate_shouldNotRecordFailure_whenGeminiDidNotAnswer() {
        givenLessonWithGeminiAnswer(Optional.empty());

        quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null);

        verify(rateLimiter, never()).increment(startsWith("sentence:failures:"), any());
    }

    @Test
    void generate_shouldSaveNewSentence_andNotCountItAsFailure() {
        givenLessonWithGeminiAnswer(Optional.of(Map.of(2L, "のどが渇く。")));

        quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null);

        verify(kanjiRepository).saveExampleSentenceIfAbsent(2L, "のどが渇く。");
        verify(rateLimiter, never()).increment(startsWith("sentence:failures:"), any());
    }

    @Test
    void generate_shouldKeepInterruptFlag_whenInterruptedWhileWaitingForSentences() throws InterruptedException {
        CountDownLatch asked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        givenLessonWithGemini(invocation -> {
            asked.countDown();
            release.await();
            return Optional.empty();
        });

        try {
            Thread.currentThread().interrupt();
            try {
                assertThat(quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null)).isNotNull();
                assertThat(Thread.currentThread().isInterrupted()).as("cờ interrupt phải được giữ lại").isTrue();
            } finally {
                Thread.interrupted();
            }
            // generate() thôi chờ ngay vì bị interrupt, có khi trước cả lúc luồng nền gọi tới Gemini giả: đợi lời gọi đó
            // để test không kết thúc sớm hơn (Mockito sẽ báo stub "không dùng tới").
            assertThat(asked.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            release.countDown();
        }
    }

    @Test
    void generate_shouldCapQuestionCount_forAWholeLevel() {
        givenQuizAllowed();
        List<Kanji> level = IntStream.rangeClosed(1, 80)
                .mapToObj(i -> word((long) i, "語" + i, "ご" + i, null))
                .toList();
        when(kanjiRepository.findAllByTagNamePrefix("N3-%")).thenReturn(level);

        assertThat(quizService.generate("taro", null, "n3", 1000, ADAPTIVE, false, null)).hasSize(50);
    }

    @Test
    void generate_shouldOfferLookAlikeSpellings_butNotAnExistingWordReadTheSameWay() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(word(10L, "検査", "けんさ", null)));
        // Giả sử kho từ vựng có một từ viết 険査 cũng đọc けんさ: đáp án đó cũng "đúng", không được đưa vào.
        when(kanjiRepository.findAllByCharacterIn(anyCollection())).thenReturn(List.of(word(99L, "険査", "けんさ", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.READING_TO_KANJI);

        assertThat(question.getChoices()).hasSize(4).contains("検査").doesNotContain("険査");
        assertThat(question.getChoices()).filteredOn(choice -> !choice.equals("検査"))
                .allSatisfy(choice -> assertThat(distractors.lookAlikeSpellings("検査")).contains(choice));
    }

    @Test
    void generate_shouldSkipLookAlikeSpelling_whenAnyRowOfThatSpellingReadsTheSame() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(word(10L, "検査", "けんさ", null)));
        // 険査 có hai dòng: dòng đọc khác đứng trước không được che mất dòng cũng đọc けんさ.
        when(kanjiRepository.findAllByCharacterIn(anyCollection()))
                .thenReturn(List.of(word(98L, "険査", "けんせい", null), word(99L, "険査", "けんさ", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.READING_TO_KANJI);

        assertThat(question.getChoices()).contains("検査").doesNotContain("険査");
    }

    @Test
    void generate_shouldNotOfferTheMeaningOfAnotherRowOfTheSameWord() {
        givenQuizAllowed();
        Kanji light = kanaWord(40L, "つく", "Sáng [điện ~]");
        Kanji stick = kanaWord(41L, "つく", "Dính");
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(light, stick,
                kanaWord(42L, "はる", "Dán"), kanaWord(43L, "すく", "Vắng"), kanaWord(44L, "やむ", "Tạnh")));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.MEANING, "つく");

        assertThat(question.getChoices()).hasSize(4).contains("Dán", "Vắng", "Tạnh");
        assertThat(question.getChoices()).containsOnlyOnce(question.getMeaning());
        assertThat(question.getChoices()).filteredOn(choice -> choice.equals("Sáng [điện ~]") || choice.equals("Dính")).hasSize(1);
    }

    @Test
    void generate_shouldFillMissingLookAlikes_withWordsSharingTheOkurigana_butNotHomophones() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(
                word(30L, "厚い", "あつい", null), word(31L, "暑い", "あつい", null),
                word(32L, "高い", "たかい", null), word(33L, "若い", "わかい", null),
                word(34L, "交番", "こうばん", null), word(35L, "調査", "ちょうさ", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.READING_TO_KANJI, "厚い");

        // 厚 chỉ có một chữ trông giống (原) - hai đáp án còn lại là tính từ 〜い, không phải danh từ hay 暑い cùng âm.
        assertThat(question.getChoices()).containsExactlyInAnyOrder("厚い", "原い", "高い", "若い");
    }

    @Test
    void generate_shouldOfferSoundTrapReadings_beforeReadingsOfOtherWords() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID))
                .thenReturn(List.of(word(20L, "周辺", "しゅうへん", null), word(21L, "書類", "しょるい", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.KANJI_TO_READING, "周辺");

        assertThat(question.getChoices()).hasSize(4).contains("しゅうへん").doesNotContain("しょるい");
        assertThat(question.getChoices()).filteredOn(choice -> !choice.equals("しゅうへん"))
                .allSatisfy(choice -> assertThat(distractors.trapReadings("しゅうへん", "周辺")).contains(choice));
    }

    @Test
    void generate_shouldOfferTheLearnersOwnPastMistake_beforeSoundTraps() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID))
                .thenReturn(List.of(word(20L, "周辺", "しゅうへん", null), word(21L, "書類", "しょるい", null)));
        givenPastMistakes(20L, QuizDirection.KANJI_TO_READING, new PastMistake("しょるい", 3));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.KANJI_TO_READING, "周辺");

        // Không có lịch sử thì しょるい bị cách đọc bẫy đẩy ra (xem test trên); người học từng chọn nó 3 lần nên phải có.
        assertThat(question.getChoices()).hasSize(4).contains("しゅうへん", "しょるい");
        assertThat(question.getPersonalTrap()).isEqualTo("しょるい");
        assertThat(question.getPersonalTrapCount()).isEqualTo(3);
        assertThat(question.getPersonalTrapReading()).isNull();
    }

    @Test
    void generate_shouldShowReadingAndMeaning_whenThePastMistakeIsARealWord() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(word(60L, "待つ", "まつ", null)));
        givenPastMistakes(60L, QuizDirection.READING_TO_KANJI, new PastMistake("持つ", 2));
        when(kanjiRepository.findAllByCharacterIn(anyCollection())).thenReturn(List.of(word(61L, "持つ", "もつ", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.READING_TO_KANJI, "待つ");

        assertThat(question.getChoices()).contains("待つ", "持つ");
        assertThat(question.getPersonalTrap()).isEqualTo("持つ");
        assertThat(question.getPersonalTrapReading()).isEqualTo("もつ");
        assertThat(question.getPersonalTrapMeaning()).isEqualTo("nghĩa của 持つ");
    }

    @Test
    void generate_shouldDropAPastMistake_thatIsAlsoCorrect() {
        givenQuizAllowed();
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(word(70L, "会う", "あう", null)));
        // Người học từng chọn 合う - nhưng kho có từ 合う cũng đọc あう, nên đáp án đó cũng "đúng".
        givenPastMistakes(70L, QuizDirection.READING_TO_KANJI, new PastMistake("合う", 4));
        when(kanjiRepository.findAllByCharacterIn(anyCollection())).thenReturn(List.of(word(71L, "合う", "あう", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.READING_TO_KANJI, "会う");

        assertThat(question.getChoices()).contains("会う").doesNotContain("合う");
        assertThat(question.getPersonalTrap()).isNull();
    }

    @Test
    void generate_shouldDropAPastMistake_thatIsTheReadingOfAnotherRowOfTheSameWord() {
        givenQuizAllowed();
        Kanji aku = word(50L, "開く", "あく", null);
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(aku));
        givenPastMistakes(50L, QuizDirection.KANJI_TO_READING, new PastMistake("ひらく", 2));
        when(kanjiRepository.findAllByCharacterIn(anyCollection())).thenReturn(List.of(aku, word(51L, "開く", "ひらく", null)));

        QuizQuestionResponse question = firstQuestionAsking(QuizDirection.KANJI_TO_READING, "開く");

        assertThat(question.getChoices()).contains("あく").doesNotContain("ひらく");
        assertThat(question.getPersonalTrap()).isNull();
    }

    private void givenPastMistakes(Long kanjiId, QuizDirection direction, PastMistake... mistakes) {
        when(learnerHistoryService.pastMistakes(eq(USER_ID), anyCollection()))
                .thenReturn(Map.of(kanjiId, Map.of(direction, List.of(mistakes))));
    }

    /** Hướng hỏi được chọn ngẫu nhiên - tạo lại tới khi gặp câu cần kiểm tra (xác suất trượt 2^-100). */
    private QuizQuestionResponse firstQuestionAsking(QuizDirection direction, String... character) {
        for (int attempt = 0; attempt < 100; attempt++) {
            for (QuizQuestionResponse question : quizService.generate("taro", TAG_ID, null, 10, ADAPTIVE, false, null)) {
                if (question.getDirection().equals(direction)
                        && (character.length == 0 || question.getCharacter().equals(character[0]))) {
                    return question;
                }
            }
        }
        throw new AssertionError("Không sinh được câu hỏi " + direction);
    }

    private void givenQuizAllowed() {
        when(rateLimiter.tryAcquire("ratelimit:quiz:taro", 30, Duration.ofSeconds(60))).thenReturn(true);
    }

    /** Lịch sử chỉ có vòng sửa từ sai; từ có trạng thái thì đã từng trả lời. */
    private static LearnerHistory history(Map<Long, MistakeTracker.Status> statuses) {
        Map<Long, WordHistory> words = new HashMap<>();
        statuses.keySet().forEach(id -> words.put(id, new WordHistory(Map.of(), LocalDateTime.now().minusDays(1))));
        return new LearnerHistory(LocalDateTime.now(), Map.of(), words, Map.of(), statuses);
    }

    /** Đang sửa từ hôm qua, hôm nay đã trả lời {@code answersToday} lần mà chưa xong. */
    private static MistakeTracker.Status fixing(int answersToday) {
        return new MistakeTracker.Status(MistakeTracker.Stage.FIXING, LocalDate.now().minusDays(1), 1, 0,
                answersToday, false);
    }

    private static MistakeTracker.Status fixingDoneToday() {
        return new MistakeTracker.Status(MistakeTracker.Stage.FIXING, LocalDate.now().minusDays(1), 1, 1, 1, true);
    }

    private static Map<QuizWordGroup, Long> groups(List<QuizQuestionResponse> questions) {
        return questions.stream().collect(Collectors.groupingBy(QuizQuestionResponse::getGroup, Collectors.counting()));
    }

    private void givenLessonWithGeminiAnswer(Optional<Map<Long, String>> answer) {
        givenLessonWithGemini(invocation -> answer);
    }

    private void givenLessonWithGemini(Answer<Optional<Map<Long, String>>> answer) {
        when(rateLimiter.tryAcquire("ratelimit:quiz:taro", 30, Duration.ofSeconds(60))).thenReturn(true);
        when(kanjiRepository.findAllByFilters(null, TAG_ID)).thenReturn(List.of(failedWord, missingWord, readyWord));
        when(sentenceGenerationService.isEnabled()).thenReturn(true);
        when(rateLimiter.counts(anyList())).thenAnswer(invocation -> invocation.<List<String>>getArgument(0).stream()
                .map(key -> key.equals("sentence:failures:1") ? 2L : 0L)
                .toList());
        when(sentenceGenerationService.generateSentences(anyList())).thenAnswer(answer);
    }

    private static Kanji word(Long id, String character, String reading, String sentence) {
        return Kanji.builder()
                .id(id)
                .character(character)
                .reading(reading)
                .hanViet("")
                .meaning("nghĩa của " + character)
                .jlptLevel(JlptLevel.N3)
                .strokeCount(10)
                .exampleSentence(sentence)
                .build();
    }

    /** Từ chỉ có kana: không có cách đọc riêng nên luôn được hỏi nghĩa. */
    private static Kanji kanaWord(Long id, String character, String meaning) {
        return Kanji.builder()
                .id(id)
                .character(character)
                .hanViet("")
                .meaning(meaning)
                .jlptLevel(JlptLevel.N4)
                .strokeCount(0)
                .build();
    }
}
