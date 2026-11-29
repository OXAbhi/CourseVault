import { Component, inject, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TeacherDashboardApiService } from '../../services/teacher-dashboard-api.service';
import { TeacherDashboard } from '../../models/portal.models';
import { formatInstant } from '../../shared/utils/date.util';

@Component({
  selector: 'app-teacher-dashboard',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './teacher-dashboard.component.html',
})
export class TeacherDashboardComponent implements OnInit {
  private readonly dashboardApi = inject(TeacherDashboardApiService);

  dashboard: TeacherDashboard | null = null;
  error = '';
  greeting = 'Hello';
  readonly formatInstant = formatInstant;

  ngOnInit(): void {
    const hour = new Date().getHours();
    if (hour < 12) {
      this.greeting = 'Good morning';
    } else if (hour < 17) {
      this.greeting = 'Good afternoon';
    } else {
      this.greeting = 'Good evening';
    }

    this.dashboardApi.get().subscribe({
      next: (d) => (this.dashboard = d),
      error: () => (this.error = 'Could not load dashboard stats. Please refresh to try again.'),
    });
  }

  /** Human-friendly "in 2 days" / "in 5 hours" label for a due date. */
  dueIn(iso: string): string {
    const ms = new Date(iso).getTime() - Date.now();
    if (ms <= 0) {
      return 'due now';
    }
    const hours = Math.round(ms / 3_600_000);
    if (hours < 24) {
      return hours <= 1 ? 'in 1 hour' : `in ${hours} hours`;
    }
    const days = Math.round(hours / 24);
    return days === 1 ? 'in 1 day' : `in ${days} days`;
  }
}
