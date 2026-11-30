import { expect, test, type Page } from '@playwright/test'

const motionChunk = '**/assets/HomeEntrance-*.js'
const resumeImages = /\/(cam-he-dau|minh-hoa)(?:-[^.]+)?\.(?:png|webp)$/
const course = { courseId: 7, slug: 'ielts-7', title: 'IELTS', targetType: 'IELTS', status: 'ACTIVE' }
const user = { id: 1, displayName: 'Lan', role: 'STUDENT', emailVerified: true }
const stats = { xp: 10, streakCurrent: 1, streakBest: 1, activeToday: false, weekDays: [] }
const resume = {
  lessonId: 11, lessonTitle: 'Bài mẫu', lessonOrder: 1, topicId: 2, topicTitle: 'Chủ đề mẫu',
  levelId: 1, levelCode: 'L2', levelTitle: 'Level 2', completedInTopic: 0, totalInTopic: 1,
}
const today = {
  courseId: 7, doneCount: 0, total: 1,
  tasks: [{ kind: 'VIDEO', title: 'Bài mẫu', lessonId: 11, remainingSec: 60, doneToday: false }],
}
const mockResponses: Record<string, unknown> = {
  '/api/auth/refresh': { accessToken: 'fixture', expiresIn: 900, user },
  '/api/me': user,
  '/api/me/stats': stats,
  '/api/me/courses': [course],
  '/api/me/courses/7/roadmap': { levels: [{ id: 1, code: 'L2', title: 'Level 2', topics: [] }], resume },
  '/api/me/today': today,
  '/api/me/quota': { pool: 0, courses: [] },
  '/api/me/notifications/unread-count': { count: 0 },
  '/api/me/cam-messages': { messages: [] },
}

async function mockHome(page: Page, options: { holdToday?: Promise<void>; holdRoadmap?: Promise<void>; roadmapError?: boolean } = {}) {
  await page.route('**/api/**', async (route) => {
    const { pathname } = new URL(route.request().url())
    if (pathname === '/api/me/today') await options.holdToday
    if (pathname === '/api/me/courses/7/roadmap') {
      await options.holdRoadmap
      if (options.roadmapError) {
        await route.fulfill({ status: 403, json: { error: { code: 'FORBIDDEN' } } })
        return
      }
    }
    const json = mockResponses[pathname]
    await route.fulfill(json ? { json } : { status: 404, json: { error: { code: 'NOT_FOUND' } } })
  })
}

async function observeAnimations(page: Page) {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'connection', { value: { effectiveType: '4g' }, configurable: true })
    const animate = Element.prototype.animate
    Element.prototype.animate = function (...args) {
      const animation = animate.apply(this, args)
      if (this.hasAttribute('data-home-entrance')) {
        const data = document.documentElement.dataset
        data.homeAnimated = [data.homeAnimated, this.getAttribute('data-home-entrance')].filter(Boolean).join(',')
      }
      return animation
    }
  })
}

function observed(page: Page) {
  return page.locator('html').getAttribute('data-home-animated')
}

test('giảm chuyển động hiển thị Trang chủ và bỏ qua gói hiệu ứng', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await observeAnimations(page)
  await mockHome(page)
  const requests: string[] = []
  page.on('request', (request) => {
    if (/\/assets\/HomeEntrance-.*\.js$/.test(request.url())) requests.push(request.url())
  })
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Tiến độ tuần này' })).toBeVisible()
  expect(await observed(page)).toBeNull()
  expect(requests).toEqual([])
})

test('gói hiệu ứng tải chậm không chặn nội dung và không chạy muộn', async ({ page }) => {
  await observeAnimations(page)
  await mockHome(page)
  let releaseMotion!: () => void
  const holdMotion = new Promise<void>((resolve) => { releaseMotion = resolve })
  await page.route(motionChunk, async (route) => {
    await holdMotion
    await route.continue()
  })
  await page.goto('/')
  await expect(page.getByRole('link', { name: 'Học tiếp ngay' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Tiến độ tuần này' })).toBeVisible()
  expect(await observed(page)).toBeNull()
  // Simulate a response arriving after Home's 200 ms entrance window.
  await new Promise((resolve) => setTimeout(resolve, 250))
  const delivered = page.waitForResponse((response) => /\/assets\/HomeEntrance-.*\.js$/.test(response.url()))
  releaseMotion()
  await delivered
  await page.waitForLoadState('networkidle')
  expect(await observed(page)).toBeNull()
})

test('chỉ nhóm nội dung đã tải nhận hiệu ứng và việc tải muộn hiện ngay', async ({ page }) => {
  await page.clock.install()
  await observeAnimations(page)
  let releaseToday!: () => void
  const holdToday = new Promise<void>((resolve) => { releaseToday = resolve })
  await mockHome(page, { holdToday })
  await page.goto('/')

  const target = '[data-home-entrance]'
  const todayCard = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Việc hôm nay' }) })
  const camCard = page.getByRole('region', { name: 'Cam gợi ý' })
  await expect(page.getByRole('link', { name: 'Học tiếp ngay' })).toBeVisible()
  await expect(todayCard.getByRole('heading')).toBeVisible()
  await expect(camCard.getByText('Cam gợi ý', { exact: true })).toBeVisible()
  await expect(todayCard.locator(target)).toHaveCount(0)
  await expect(camCard.locator(target)).toHaveCount(0)
  await expect(page.getByRole('list', { name: 'Các chủ đề của Level 2' })).toHaveAttribute('data-home-entrance')
  await expect(page.getByRole('list', { name: 'Các ngày trong tuần' })).toHaveAttribute('data-home-entrance')

  // Expire the route's motion window while the task response is still in flight.
  await page.clock.fastForward(1000)
  releaseToday()

  const tasks = todayCard.getByRole('list')
  await expect(tasks).toHaveAttribute('data-home-entrance')
  await expect(tasks.getByRole('link', { name: /Xem video/ })).toBeVisible()
  const camContent = camCard.locator(target)
  await expect(camContent.getByRole('link', { name: 'Hỏi Cam' })).toBeVisible()
  await expect(camContent.getByText('Cam gợi ý', { exact: true })).toHaveCount(0)
  await expect(page.locator(`section${target}, h2${target}`)).toHaveCount(0)
  await expect(todayCard.locator(target).getByRole('heading')).toHaveCount(0)
  const animated = (await observed(page))?.split(',') ?? []
  expect(animated).not.toContain(await tasks.getAttribute('data-home-entrance'))
  expect(animated).not.toContain(await camContent.getAttribute('data-home-entrance'))
})

test('Học tiếp ngay hiện trước khi ảnh trang trí tải', async ({ page }) => {
  let releaseRoadmap!: () => void
  const holdRoadmap = new Promise<void>((resolve) => { releaseRoadmap = resolve })
  await mockHome(page, { holdRoadmap })
  let releaseImages!: () => void
  const holdImages = new Promise<void>((resolve) => { releaseImages = resolve })
  const imageRequests: string[] = []
  await page.route(resumeImages, async (route) => {
    imageRequests.push(new URL(route.request().url()).pathname.match(resumeImages)![1])
    await holdImages
    await route.continue()
  })

  try {
    await page.goto('/')
    const resumeCard = page.getByRole('region', { name: 'Tiếp tục học' })
    const lessonLink = resumeCard.getByRole('link', { name: 'Học tiếp ngay' })
    await expect(resumeCard).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Tiến độ tuần này' })).toBeVisible()
    await expect(lessonLink).toHaveCount(0)
    await expect(resumeCard.locator('img[alt=""]')).toHaveCount(0)
    expect(imageRequests).toEqual([])

    releaseRoadmap()
    await expect(lessonLink).toBeVisible()
    await expect(lessonLink).toHaveAttribute('href', '/bai-giang/11')
    await expect.poll(() => [...imageRequests].sort()).toEqual(['cam-he-dau', 'minh-hoa'])
    await expect(resumeCard.locator('img[fetchpriority="low"][decoding="async"]')).toHaveCount(2)
  } finally {
    releaseRoadmap()
    releaseImages()
  }
})

test('lỗi lộ trình hiển thị nút thử lại mà không tải ảnh trang trí', async ({ page }) => {
  await mockHome(page, { roadmapError: true })
  const imageRequests: string[] = []
  page.on('request', (request) => {
    if (resumeImages.test(new URL(request.url()).pathname)) imageRequests.push(request.url())
  })
  await page.goto('/')
  const resumeCard = page.getByRole('region', { name: 'Tiếp tục học' })
  await expect(resumeCard.getByRole('button', { name: /thử lại/i })).toBeVisible()
  await expect(resumeCard.locator('img[alt=""]')).toHaveCount(0)
  expect(imageRequests).toEqual([])
})
