import { Navigate, type RouteObject } from 'react-router'
import { PublicOnly, RequireAuth } from '../auth/guards'
import { ConfirmPage } from '../features/checkout/ConfirmPage'
import { OrderPage } from '../features/checkout/OrderPage'
import { OrdersPage } from '../features/checkout/OrdersPage'
import { WalletPage } from '../features/wallet/WalletPage'
import { BuyPage } from '../features/wallet/BuyPage'
import { HistoryPage } from '../features/wallet/HistoryPage'
import { RenewPage } from '../features/courses/RenewPage'
import { GoalPage } from '../features/goals/GoalPage'
import { StreakPage } from '../features/goals/StreakPage'
import { LeaderboardPage } from '../features/gamification/LeaderboardPage'
import { CoursesPage } from '../features/courses/CoursesPage'
import { CoursePage } from '../features/lectures/CoursePage'
import { LessonPage } from '../features/lectures/LessonPage'
import { PickerPage } from '../features/lectures/PickerPage'
import { UnitGatePage } from '../features/lectures/UnitGatePage'
import { FlashcardPage } from '../features/flashcards/FlashcardPage'
import { VocabPracticePage } from '../features/flashcards/VocabPracticePage'
import { CourseDetailPage } from '../features/courses/DetailPage'
import { CourseTestResult } from '../features/exercises/CourseTestResult'
import { CourseTestsPage } from '../features/exercises/CourseTestsPage'
import { ExerciseListPage } from '../features/exercises/ListPage'
import { LecturePracticePage } from '../features/exercises/LecturePracticePage'
import { PracticeGroupPage } from '../features/exercises/PracticeGroupPage'
import { PracticeSkillsPage } from '../features/exercises/PracticeSkillsPage'
import { AssignmentPage } from '../features/assignments/AssignmentPage'
import { AssignmentRunPage } from '../features/assignments/AssignmentRunPage'
import { AssignmentsPage } from '../features/assignments/AssignmentsPage'
import { ExtraPracticePage } from '../features/extra/ExtraPage'
import { ExtraRunPage } from '../features/extra/ExtraRunPage'
import { ExercisePickerPage } from '../features/exercises/PickerPage'
import { LearningProfilePage } from '../features/profile/LearningProfilePage'
import { ProfilePage } from '../features/profile/ProfilePage'
import { SecurityPage } from '../features/security/SecurityPage'
import { SettingsPage } from '../features/settings/SettingsPage'
import { AttemptResultPage } from '../features/practice/AttemptResultPage'
import { IeltsPage } from '../features/ielts/IeltsPage'
import { PracticePage } from '../features/practice/PracticePage'
import { PlacementPage } from '../features/placement/PlacementPage'
import { SpeakingPage } from '../features/speaking/SpeakingPage'
import { WritingPage } from '../features/writing/WritingPage'
import { QaPage } from '../features/qa/QaPage'
import { ActivationPage } from '../features/activation/ActivationPage'
import { NotificationsPage } from '../features/notifications/NotificationsPage'
import { NotificationSettingsPage } from '../features/notifications/SettingsPage'
import { GuestSupportPage } from '../features/support/GuestSupportPage'
import { SupportPage } from '../features/support/SupportPage'
import { TicketPage } from '../features/support/TicketPage'
import { TicketsPage } from '../features/support/TicketsPage'
import { adminRoutes } from '../features/admin/routes'
import { teachingRoutes } from '../features/teaching/routes'
import { myClassRoutes } from '../features/classes/routes'
import { giaoVuRoutes } from '../features/giao-vu/routes'
import { AdaptiveShell } from '../layout/AdaptiveShell'
import { AppShell } from '../layout/AppShell'
import { ErrorPage, NotFoundPage } from './ErrorPages'
import { HomePage } from './HomePage'
import { LoginPage } from './LoginPage'
import { ForgotPasswordPage, ResetPasswordPage, VerifyEmailPage } from './RecoveryPages'
import { SetupAccountPage } from './SetupAccountPage'
import { RegisterPage } from './RegisterPage'
import { TermsPage } from '../features/legal/TermsPage'

export const routes: RouteObject[] = [
  {
    errorElement: <ErrorPage />,
    children: [
      {
        element: <PublicOnly />,
        children: [
          { path: '/dang-nhap', element: <LoginPage /> },
          { path: '/dang-ky', element: <RegisterPage /> },
        ],
      },
      { path: '/quen-mat-khau', element: <ForgotPasswordPage /> },
      { path: '/dieu-khoan', element: <TermsPage /> }, // nội dung chờ pháp chế: features/legal/content.ts
      // Đường dẫn tiếng Anh vì link trong email do backend tạo (MailTemplate).
      { path: '/reset-password', element: <ResetPasswordPage /> },
      { path: '/verify-email', element: <VerifyEmailPage /> },
      { path: '/thiet-lap-tai-khoan', element: <SetupAccountPage /> },
      {
        // Công khai: khách làm Q&A và xem khóa (US-201).
        element: <AdaptiveShell />,
        children: [
          { path: '/khoa-hoc', element: <CoursesPage /> },
          { path: '/goi-y-khoa', element: <QaPage /> },
          { path: '/ho-tro', element: <GuestSupportPage /> },
          { path: '/khoa-hoc/:slug', element: <CourseDetailPage /> },
          // Công khai để khách xem bài học thử (server quyết định 401/403).
          { path: '/bai-giang/:lessonId', element: <LessonPage /> },
          // Link kích hoạt: khách xem trước được, kích hoạt cần đăng nhập (FR-COM-04).
          { path: '/activate/:token', element: <ActivationPage /> },
        ],
      },
      {
        element: <RequireAuth />,
        children: [
          {
            element: <AppShell />,
            children: [
              { path: '/', element: <HomePage /> },
              { path: '/bai-giang', element: <PickerPage /> },
              { path: '/bai-giang/khoa/:courseId', element: <CoursePage /> },
              { path: '/bai-giang/khoa/:courseId/unit/:topicId', element: <UnitGatePage /> },
              { path: '/bai-tap/khoa/:courseId/kiem-tra', element: <CourseTestsPage /> },
              { path: '/bai-tap/khoa/:courseId/kiem-tra/:attemptId/ket-qua', element: <CourseTestResult /> },
              { path: '/bai-tap', element: <ExercisePickerPage /> },
              { path: '/bai-tap/khoa/:courseId', element: <ExerciseListPage /> },
              { path: '/bai-tap/khoa/:courseId/on-theo-bai', element: <LecturePracticePage /> },
              { path: '/bai-tap/khoa/:courseId/luyen-tap', element: <PracticeSkillsPage /> },
              { path: '/bai-tap/khoa/:courseId/luyen-tap/:skill', element: <PracticeGroupPage /> },
              { path: '/bai-tap/khoa/:courseId/luyen-them', element: <ExtraPracticePage /> },
              { path: '/bai-giao', element: <AssignmentsPage /> },
              ...myClassRoutes,
              { path: '/lop/:classId/bai-giao/:assignmentId', element: <AssignmentPage /> },
              { path: '/ho-so', element: <ProfilePage /> },
              { path: '/cai-dat', element: <SettingsPage /> },
              { path: '/ho-so/nang-luc', element: <LearningProfilePage /> },
              { path: '/ho-so/bao-mat', element: <SecurityPage /> },
              { path: '/ho-so/ticket', element: <TicketsPage /> },
              { path: '/ho-so/ticket/:id', element: <TicketPage /> },
              { path: '/chuoi-hoc', element: <StreakPage /> },
              { path: '/bang-xep-hang', element: <LeaderboardPage /> },
              { path: '/muc-tieu', element: <GoalPage /> },
              { path: '/thanh-toan', element: <ConfirmPage /> },
              { path: '/don-hang', element: <OrdersPage /> },
              { path: '/vi-luot', element: <WalletPage /> },
              { path: '/vi-luot/mua-them', element: <BuyPage /> },
              { path: '/vi-luot/lich-su', element: <HistoryPage /> },
              { path: '/gia-han/:slug', element: <RenewPage /> },
              { path: '/don-hang/:code', element: <OrderPage /> },
              { path: '/thong-bao', element: <NotificationsPage /> },
              { path: '/thong-bao/cai-dat', element: <NotificationSettingsPage /> },
              { path: '/tro-ly-cam', element: <SupportPage /> },
              { path: '/tro-ly-ai', element: <Navigate to="/tro-ly-cam" replace /> }, // link cũ
              // Màn làm bài nằm trong AppShell nhưng ẩn thanh tab mobile và banner email (isFocusRoute); thoát giữa chừng có hộp hỏi (LeaveGuard).
              { path: '/the-tu/:setId', element: <FlashcardPage /> },
              { path: '/the-tu/:setId/luyen', element: <VocabPracticePage /> },
              { path: '/bai-tap/:bankId', element: <PracticePage /> },
              { path: '/bai-tap/luyen-them/:attemptId', element: <ExtraRunPage /> },
              { path: '/lop/:classId/bai-giao/:assignmentId/lam-bai/:attemptId', element: <AssignmentRunPage /> },
              { path: '/ielts/:bankId', element: <IeltsPage /> },
              { path: '/bai-tap/:bankId/ket-qua/:attemptId', element: <AttemptResultPage /> },
              { path: '/viet/:questionId', element: <WritingPage /> },
              { path: '/noi/:questionId', element: <SpeakingPage /> },
            ],
          },
        ],
      },
      // Khung quản trị nhân sự (FR-ADM-04/05), có shell riêng và kiểm quyền theo route.
      { element: <RequireAuth />, children: [adminRoutes] },
      // Khu giảng dạy (#61, #62): shell riêng, quyền theo lớp kiểm ở API.
      { element: <RequireAuth />, children: [teachingRoutes] },
      // Khu giáo vụ (#59, #60): shell riêng, quyền class.manage.
      { element: <RequireAuth />, children: [giaoVuRoutes] },
      // Công khai: khách làm được (D-39); khách không có AppShell nên giữ màn riêng.
      { path: '/kiem-tra-dau-vao', element: <PlacementPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
