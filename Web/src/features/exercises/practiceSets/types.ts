import type { PracticeSkill } from './skills'

export type SetMode = 'PRACTICE' | 'EXAM'
export type SetStatus = 'DRAFT' | 'PUBLISHED'

// GET /api/me/courses/{courseId}/practice-sets
export interface PracticeSetCard {
  id: number
  title: string
  description: string | null
  skill: PracticeSkill
  level: string | null
  thumbnailUrl: string | null
  questionCount: number
  isTrial: boolean
  mode: SetMode
  timeLimitSec: number | null
  locked: boolean
  topics: { id: number; title: string }[]
  my: { attempts: number; bestPercent: number | null; openAttemptId: number | null }
}

// GET /api/admin/cms/practice-sets
export interface PracticeSetRow {
  id: number
  title: string
  skill: PracticeSkill
  level: string | null
  status: SetStatus
  questionCount: number
  courseCount: number
  topicCount: number
  thumbnailUrl: string | null
  isTrial: boolean
  mode: SetMode
}

export interface PracticeSetDetail extends Omit<PracticeSetRow, 'courseCount' | 'topicCount'> {
  description: string | null
  timeLimitSec: number | null
  thumbnailAssetId: number | null
  courses: { id: number; title: string }[]
  topics: { id: number; title: string; courseId: number; levelTitle: string }[]
}
