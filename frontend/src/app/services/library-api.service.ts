import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { LibraryItem, ResourceAccess } from '../models/portal.models';

/** Admin library: every file uploaded by any teacher. */
@Injectable({ providedIn: 'root' })
export class LibraryApiService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl;

  list(): Observable<LibraryItem[]> {
    return this.http.get<LibraryItem[]>(`${this.base}/api/admin/library`);
  }

  access(id: number): Observable<ResourceAccess> {
    return this.http.get<ResourceAccess>(`${this.base}/api/resources/${id}/access`);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/api/resources/${id}`);
  }
}
