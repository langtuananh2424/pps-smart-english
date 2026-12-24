import type { RouteObject } from 'react-router'
import { CourseCategoriesPage } from './CourseCategoriesPage'
import { CourseContentPage } from './CourseContentPage'
import { CourseCreatePage } from './CourseCreatePage'
import { CourseSettingsPage } from './CourseSettingsPage'
import { CoursesPage } from './CoursesPage'
import { practiceSetRoutes } from './practiceSets/routes'
import { LessonEditPage, PublishedLessonPage } from './LessonPages'
import { MediaLibraryPage } from './media/MediaLibraryPage'
import { QaEditorPage } from './qa/QaEditorPage'

export const cmsSharedRoutes: RouteObject[] = [
  { path: 'cms/khoa-hoc', element: <CoursesPage /> },
  { path: 'cms/khoa-hoc/:courseId', element: <CourseContentPage /> },
]

export const cmsManageRoutes: RouteObject[] = [
  { path: 'cms/khoa-hoc/moi', element: <CourseCreatePage /> },
  { path: 'cms/danh-muc-khoa', element: <CourseCategoriesPage /> },
  { path: 'cms/khoa-hoc/:courseId/cau-hinh', element: <CourseSettingsPage /> },
  { path: 'cms/hoi-dap-goi-y', element: <QaEditorPage /> },
]

export const cmsContentRoutes: RouteObject[] = [
  { path: 'cms/khoa-hoc/:courseId/bai-giang/:lessonId/da-xuat-ban', element: <PublishedLessonPage /> },
  { path: 'cms/khoa-hoc/:courseId/bai-giang/:lessonId', element: <LessonEditPage /> },
  { path: 'cms/thu-vien-media', element: <MediaLibraryPage /> },
  ...practiceSetRoutes.map((r) => ({ ...r, path: `cms/${r.path}` })),
]
