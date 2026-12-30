import { useRef, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { MobileHeader } from '../../components/MobileHeader'
import { Skeleton } from '../home/BlockState'
import { useRoadmap } from '../home/api'
import type { SectionItem } from '../home/types'
import { LessonXp } from '../gamification/LessonXp'
import { PracticeSession } from '../practice/PracticePage'
import { StepsLesson } from '../lessonSteps/StepsLesson'
import { useCatalogDetail, useLesson, useLessonProgress, type GlossaryEntry, type LessonDetail, type LessonProgress } from './api'
import { FinishedCard } from './FinishedCard'
import { LessonError } from './LessonStates'
import { NextItemButton } from './NextItem'
import { fromCatalog, fromRoadmap, LessonSidebar, type TopicView } from './LessonSidebar'
import type { LessonStatus } from './status'
import { itemHref, nextItem } from './unitItems'
import { UnitNextContext, unitQuery } from './unitNext'
import { btnNeutral, btnPrimary, chip, chipTone } from './ui'
import { useProgressReporting } from './useProgressReporting'
import { SubtitleBlock } from './SubtitleBlock'
import { VideoPlayer, type PlayerControl } from './VideoPlayer'

const EMPTY: GlossaryEntry[] = []

const statusChip: Record<LessonStatus, { text: string; tone: keyof typeof chipTone }> = {
  DONE: { text: 'Đã xem xong', tone: 'success' },
  WATCHING: { text: 'Đang xem', tone: 'brand' },
  NEW: { text: 'Chưa xem', tone: 'plain' },
}

function Watch({ lesson, progress, topic, bankId, reload }: { lesson: LessonDetail; progress?: LessonProgress; topic: TopicView | null; bankId: number | null; reload: () => void }) {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const rawBank = Number(searchParams.get('baiTap'))
  const activeBankId = Number.isFinite(rawBank) && rawBank > 0 ? rawBank : null
  const [drawerOpen, setDrawerOpen] = useState(false)

  // Vị trí bắt đầu chốt một lần: tiến độ cập nhật khi đang xem không được làm video nhảy.
  const [startAt] = useState(() => (progress && !progress.completed ? progress.maxPositionSec : 0))
  const [doneBefore] = useState(() => !!progress?.completed) // đã xem xong từ trước: XP đã nhận lần đó, không báo lại
  const position = useRef<() => number>(() => 0)
  const { onPlay, onPause } = useProgressReporting(lesson.id, !!user && !!lesson.video && activeBankId == null, position)
  const [played, setPlayed] = useState(false)
  const [ended, setEnded] = useState(false)
  const [failed, setFailed] = useState(false)
  const retried = useRef(false)
  const timeRef = useRef<(sec: number) => void>(() => {})
  const control = useRef<PlayerControl | null>(null)
  const playingRef = useRef(false)

  // URL ký hết hạn: lấy lại bài đúng một lần rồi mới báo lỗi.
  const onMediaError = () => {
    if (lesson.video?.source === 'YOUTUBE' || retried.current) return setFailed(true)
    retried.current = true
    reload()
  }

  // Máy chủ quyết định đã xem xong (FR-LMS-03): tua tới cuối chưa tính. Khách không có tiến độ nên dựa vào lúc video hết.
  const status: LessonStatus = progress?.completed || (!user && ended) ? 'DONE' : played || (progress?.maxPositionSec ?? 0) > 0 ? 'WATCHING' : 'NEW'
  const current = topic?.lessons.find((l) => l.id === lesson.id)
  const heading = current ? `Bài ${current.order} · ${lesson.title}` : lesson.title
  const listHref = `/bai-giang/khoa/${lesson.courseId}`

  const selectBank = (bid: number) => {
    setDrawerOpen(false)
    setSearchParams({ baiTap: String(bid) })
  }
  const selectLesson = (lid: number) => {
    setDrawerOpen(false)
    if (lid === lesson.id) setSearchParams({})
    else navigate(`/bai-giang/${lid}`)
  }

  const lessons = topic?.lessons ?? []
  const currentIdx = lessons.findIndex((l) => l.id === lesson.id)
  const prevLesson = currentIdx > 0 ? lessons[currentIdx - 1] : null
  const nextLesson = currentIdx >= 0 && currentIdx + 1 < lessons.length ? lessons[currentIdx + 1] : null
  const doneCount = lessons.filter((l) => (l.id === lesson.id ? status : l.status) === 'DONE').length
  const totalItems = lessons.length + (topic?.banks.length ?? 0) + (topic?.flashcards?.length ?? 0)

  // Unit có phần học: mục kế tiếp theo dãy xen kẽ của unit; unit không chia phần giữ hành vi cũ.
  const sectioned = !!topic?.sectioned
  const cur: SectionItem = activeBankId != null ? { kind: 'BANK', id: activeBankId } : { kind: 'LESSON', id: lesson.id }
  const next = sectioned && topic ? nextItem(topic.items, cur) : null
  const goNext = (it: SectionItem) => {
    if (it.kind === 'BANK') return selectBank(it.id)
    if (it.kind === 'FLASHCARD') return navigate(itemHref({ lessons: [] }, it, lesson.courseId, lesson.topicId))
    selectLesson(it.id)
  }

  const activeBank = activeBankId != null ? topic?.banks.find((b) => b.id === activeBankId) : null

  return (
    <div className="flex flex-1 flex-col gap-5 pb-20 lg:pb-2">
      {/* Mobile Header chuẩn dùng chung + nút mở Lộ trình */}
      <div className="lg:hidden">
        <MobileHeader
          variant="detail"
          backTo={listHref}
          backLabel="Quay lại danh sách bài"
          eyebrow={`${lesson.courseTitle} · ${lesson.topicTitle}`}
          title={activeBank ? activeBank.title : heading}
          right={
            topic ? (
              <button
                type="button"
                onClick={() => setDrawerOpen(true)}
                className="inline-flex min-h-12 items-center md:min-h-9 gap-1 rounded-xl border-[1.5px] border-line bg-surface px-2.5 text-xs font-extrabold text-brand-strong"
              >
                {doneCount}/{totalItems} ▾
              </button>
            ) : undefined
          }
        />
      </div>

      {/* Desktop Header: chỉ giữ đường dẫn gọn, điều hướng đã có ở thanh phải và nút nổi */}
      <div className="hidden items-center justify-between gap-3 lg:flex">
        <nav aria-label="Đường dẫn" className="min-w-0 flex-1 text-sm font-semibold leading-5 text-ink-secondary">
          <Link to="/bai-giang" className="hover:text-ink">Bài giảng</Link>
          {'  /  '}
          <Link to={listHref} className="hover:text-ink">{lesson.courseTitle}</Link>
          {'  /  '}
          <span>{lesson.topicTitle}</span>
        </nav>
      </div>

      <div className="grid flex-1 gap-5 lg:grid-cols-[minmax(0,1fr)_340px] lg:items-stretch lg:gap-6">
        <div className="flex min-w-0 flex-1 flex-col gap-5">
          {activeBankId != null ? (
            // mobile đã có nút này ở thanh dưới
            <UnitNextContext.Provider value={sectioned ? <NextItemButton next={next} go={goNext} listHref={listHref} className="px-5 max-lg:hidden" /> : null}>
              <PracticeSession key={activeBankId} bankId={activeBankId} embedded onExit={() => setSearchParams({})} unitSearch={sectioned ? unitQuery(lesson.courseId, lesson.topicId) : ''} />
            </UnitNextContext.Provider>
          ) : lesson.presentation === 'STEPS' ? (
            <>
              <h1 className="text-2xl font-black leading-[30px] text-ink lg:text-[30px] lg:leading-[38px]">{heading}</h1>
              <StepsLesson
                lessonId={lesson.id}
                next={sectioned ? <NextItemButton next={next} go={goNext} listHref={listHref} className="px-5" />
                  : bankId != null && user ? <button type="button" onClick={() => selectBank(bankId)} className={`${btnPrimary} px-5`}>Làm bài tập tiếp theo →</button>
                    : nextLesson ? <button type="button" onClick={() => selectLesson(nextLesson.id)} className={`${btnPrimary} px-5`}>Bài tiếp theo →</button>
                      : <Link to={listHref} className={`${btnPrimary} px-5`}>Hoàn tất chủ đề →</Link>}
              />
            </>
          ) : (
            <>
              <VideoPlayer
                video={lesson.video}
                startAt={startAt}
                positionRef={position}
                failed={failed}
                onPlay={() => {
                  playingRef.current = true
                  setPlayed(true)
                  onPlay()
                }}
                onPause={() => {
                  playingRef.current = false
                  onPause()
                }}
                onTime={(s) => timeRef.current(s)}
                controlRef={control}
                onEnded={() => setEnded(true)}
                onMediaError={onMediaError}
              />
              {lesson.video && lesson.subtitles && (
                <SubtitleBlock subtitles={lesson.subtitles} glossary={lesson.glossary ?? EMPTY} timeRef={timeRef} control={control} playingRef={playingRef} />
              )}
              <header className="flex flex-col gap-2">
                <div className="flex flex-wrap gap-2">
                  <span className={`${chip} ${chipTone[statusChip[status].tone]}`}>{statusChip[status].text}</span>
                  <span className={`${chip} ${chipTone.plain}`}>{lesson.topicTitle}</span>
                </div>
                <h1 className="text-2xl font-black leading-[30px] text-ink lg:text-[30px] lg:leading-[38px]">{heading}</h1>
              </header>
              {status === 'DONE' && (
                <FinishedCard
                  order={current?.order ?? null}
                  bankId={sectioned ? (next?.kind === 'BANK' ? next.id : null) : bankId}
                  listHref={listHref}
                  onStartBank={user ? selectBank : undefined}
                  onNextLesson={sectioned && next && next.kind !== 'BANK' ? () => goNext(next) : undefined}
                  nextText={next?.kind === 'FLASHCARD' ? 'Học thẻ từ →' : undefined}
                  reward={user ? <LessonXp lessonId={lesson.id} justFinished={!doneBefore} /> : null}
                />
              )}
            </>
          )}
        </div>

        {/* Desktop Right Topic Sidebar */}
        {topic && (
          <div className="hidden lg:block">
            <LessonSidebar
              topic={topic}
              currentId={lesson.id}
              currentStatus={user ? status : null}
              activeBankId={activeBankId}
              onSelectLesson={selectLesson}
              onSelectBank={user ? selectBank : undefined}
            />
          </div>
        )}
      </div>

      {/* Mobile Bottom Action Bar (Focus Mode) */}
      <div className="fixed inset-x-0 bottom-[var(--tab-h,0px)] z-20 flex items-center gap-2.5 border-t border-line bg-surface px-4 py-3 lg:hidden">
        {prevLesson ? (
          <button
            type="button"
            onClick={() => selectLesson(prevLesson.id)}
            className={`${btnNeutral} min-h-11 rounded-xl px-4 text-sm`}
          >
            ← Trước
          </button>
        ) : (
          <Link to={listHref} className={`${btnNeutral} min-h-11 rounded-xl px-4 text-sm`}>
            ← Danh sách
          </Link>
        )}
        {sectioned ? (
          <NextItemButton next={next} go={goNext} listHref={listHref} className="flex-1" />
        ) : activeBankId == null && bankId != null && user ? (
          <button type="button" onClick={() => selectBank(bankId)} className={`${btnPrimary} min-h-11 flex-1 rounded-xl text-sm`}>
            Làm bài tập tiếp theo →
          </button>
        ) : nextLesson ? (
          <button type="button" onClick={() => selectLesson(nextLesson.id)} className={`${btnPrimary} min-h-11 flex-1 rounded-xl text-sm`}>
            Bài tiếp theo →
          </button>
        ) : (
          <Link to={listHref} className={`${btnPrimary} min-h-11 flex-1 rounded-xl text-sm`}>
            Hoàn tất chủ đề →
          </Link>
        )}
      </div>

      {/* Mobile Drawer cho Lộ trình chủ đề (chỉ mở khi bấm 1/5 ▾) */}
      {drawerOpen && topic && (
        <div className="fixed inset-0 z-30 flex items-end bg-black/40 lg:hidden" onClick={() => setDrawerOpen(false)}>
          <div className="max-h-[80dvh] w-full overflow-y-auto rounded-t-[24px] bg-page p-4" onClick={(e) => e.stopPropagation()}>
            <div className="mb-3 flex items-center justify-between">
              <span className="text-sm font-black text-ink">Lộ trình chủ đề</span>
              <button type="button" onClick={() => setDrawerOpen(false)} className="rounded-lg px-3 py-1 text-sm font-extrabold text-brand-strong">
                Đóng ×
              </button>
            </div>
            <LessonSidebar
              topic={topic}
              currentId={lesson.id}
              currentStatus={user ? status : null}
              activeBankId={activeBankId}
              onSelectLesson={selectLesson}
              onSelectBank={user ? selectBank : undefined}
            />
          </div>
        </div>
      )}
    </div>
  )
}

function LessonView({ id }: { id: number }) {
  const { user } = useAuth()
  const lesson = useLesson(id)
  const progress = useLessonProgress(id, !!user)
  const roadmap = useRoadmap(user ? lesson.data?.courseId : undefined)
  const catalog = useCatalogDetail(lesson.data?.courseSlug, !user)

  if (lesson.isError) return <LessonError error={lesson.error} onRetry={() => lesson.refetch()} />
  if (lesson.isPending || (user && progress.isPending)) return <Skeleton className="mt-4 aspect-video w-full max-w-3xl" />

  const d = lesson.data
  const rTopic = roadmap.data?.levels.flatMap((l) => l.topics).find((t) => t.id === d.topicId)
  const topic = rTopic ? fromRoadmap(rTopic, d.courseId) : catalog.data ? fromCatalog(catalog.data, d.topicId) : null
  const bankId = rTopic?.banks.find((b) => b.lessonId === d.id)?.id ?? rTopic?.banks[0]?.id ?? null
  return <Watch key={d.id} lesson={d} progress={progress.data} topic={topic} bankId={bankId} reload={() => void lesson.refetch()} />
}

// /bai-giang/:lessonId — màn xem bài (FR-LMS-02). Khách xem được bài học thử (server kiểm tra).
export function LessonPage() {
  const id = Number(useParams().lessonId)
  if (!Number.isInteger(id) || id <= 0) return <p className="font-bold text-ink-secondary">Không tìm thấy bài giảng.</p>
  return <LessonView key={id} id={id} />
}
