// Tên icon cho khu vận hành: import { staffIcon } rồi truyền staffIcon.search vào prop `icon`.
import search from '../../assets/icons/staff/search.svg'
import download from '../../assets/icons/staff/download.svg'
import upload from '../../assets/icons/staff/upload.svg'
import plus from '../../assets/icons/staff/plus.svg'
import dots from '../../assets/icons/staff/dots.svg'
import chevronDown from '../../assets/icons/staff/chevron-down.svg'
import chevronUp from '../../assets/icons/staff/chevron-up.svg'
import chevronLeft from '../../assets/icons/staff/chevron-left.svg'
import filter from '../../assets/icons/staff/filter.svg'
import edit from '../../assets/icons/staff/edit.svg'
import exercises from '../../assets/icons/staff/exercises.svg'
import unpublish from '../../assets/icons/staff/unpublish.svg'
import del from '../../assets/icons/staff/delete.svg'
import copy from '../../assets/icons/staff/copy.svg'
import settings from '../../assets/icons/staff/settings.svg'
import typeTheory from '../../assets/icons/staff/type-theory.svg'
import typeVocabulary from '../../assets/icons/staff/type-vocabulary.svg'
import typeGrammar from '../../assets/icons/staff/type-grammar.svg'
import typeSkills from '../../assets/icons/staff/type-skills.svg'
import typeReview from '../../assets/icons/staff/type-review.svg'
import skillListening from '../../assets/icons/staff/skill-listening.svg'
import skillSpeaking from '../../assets/icons/staff/skill-speaking.svg'
import preview from '../../assets/icons/eye.svg'
import calendar from '../../assets/icons/calendar.svg'
import check from '../../assets/icons/check.svg'
import chevronRight from '../../assets/icons/chevron-right.svg'
import navReceipt from '../../assets/icons/staff/receipt.svg'
import navLink from '../../assets/icons/staff/link.svg'
import navFileCheck from '../../assets/icons/staff/file-check.svg'
import navImage from '../../assets/icons/staff/image.svg'
import navClock from '../../assets/icons/staff/clock.svg'
import navUsers from '../../assets/icons/staff/users.svg'
import navChart from '../../assets/icons/staff/chart.svg'
import navShield from '../../assets/icons/staff/shield.svg'
import navList from '../../assets/icons/staff/list.svg'
import navHome from '../../assets/icons/nav-home.svg'
import navCourses from '../../assets/icons/nav-courses.svg'
import navExercises from '../../assets/icons/nav-exercises.svg'
import navTeaching from '../../assets/icons/nav-teaching.svg'
import navProfile from '../../assets/icons/nav-profile.svg'
import chat from '../../assets/icons/chat.svg'
import lock from '../../assets/icons/lock.svg'
import user from '../../assets/icons/user.svg'
import aiBadge from '../../assets/icons/ai-badge.svg'

export const staffIcon = {
  search, download, upload, plus, dots, chevronDown, chevronUp, chevronLeft, filter, edit, exercises, unpublish,
  delete: del, copy, settings, typeTheory, typeVocabulary, typeGrammar, typeSkills, typeReview,
  skillListening, skillSpeaking, preview, calendar, check, chevronRight,
  // Icon menu điều hướng nhân sự (D-211)
  receipt: navReceipt, link: navLink, fileCheck: navFileCheck, image: navImage, clock: navClock, users: navUsers, chart: navChart, shield: navShield, list: navList,
  home: navHome, courses: navCourses, quiz: navExercises, teaching: navTeaching, profile: navProfile, chat, lock, user, ai: aiBadge,
} as const
