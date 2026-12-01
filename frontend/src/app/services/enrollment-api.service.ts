import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { BulkEnrollmentResult, Enrollment, EnrollmentStatus } from '../models/portal.models';

@Injectable({ providedIn: 'root' })
export class EnrollmentApiService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/enrollments`;

  list(): Observable<Enrollment[]> {
    return this.http.get<Enrollment[]>(this.base);
  }

  create(studentId: number, batchId: number): Observable<Enrollment> {
    return this.http.post<Enrollment>(this.base, { studentId, batchId });
  }

  /** Upload a CSV of usernames/emails. With dryRun=true nothing is saved (preview only). */
  bulkEnroll(
    batchId: number,
    file: File,
    dryRun: boolean,
    createMissing: boolean
  ): Observable<BulkEnrollmentResult> {
    const form = new FormData();
    form.append('file', file);
    form.append('batchId', String(batchId));
    form.append('dryRun', String(dryRun));
    form.append('createMissing', String(createMissing));
    return this.http.post<BulkEnrollmentResult>(`${this.base}/bulk`, form);
  }

  patchStatus(id: number, status: EnrollmentStatus): Observable<Enrollment> {
    return this.http.patch<Enrollment>(`${this.base}/${id}`, { status });
  }
}