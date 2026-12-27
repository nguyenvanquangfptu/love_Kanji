package com.kanjimastery.backend.service;

import com.kanjimastery.backend.model.JlptLevel;
import com.kanjimastery.backend.dto.KanjiRequest;
import com.kanjimastery.backend.dto.KanjiResponse;
import com.kanjimastery.backend.exception.BadRequestException;
import com.kanjimastery.backend.model.ExampleSentenceSource;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.Tag;
import com.kanjimastery.backend.model.WordCharacter;
import com.kanjimastery.backend.repository.KanjiRepository;
import com.kanjimastery.backend.repository.TagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KanjiServiceTest {

    @Mock
    private KanjiRepository kanjiRepository;

    @Mock
    private TagRepository tagRepository;

    @Mock
    private StrokeCounter strokeCounter;

    @Spy
    private Clock clock = Clock.systemDefaultZone();

    @InjectMocks
    private KanjiService kanjiService;

    @BeforeEach
    void countStrokes() {
        lenient().when(strokeCounter.count(any())).thenReturn(new StrokeCounter.Count(12, List.of()));
    }

    private final Tag lesson29 = Tag.builder().id(29L).name("N4-29").build();
    private final Tag lesson27 = Tag.builder().id(27L).name("N4-27").build();
    // 開く (ひらく) đã có ở bài 27.
    private final Kanji open = Kanji.builder().id(1L).character("開く").reading("ひらく").meaning("Mở [lớp]")
            .hanViet("KHAI").strokeCount(12).jlptLevel(JlptLevel.N4).tags(new HashSet<>(Set.of(lesson27))).build();

    @Test
    void create_shouldAllowSameWordWithAnotherMeaning_whenItBelongsToAnotherLesson() {
        when(kanjiRepository.findAllByCharacter("開く")).thenReturn(List.of(open));
        when(tagRepository.findAllById(List.of(29L))).thenReturn(List.of(lesson29));
        when(kanjiRepository.save(any(Kanji.class))).thenAnswer(invocation -> invocation.getArgument(0));

        KanjiResponse created = kanjiService.create(request("開く", "あく", 29L));

        assertThat(created.getReading()).isEqualTo("あく");
        assertThat(created.getTags()).extracting("name").containsExactly("N4-29");
    }

    @Test
    void create_shouldReject_whenSameWordIsAlreadyInThatLesson() {
        when(kanjiRepository.findAllByCharacter("開く")).thenReturn(List.of(open));

        assertThatThrownBy(() -> kanjiService.create(request("開く", "あく", 27L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("N4-27");
        verify(kanjiRepository, never()).save(any());
    }

    @Test
    void create_shouldReject_whenDuplicateHasNoLesson() {
        when(kanjiRepository.findAllByCharacter("開く")).thenReturn(List.of(open));

        assertThatThrownBy(() -> kanjiService.create(request("開く", "あく")))
                .isInstanceOf(BadRequestException.class);
        verify(kanjiRepository, never()).save(any());
    }

    @Test
    void update_shouldNotConflictWithItself() {
        when(kanjiRepository.findById(1L)).thenReturn(Optional.of(open));
        when(kanjiRepository.findAllByCharacter("開く")).thenReturn(List.of(open));
        when(tagRepository.findAllById(List.of(27L))).thenReturn(List.of(lesson27));
        when(kanjiRepository.save(any(Kanji.class))).thenAnswer(invocation -> invocation.getArgument(0));

        KanjiResponse updated = kanjiService.update(1L, request("開く", "ひらく", 27L));

        assertThat(updated.getReading()).isEqualTo("ひらく");
    }

    @Test
    void create_shouldSplitTheHanVietIntoItsCharacters() {
        KanjiRequest bank = request("銀行", "ぎんこう");
        bank.setHanViet("ngân  hàng");
        ArgumentCaptor<Kanji> saved = ArgumentCaptor.forClass(Kanji.class);
        when(kanjiRepository.save(saved.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        kanjiService.create(bank);

        assertThat(saved.getValue().getCharacterParts())
                .containsExactly(new WordCharacter("銀", "NGÂN"), new WordCharacter("行", "HÀNG"));
    }

    @Test
    void update_shouldDropTheOldCharacters_whenTheNewHanVietNoLongerFits() {
        Kanji bank = Kanji.builder().id(2L).character("銀行").reading("ぎんこう").hanViet("NGÂN HÀNG").meaning("Ngân hàng")
                .strokeCount(20).jlptLevel(JlptLevel.N5)
                .characterParts(new ArrayList<>(List.of(new WordCharacter("銀", "NGÂN"), new WordCharacter("行", "HÀNG"))))
                .build();
        when(kanjiRepository.findById(2L)).thenReturn(Optional.of(bank));
        when(kanjiRepository.save(any(Kanji.class))).thenAnswer(invocation -> invocation.getArgument(0));
        KanjiRequest oneSyllable = request("銀行", "ぎんこう");
        oneSyllable.setHanViet("NGÂN");

        kanjiService.update(2L, oneSyllable);

        assertThat(bank.getCharacterParts()).isEmpty();
    }

    @Test
    void create_shouldCountStrokesFromTheTable_ignoringTheNumberEntered() {
        when(strokeCounter.count("銀行")).thenReturn(new StrokeCounter.Count(20, List.of()));
        ArgumentCaptor<Kanji> saved = ArgumentCaptor.forClass(Kanji.class);
        when(kanjiRepository.save(saved.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        kanjiService.create(request("銀行", "ぎんこう"));

        assertThat(saved.getValue().getStrokeCount()).as("14 + 6, không phải 12 nhập tay").isEqualTo(20);
    }

    @Test
    void create_shouldKeepTheNumberEntered_onlyWhenACharacterHasNoStrokeCount() {
        when(strokeCounter.count("𠮟る")).thenReturn(new StrokeCounter.Count(0, List.of("𠮟")));
        ArgumentCaptor<Kanji> saved = ArgumentCaptor.forClass(Kanji.class);
        when(kanjiRepository.save(saved.capture())).thenAnswer(invocation -> invocation.getArgument(0));

        kanjiService.create(request("𠮟る", "しかる"));

        assertThat(saved.getValue().getStrokeCount()).isEqualTo(12);

        KanjiRequest withoutCount = request("𠮟る", "しかる");
        withoutCount.setStrokeCount(null);
        assertThatThrownBy(() -> kanjiService.create(withoutCount))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("𠮟");
    }

    @Test
    void updateHanViet_shouldWriteItUppercase_andSplitItIntoTheCharacters() {
        Kanji word = Kanji.builder().id(3L).character("落ち込む").reading("おちこむ").hanViet("LẠC NHẬP").meaning("Suy sụp")
                .strokeCount(17).jlptLevel(JlptLevel.N2).build();
        when(kanjiRepository.findById(3L)).thenReturn(Optional.of(word));
        when(kanjiRepository.save(any(Kanji.class))).thenAnswer(invocation -> invocation.getArgument(0));

        kanjiService.updateHanViet(3L, " lạc   vào ");

        assertThat(word.getHanViet()).isEqualTo("LẠC VÀO");
        assertThat(word.getCharacterParts())
                .containsExactly(new WordCharacter("落", "LẠC"), new WordCharacter("込", "VÀO"));
    }

    @Test
    void updateHanViet_shouldRefuse_whenTheSyllablesDoNotMatchTheCharacters() {
        Kanji word = Kanji.builder().id(3L).character("落ち込む").hanViet("LẠC VÀO").meaning("Suy sụp")
                .strokeCount(17).jlptLevel(JlptLevel.N2).build();
        when(kanjiRepository.findById(3L)).thenReturn(Optional.of(word));

        assertThatThrownBy(() -> kanjiService.updateHanViet(3L, "LẠC"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("COUNT_MISMATCH");
        assertThat(word.getHanViet()).isEqualTo("LẠC VÀO");
        verify(kanjiRepository, never()).save(any());
    }

    @Test
    void update_shouldMarkAnEditedSentenceAsManual_andKeepTheSourceOfAnUnchangedOne() {
        Kanji station = Kanji.builder().id(4L).character("駅").reading("えき").hanViet("DỊCH").meaning("Nhà ga")
                .exampleSentence("駅まで歩きます。").exampleSentenceSource(ExampleSentenceSource.AI).strokeCount(14)
                .jlptLevel(JlptLevel.N5).build();
        when(kanjiRepository.findById(4L)).thenReturn(Optional.of(station));
        when(kanjiRepository.save(any(Kanji.class))).thenAnswer(invocation -> invocation.getArgument(0));
        KanjiRequest sameSentence = request("駅", "えき");
        sameSentence.setExampleSentence("駅まで歩きます。");

        kanjiService.update(4L, sameSentence);
        assertThat(station.getExampleSentenceSource()).as("câu AI chưa sửa: vẫn là AI").isEqualTo(ExampleSentenceSource.AI);

        KanjiRequest edited = request("駅", "えき");
        edited.setExampleSentence("駅で友だちを待ちます。");
        kanjiService.update(4L, edited);
        assertThat(station.getExampleSentenceSource()).isEqualTo(ExampleSentenceSource.MANUAL);
    }

    private static KanjiRequest request(String character, String reading, Long... tagIds) {
        KanjiRequest request = new KanjiRequest();
        request.setCharacter(character);
        request.setReading(reading);
        request.setHanViet("KHAI");
        request.setStrokeCount(12);
        request.setJlptLevel("N4");
        request.setMeaning("Mở");
        request.setTagIds(List.of(tagIds));
        return request;
    }

    @Test
    void search_shouldReturnTheWordsOfTheChosenLessons_ignoringTheOtherFilters() {
        org.springframework.data.domain.Pageable page = org.springframework.data.domain.PageRequest.of(0, 50);
        when(kanjiRepository.findByTagIds(List.of(5L, 6L), page)).thenReturn(org.springframework.data.domain.Page.empty());

        assertThat(kanjiService.search("N2", "abc", 9L, List.of(5L, 6L, 5L), page)).isEmpty();
        verify(kanjiRepository, never()).search(any(), any(), any(), any());
    }
}
