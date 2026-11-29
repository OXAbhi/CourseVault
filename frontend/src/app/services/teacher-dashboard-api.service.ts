import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { TeacherDashboard } from '../models/portal.models';

@Injectable({ providedIn: 'root' })
export class TeacherDashboardApiService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/teacher/dashboard`;

  get(): Observable<TeacherDashboard> {
    return this.http.get<TeacherDashboard>(this.base);
  }
}
