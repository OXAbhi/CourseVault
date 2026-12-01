import { Component, inject, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { UserApiService } from '../../services/user-api.service';
import { CourseApiService } from '../../services/course-api.service';
import { BatchApiService } from '../../services/batch-api.service';
import { EnrollmentApiService } from '../../services/enrollment-api.service';

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="page-head">
      <div>
        <p class="page-kicker">Institute admin</p>
        <h1 class="page-title">Nexus Learning Portal</h1>
        <p class="page-lead">Issue accounts, assign teachers, and enroll students. No public sign-up in production.</p>
      </div>
    </div>
    <div class="grid-4" style="margin-bottom: 24px">
      <div class="card stat">
        <div class="label">Users</div>
        <div class="value">{{ stats.users ?? '-' }}</div>
        <a routerLink="/admin/users" class="btn btn-soft btn-sm" style="margin-top: 12px">Manage</a>
      </div>
      <div class="card stat">
        <div class="label">Courses</div>
        <div class="value">{{ stats.courses ?? '-' }}</div>
        <a routerLink="/admin/courses" class="btn btn-soft btn-sm" style="margin-top: 12px">Manage</a>
      </div>
      <div class="card stat">
        <div class="label">Batches</div>
        <div class="value">{{ stats.batches ?? '-' }}</div>
        <a routerLink="/admin/batches" class="btn btn-soft btn-sm" style="margin-top: 12px">Manage</a>
      </div>
      <div class="card stat">
        <div class="label">Enrollments</div>
        <div class="value">{{ stats.enrollments ?? '-' }}</div>
        <a routerLink="/admin/enrollments" class="btn btn-soft btn-sm" style="margin-top: 12px">Manage</a>
      </div>
    </div>
    <div class="card card-pad" style="max-width: 480px; margin-bottom: 24px">
      <h2 class="card-title">AI setup</h2>
      <p class="page-lead">Configure and test the OpenRouter / OpenAI connection used for quiz generation.</p>
      <a routerLink="/admin/ai" class="btn btn-soft btn-sm" style="margin-top: 12px">Open AI setup</a>
    </div>
    <div class="d-flex flex-wrap gap-2">
      <a routerLink="/admin/users" class="btn btn-outline-primary">Users</a>
      <a routerLink="/admin/courses" class="btn btn-outline-primary">Courses</a>
      <a routerLink="/admin/batches" class="btn btn-outline-primary">Batches</a>
      <a routerLink="/admin/enrollments" class="btn btn-outline-primary">Enrollments</a>
      <a routerLink="/admin/library" class="btn btn-outline-primary">Library</a>
    </div>
  `,
})
export class AdminDashboardComponent implements OnInit {
  private readonly userApi = inject(UserApiService);
  private readonly courseApi = inject(CourseApiService);
  private readonly batchApi = inject(BatchApiService);
  private readonly enrollmentApi = inject(EnrollmentApiService);

  stats: { users?: number; courses?: number; batches?: number; enrollments?: number } = {};

  ngOnInit(): void {
    this.userApi.list().subscribe({
      next: (users) => { this.stats.users = users.length; },
    });
    this.courseApi.list().subscribe({
      next: (courses) => { this.stats.courses = courses.length; },
    });
    this.batchApi.list().subscribe({
      next: (batches) => { this.stats.batches = batches.length; },
    });
    this.enrollmentApi.list().subscribe({
      next: (enrollments) => { this.stats.enrollments = enrollments.length; },
    });
  }
}