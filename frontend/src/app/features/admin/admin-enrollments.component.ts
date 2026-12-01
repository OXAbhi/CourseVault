import { Component, inject, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { EnrollmentApiService } from '../../services/enrollment-api.service';
import { UserApiService } from '../../services/user-api.service';
import { CourseApiService } from '../../services/course-api.service';
import { BatchApiService } from '../../services/batch-api.service';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Batch,
  BulkEnrollmentOutcome,
  BulkEnrollmentResult,
  Enrollment,
  UserAccount,
} from '../../models/portal.models';
import { formatInstant } from '../../shared/utils/date.util';

@Component({
  selector: 'app-admin-enrollments',
  standalone: true,
  imports: [ReactiveFormsModule],
  templateUrl: './admin-enrollments.component.html',
})
export class AdminEnrollmentsComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly enrollmentApi = inject(EnrollmentApiService);
  private readonly userApi = inject(UserApiService);
  private readonly courseApi = inject(CourseApiService);
  private readonly batchApi = inject(BatchApiService);

  enrollments: Enrollment[] = [];
  students: UserAccount[] = [];
  batches: Batch[] = [];
  readonly formatInstant = formatInstant;

  readonly form = this.fb.nonNullable.group({
    studentId: [0, Validators.required],
    batchId: [0, Validators.required],
  });

  ngOnInit(): void {
    this.reload();
    this.userApi.list().subscribe({
      next: (u) => {
        this.students = u.filter((x) => x.role === 'STUDENT' && x.active);
        if (this.students[0]) {
          this.form.patchValue({ studentId: this.students[0].id });
        }
      },
    });
    this.courseApi.list().subscribe({
      next: async (courses) => {
        const all: Batch[] = [];
        for (const c of courses) {
          const list = await new Promise<Batch[]>((resolve) =>
            this.batchApi.listForCourse(c.id).subscribe({ next: resolve })
          );
          all.push(...list);
        }
        this.batches = all;
        if (all[0]) {
          this.form.patchValue({ batchId: all[0].id });
          this.bulkBatchId = all[0].id;
        }
      },
    });
  }

  reload(): void {
    this.enrollmentApi.list().subscribe({ next: (e) => (this.enrollments = e) });
  }

  create(): void {
    const { studentId, batchId } = this.form.getRawValue();
    this.enrollmentApi.create(studentId, batchId).subscribe({ next: () => this.reload() });
  }

  // ---- Bulk CSV enrollment ----

  bulkBatchId = 0;
  bulkFile: File | null = null;
  bulkResult: BulkEnrollmentResult | null = null;
  bulkBusy = false;
  bulkError = '';
  bulkCreateMissing = false;
  /** Credentials for accounts created by the last real run (passwords are only returned once). */
  createdCredentials: { username: string; email: string; password: string }[] = [];

  onBulkCreateMissingChange(checked: boolean): void {
    this.bulkCreateMissing = checked;
    this.bulkResult = null;
  }

  onBulkBatchChange(value: string): void {
    this.bulkBatchId = Number(value);
    this.bulkResult = null;
  }

  onBulkFileChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.bulkFile = input.files?.[0] ?? null;
    this.bulkResult = null;
    this.bulkError = '';
  }

  /** Step 1: dry run so the admin sees every row's outcome before anything is saved. */
  previewBulk(): void {
    this.runBulk(true);
  }

  /** Step 2: actually enroll, after a preview of the same file and batch. */
  confirmBulk(fileInput: HTMLInputElement): void {
    this.runBulk(false, () => {
      this.bulkFile = null;
      fileInput.value = '';
      this.reload();
    });
  }

  get canConfirmBulk(): boolean {
    const r = this.bulkResult;
    return !!r && r.dryRun && this.actionCount(r) > 0;
  }

  actionCount(r: BulkEnrollmentResult): number {
    return r.enrolledCount + r.createdCount + r.reactivatedCount;
  }

  downloadTemplate(): void {
    this.downloadCsv(
      'enrollment-template.csv',
      'Name,Username,Email\nPriya Sharma,student1,student1@portal.local\nNew Student,,new.student@example.com\n'
    );
  }

  downloadCredentials(): void {
    const esc = (s: string) => `"${s.replace(/"/g, '""')}"`;
    const lines = this.createdCredentials.map((c) => [c.username, c.email, c.password].map(esc).join(','));
    this.downloadCsv('new-student-credentials.csv', ['username,email,temporary_password', ...lines].join('\n') + '\n');
  }

  private downloadCsv(filename: string, csv: string): void {
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  }

  outcomeLabel(o: BulkEnrollmentOutcome): string {
    return OUTCOME_LABELS[o];
  }

  outcomeBadge(o: BulkEnrollmentOutcome): string {
    switch (o) {
      case 'CREATED':
        return 'badge badge-primary';
      case 'ENROLLED':
      case 'REACTIVATED':
        return 'badge badge-success';
      case 'ALREADY_ENROLLED':
      case 'DUPLICATE_IN_FILE':
        return 'badge badge-warning';
      default:
        return 'badge badge-danger';
    }
  }

  private runBulk(dryRun: boolean, onDone?: () => void): void {
    if (!this.bulkFile || !this.bulkBatchId) {
      return;
    }
    this.bulkBusy = true;
    this.bulkError = '';
    this.enrollmentApi.bulkEnroll(this.bulkBatchId, this.bulkFile, dryRun, this.bulkCreateMissing).subscribe({
      next: (r) => {
        this.bulkResult = r;
        if (!r.dryRun) {
          this.createdCredentials = r.rows
            .filter((row) => row.outcome === 'CREATED' && row.temporaryPassword)
            .map((row) => ({
              username: row.studentUsername ?? '',
              email: row.studentEmail ?? '',
              password: row.temporaryPassword!,
            }));
        }
        this.bulkBusy = false;
        onDone?.();
      },
      error: (err: HttpErrorResponse) => {
        this.bulkBusy = false;
        this.bulkError = err.error?.message ?? 'Upload failed. Please check the file and try again.';
      },
    });
  }
}

const OUTCOME_LABELS: Record<BulkEnrollmentOutcome, string> = {
  ENROLLED: 'Enroll',
  CREATED: 'New account',
  REACTIVATED: 'Reactivate',
  ALREADY_ENROLLED: 'Already enrolled',
  DUPLICATE_IN_FILE: 'Duplicate',
  NOT_FOUND: 'Not found',
  CANNOT_CREATE: 'Cannot create',
  NOT_A_STUDENT: 'Not a student',
  INACTIVE_ACCOUNT: 'Inactive',
};