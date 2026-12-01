import { UserRole } from './auth.models';

export type ResourceType = 'NOTE' | 'LECTURE' | 'OTHER';
export type EnrollmentStatus = 'ACTIVE' | 'DROPPED';
export type SubmissionStatus = 'SUBMITTED' | 'LATE' | 'GRADED';

export interface Course {
  id: number;
  code: string;
  title: string;
  description: string | null;
  active: boolean;
  createdAt: string;
  teacherId: number;
  teacherUsername: string;
  teacherName: string;
}

export interface CourseCreate {
  code: string;
  title: string;
  description?: string;
  teacherId: number;
  active?: boolean;
}

export interface UserAccount {
  id: number;
  username: string;
  email: string;
  role: UserRole;
  firstName: string;
  lastName: string;
  active: boolean;
}

export interface UserCreate {
  username: string;
  email: string;
  password: string;
  role: UserRole;
  firstName: string;
  lastName: string;
}

export interface Batch {
  id: number;
  name: string;
  academicYear: string;
  startDate: string | null;
  endDate: string | null;
  courseId: number;
  courseCode: string;
  courseTitle: string;
}

export interface BatchCreate {
  name: string;
  academicYear: string;
  startDate?: string;
  endDate?: string;
}

export interface Enrollment {
  id: number;
  status: EnrollmentStatus;
  enrolledAt: string;
  studentId: number;
  studentUsername: string;
  batchId: number;
  batchName: string;
  courseId: number;
  courseCode: string;
}

export type BulkEnrollmentOutcome =
  | 'ENROLLED'
  | 'CREATED'
  | 'REACTIVATED'
  | 'ALREADY_ENROLLED'
  | 'DUPLICATE_IN_FILE'
  | 'NOT_FOUND'
  | 'CANNOT_CREATE'
  | 'NOT_A_STUDENT'
  | 'INACTIVE_ACCOUNT';

export interface BulkEnrollmentRow {
  line: number;
  value: string;
  studentId: number | null;
  studentUsername: string | null;
  outcome: BulkEnrollmentOutcome;
  message: string;
  /** Only set for CREATED rows on a real run — shown once. */
  temporaryPassword: string | null;
  studentEmail: string | null;
}

export interface BulkEnrollmentResult {
  batchId: number;
  batchName: string;
  courseCode: string;
  dryRun: boolean;
  createMissing: boolean;
  totalRows: number;
  enrolledCount: number;
  createdCount: number;
  reactivatedCount: number;
  skippedCount: number;
  errorCount: number;
  rows: BulkEnrollmentRow[];
}

export interface ResourceItem {
  id: number;
  title: string;
  description: string | null;
  resourceType: ResourceType;
  secureUrl: string | null;
  published: boolean;
  createdAt: string;
  courseId: number;
  courseCode: string;
  tags: string[];
}

/** One uploaded file in the admin library (GET /api/admin/library). */
export interface LibraryItem {
  id: number;
  title: string;
  description: string | null;
  resourceType: ResourceType;
  mimeType: string | null;
  fileSize: number | null;
  published: boolean;
  createdAt: string;
  courseId: number;
  courseCode: string;
  courseTitle: string;
  courseTeacherName: string | null;
  uploadedById: number;
  uploadedByUsername: string;
  uploadedByName: string;
  tags: string[];
}

export interface ResourceAccess {
  secureUrl: string;
  resourceType: ResourceType;
  mimeType: string | null;
}

export interface Assignment {
  id: number;
  title: string;
  description: string | null;
  dueAt: string;
  maxMarks: number;
  published: boolean;
  courseId: number;
  courseCode: string;
  attachmentSecureUrl: string | null;
  mySubmission: Submission | null;
}

export interface Submission {
  id: number;
  assignmentId: number;
  studentId: number;
  studentUsername: string;
  submittedAt: string;
  status: SubmissionStatus;
  marks: number | null;
  feedback: string | null;
  secureUrl: string | null;
}

export interface NotificationItem {
  id: number;
  title: string;
  body: string;
  link: string | null;
  read: boolean;
  createdAt: string;
}

export interface SearchHit {
  id: number;
  title: string;
  description: string | null;
  resourceType: ResourceType;
  courseId: number;
  courseCode: string;
  courseTitle: string;
  published: boolean;
  tags: string[];
}

export interface TeacherCourseSummary {
  id: number;
  code: string;
  title: string;
  studentCount: number;
  pendingGradingCount: number;
}

export interface TeacherPendingSubmission {
  submissionId: number;
  assignmentId: number;
  assignmentTitle: string;
  courseCode: string;
  studentUsername: string;
  studentName: string;
  submittedAt: string;
}

export interface TeacherUpcomingAssignment {
  id: number;
  title: string;
  courseId: number;
  courseCode: string;
  dueAt: string;
  submissionCount: number;
  studentCount: number;
}

export interface TeacherDashboard {
  courseCount: number;
  activeStudentCount: number;
  pendingGradingCount: number;
  dueThisWeekCount: number;
  courses: TeacherCourseSummary[];
  pendingSubmissions: TeacherPendingSubmission[];
  upcomingAssignments: TeacherUpcomingAssignment[];
}

export interface ProfileUpdate {
  firstName: string;
  lastName: string;
  email: string;
}

export interface ChangePassword {
  currentPassword: string;
  newPassword: string;
}