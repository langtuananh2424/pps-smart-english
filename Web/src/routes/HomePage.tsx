import { useQuery } from '@tanstack/react-query'
import { useLayoutEffect, useRef, useState } from 'react'
import { useAuth } from '../auth/AuthContext'
import { AiSuggestCard } from '../features/home/AiSuggestCard'
import { CamBubble } from '../features/home/CamBubble'
import { HomeHeader } from '../features/home/HomeHeader'
import { ResumeCard } from '../features/home/ResumeCard'
import { RoadmapCard } from '../features/home/RoadmapCard'
import { TodayTasks } from '../features/home/TodayTasks'
import { WeekCard } from '../features/home/WeekCard'
import { TitleCard } from '../features/gamification/TitleProgress'
import { api } from '../lib/api'

// Mobile xếp dọc theo `order`; từ xl chia hai cột (nội dung + cột phải) như Figma desktop.
export function HomePage() {
  const { user } = useAuth()
  const me = useQuery({ queryKey: ['me'], queryFn: () => api<{ displayName: string }>('/me') })
  const name = me.data?.displayName ?? user?.displayName ?? ''
  const cards = useRef<HTMLDivElement>(null)
  const [entrance, setEntrance] = useState<{
    Motion: typeof import('../features/home/HomeEntrance').HomeEntrance
    startedAt: number
  }>()

  useLayoutEffect(() => {
    const connection = (navigator as Navigator & {
      connection?: { saveData?: boolean; effectiveType?: string }
    }).connection
    if (!Element.prototype.animate || window.matchMedia('(prefers-reduced-motion: reduce)').matches
      || connection?.saveData || (connection?.effectiveType && connection.effectiveType !== '4g')) return

    const startedAt = performance.now()
    let active = true
    void import('../features/home/HomeEntrance').then(
      ({ HomeEntrance }) => {
        if (active) setEntrance({ Motion: HomeEntrance, startedAt })
      },
      () => { /* The cards remain visible if the optional chunk fails to load. */ },
    )
    return () => { active = false }
  }, [])

  return (
    <div className="flex flex-col gap-4 xl:gap-6">
      <HomeHeader name={name} />
      <div ref={cards} className="flex flex-col gap-4 xl:grid xl:grid-cols-[minmax(0,1fr)_384px] xl:items-start xl:gap-6">
        <div className="contents xl:flex xl:flex-col xl:gap-6">
          <div className="order-1 xl:order-none">
            <ResumeCard />
          </div>
          <div className="order-3 empty:hidden xl:order-none">
            <RoadmapCard />
          </div>
          <div className="order-4 xl:order-none">
            <WeekCard />
          </div>
        </div>
        <div className="contents xl:flex xl:flex-col xl:gap-6">
          <div className="order-2 empty:hidden xl:order-none">
            <TodayTasks />
          </div>
          <div className="order-5 xl:order-none">
            <TitleCard />
          </div>
          <div className="order-6 empty:hidden xl:order-none">
            <AiSuggestCard />
          </div>
        </div>
      </div>
      {entrance && <entrance.Motion cards={cards} startedAt={entrance.startedAt} />}
      <CamBubble />
    </div>
  )
}
