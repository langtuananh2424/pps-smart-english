import { useParams } from 'react-router'
import { useMyCourses } from '../home/api'
import { CourseTests } from './CourseTests'
import { ExerciseHead, hubPath } from './ExerciseHead'

// Màn riêng của danh sách kiểm tra trong khóa; cùng nội dung tab "Bài kiểm tra" ở chi tiết khóa.
export function CourseTestsPage() {
  const courseId = Number(useParams().courseId)
  const course = useMyCourses().data?.find((c) => c.courseId === courseId)
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <ExerciseHead courseId={courseId} back={{ to: hubPath(courseId), label: 'Bài tập' }} crumbs={[...(course ? [course.title] : []), 'Kiểm tra']} title="Bài kiểm tra" />
      <CourseTests courseId={courseId} slug={course?.slug} />
    </div>
  )
}
