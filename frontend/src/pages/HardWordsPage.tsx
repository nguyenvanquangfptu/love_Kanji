import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Lightbulb, ListChecks, PartyPopper, RotateCcw } from 'lucide-react'
import { srsApi } from '@/api/srs'
import { extractErrorMessage } from '@/api/client'
import type { HardWord, WordCharacter } from '@/api/types'
import { PageHeader } from '@/components/PageHeader'
import { EmptyState } from '@/components/EmptyState'
import { SpeakButton } from '@/components/SpeakButton'
import { MemoryAidPanel } from '@/components/MemoryAidPanel'
import { CharacterChips } from '@/components/CharacterChips'
import { SentenceWithTarget } from '@/components/SentenceWithTarget'
import { useCharacterParts } from '@/lib/characters'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Alert } from '@/components/ui/alert'
import { PageSpinner } from '@/components/ui/spinner'
import { answersWithMeaning, useQuizStart } from '@/lib/quizStart'

/**
 * Từ người học sai đi sai lại: từ cứng đầu (sai ở 3 ngày khác nhau khi đang sửa - tạm nghỉ ở trắc nghiệm thường) và từ
 * quên nhiều lần khi lật thẻ. Học lại bằng cách khác (Hán Việt từng chữ, mẹo nhớ, câu ví dụ, từ hay nhầm) rồi luyện
 * riêng bằng trắc nghiệm chỉ gồm những từ này.
 */
export function HardWordsPage() {
  const navigate = useNavigate()
  const quiz = useQuizStart()
  const { data, isLoading, isError, error } = useQuery({ queryKey: ['srs', 'hard-words'], queryFn: srsApi.getHardWords })
  const words = data?.words ?? []
  const { data: characterParts } = useCharacterParts(words.map(({ kanji }) => kanji.id))
  const hasStubborn = words.some((word) => word.stubborn)

  return (
    <div>
      {quiz.dialog}
      <PageHeader
        title="Từ khó của tôi"
        subtitle={
          data
            ? `Từ sai ở ${data.stubbornMissedDays} ngày khác nhau khi đang sửa, hoặc quên từ ${data.lapseThreshold} lần khi lật thẻ - học lại bằng cách khác để dứt điểm.`
            : undefined
        }
        action={
          words.length > 0 && (
            <Button onClick={() => quiz.start('/study/quiz?hardWords=1')}>
              <ListChecks className="h-5 w-5" strokeWidth={2.5} />
              Luyện trắc nghiệm
            </Button>
          )
        }
      />

      {isLoading && <PageSpinner />}
      {isError && <Alert>{extractErrorMessage(error)}</Alert>}
      {data && words.length === 0 && (
        <EmptyState
          icon={PartyPopper}
          iconClassName="bg-accent-soft text-accent-dark"
          title="Chưa có từ khó nào"
          description="Từ nào bạn sai ở nhiều ngày, hay quên đi quên lại khi lật thẻ, sẽ được gom vào đây để luyện riêng."
          action={
            <Button size="lg" onClick={() => navigate('/flashcards')}>
              <RotateCcw className="h-5 w-5" /> Về Ôn tập
            </Button>
          }
        />
      )}

      {hasStubborn && (
        <p className="mb-3 flex items-start gap-2 rounded-2xl border-2 border-orange/30 bg-orange-soft px-4 py-3 text-sm font-semibold text-orange-dark">
          <Lightbulb className="mt-0.5 h-4 w-4 shrink-0" />
          <span>
            Từ cứng đầu tạm không xuất hiện trong trắc nghiệm thường - lặp lại mãi một cách không giúp nhớ thêm. Hãy đọc
            Hán Việt từng chữ, viết mẹo nhớ, xem câu ví dụ, rồi bấm Luyện trắc nghiệm: nhớ được 2 ngày (cả ngày không sai
            lần nào) là từ trở lại bình thường.
          </span>
        </p>
      )}

      <div className="flex flex-col gap-2">
        {words.map((word) => (
          <HardWordCard
            key={word.kanji.id}
            word={word}
            lapseThreshold={data?.lapseThreshold ?? 0}
            characterParts={characterParts?.[word.kanji.id]}
          />
        ))}
      </div>
    </div>
  )
}

function HardWordCard({
  word,
  lapseThreshold,
  characterParts,
}: {
  word: HardWord
  lapseThreshold: number
  characterParts: WordCharacter[] | undefined
}) {
  const { kanji, lapseCount, personalNote, stubborn, missedDays, goodDaysNeeded, confusedWith, confusedTimes } = word
  // Nhầm khi hỏi nghĩa thì đáp án đã chọn là tiếng Việt.
  const confusedWithMeaning = word.confusedDirection !== null && answersWithMeaning(word.confusedDirection)
  return (
    <Card className="p-3">
      <div className="flex items-center gap-3">
        <div className="flex min-w-[4.5rem] shrink-0 flex-col items-center">
          {kanji.reading && <span className="font-jp text-xs font-bold text-secondary-dark">{kanji.reading}</span>}
          <span className="font-jp text-2xl font-bold">{kanji.character}</span>
        </div>
        <div className="min-w-0 flex-1">
          <CharacterChips hanViet={kanji.hanViet} parts={characterParts} className="text-muted-foreground" />
          <p className="text-sm font-semibold">{kanji.meaning}</p>
        </div>
        <div className="flex shrink-0 flex-col items-end gap-1">
          {stubborn && (
            <Badge variant="orange">Sai {missedDays} ngày</Badge>
          )}
          {lapseCount >= lapseThreshold && <Badge variant="destructive">Quên {lapseCount} lần</Badge>}
        </div>
        <SpeakButton text={kanji.reading ?? kanji.character} />
      </div>
      {stubborn && (
        <p className="mt-2 text-xs font-bold text-muted-foreground">
          Cần nhớ thêm {goodDaysNeeded} ngày (cả ngày không sai lần nào) để trở lại trắc nghiệm thường.
        </p>
      )}
      {confusedWith && (
        <p className="mt-2 rounded-xl bg-muted px-3 py-2 text-sm font-semibold">
          Hay nhầm với{' '}
          {confusedWithMeaning ? (
            <span className="font-bold">“{confusedWith}”</span>
          ) : (
            <span className="font-jp font-bold">「{confusedWith}」</span>
          )}{' '}
          ({confusedTimes} lần) - so hai từ với nhau trước khi luyện.
        </p>
      )}
      {kanji.exampleSentence && (
        <div className="mt-2 flex items-start gap-1 rounded-xl border-2 border-border px-3 py-1.5">
          <p className="flex-1 font-jp text-base leading-loose">
            <SentenceWithTarget sentence={kanji.exampleSentence} target={kanji.character} />
          </p>
          <SpeakButton text={kanji.exampleSentence} className="-mr-1" />
        </div>
      )}
      <MemoryAidPanel kanjiId={kanji.id} mnemonic={kanji.mnemonic} personalNote={personalNote} className="mt-3" />
    </Card>
  )
}
