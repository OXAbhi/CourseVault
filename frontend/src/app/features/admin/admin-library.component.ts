import { Component, inject, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { LibraryApiService } from '../../services/library-api.service';
import { LibraryItem, ResourceType } from '../../models/portal.models';
import { formatInstant } from '../../shared/utils/date.util';

type TypeFilter = 'ALL' | ResourceType;
type StatusFilter = 'ALL' | 'PUBLISHED' | 'DRAFT';

@Component({
  selector: 'app-admin-library',
  standalone: true,
  template: `
    <div class="page-head">
      <div>
        <p class="page-kicker">Content</p>
        <h1 class="page-title">Library</h1>
        <p class="page-lead">Every note, lecture and file uploaded by any teacher, across all courses.</p>
      </div>
    </div>

    <div class="grid-4" style="margin-bottom: var(--space-4)">
      <div class="card stat">
        <div class="label">All files</div>
        <div class="value">{{ items.length }}</div>
        <div class="hint">{{ formatSize(totalSize) }} total</div>
      </div>
      <div class="card stat">
        <div class="label">Notes</div>
        <div class="value">{{ countOf('NOTE') }}</div>
      </div>
      <div class="card stat">
        <div class="label">Lectures</div>
        <div class="value">{{ countOf('LECTURE') }}</div>
      </div>
      <div class="card stat">
        <div class="label">Other</div>
        <div class="value">{{ countOf('OTHER') }}</div>
      </div>
    </div>

    <div class="card card-pad" style="margin-bottom: var(--space-4)">
      <div class="grid-4">
        <div class="field">
          <label for="libSearch">Search</label>
          <input
            id="libSearch"
            class="input"
            type="search"
            placeholder="Title, description or tag"
            [value]="search"
            (input)="search = $any($event.target).value"
          />
        </div>
        <div class="field">
          <label for="libType">Type</label>
          <select id="libType" class="select" (change)="typeFilter = $any($event.target).value">
            <option value="ALL">All types</option>
            <option value="NOTE">Notes</option>
            <option value="LECTURE">Lectures</option>
            <option value="OTHER">Other</option>
          </select>
        </div>
        <div class="field">
          <label for="libCourse">Course</label>
          <select id="libCourse" class="select" (change)="courseFilter = +$any($event.target).value">
            <option value="0">All courses</option>
            @for (c of courses; track c.id) {
              <option [value]="c.id">{{ c.label }}</option>
            }
          </select>
        </div>
        <div class="field">
          <label for="libTeacher">Uploaded by</label>
          <select id="libTeacher" class="select" (change)="uploaderFilter = +$any($event.target).value">
            <option value="0">All teachers</option>
            @for (u of uploaders; track u.id) {
              <option [value]="u.id">{{ u.label }}</option>
            }
          </select>
        </div>
      </div>
      <div class="d-flex flex-wrap gap-2" style="margin-top: var(--space-3); align-items: center">
        @for (s of statusOptions; track s.value) {
          <button
            type="button"
            class="btn btn-sm"
            [class.btn-primary]="statusFilter === s.value"
            [class.btn-ghost]="statusFilter !== s.value"
            (click)="statusFilter = s.value"
          >
            {{ s.label }}
          </button>
        }
        <span class="hint" style="margin-left: auto">Showing {{ filtered.length }} of {{ items.length }}</span>
      </div>
    </div>

    @if (error) {
      <div class="alert alert-danger" style="margin-bottom: var(--space-3)">{{ error }}</div>
    }

    <div class="card" style="overflow: hidden">
      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>Title</th>
              <th>Type</th>
              <th>Course</th>
              <th>Uploaded by</th>
              <th>Size</th>
              <th>Uploaded</th>
              <th>Status</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @if (loading) {
              <tr><td colspan="8" class="text-muted">Loading library…</td></tr>
            } @else if (filtered.length === 0) {
              <tr>
                <td colspan="8" class="text-muted">
                  {{ items.length === 0 ? 'No files have been uploaded yet.' : 'No files match these filters.' }}
                </td>
              </tr>
            }
            @for (item of filtered; track item.id) {
              <tr>
                <td>
                  <strong>{{ item.title }}</strong>
                  @if (item.description) {
                    <div class="hint">{{ item.description }}</div>
                  }
                  @if (item.tags.length) {
                    <div class="d-flex flex-wrap gap-2 mt-1">
                      @for (t of item.tags; track t) {
                        <span class="badge">{{ t }}</span>
                      }
                    </div>
                  }
                </td>
                <td><span [class]="typeBadge(item.resourceType)">{{ typeLabel(item.resourceType) }}</span></td>
                <td>
                  {{ item.courseCode }}
                  <div class="hint">{{ item.courseTitle }}</div>
                </td>
                <td>
                  {{ item.uploadedByName || item.uploadedByUsername }}
                  <div class="hint">{{ item.uploadedByUsername }}</div>
                </td>
                <td>{{ formatSize(item.fileSize) }}</td>
                <td>{{ formatInstant(item.createdAt) }}</td>
                <td>
                  <span [class]="item.published ? 'badge badge-success' : 'badge badge-warning'">
                    {{ item.published ? 'Published' : 'Draft' }}
                  </span>
                </td>
                <td style="white-space: nowrap">
                  <button class="btn btn-soft btn-sm" type="button" (click)="open(item)" [disabled]="busyId === item.id">
                    Open
                  </button>
                  <button
                    class="btn btn-ghost btn-sm"
                    type="button"
                    style="color: var(--color-danger)"
                    (click)="remove(item)"
                    [disabled]="busyId === item.id"
                  >
                    Delete
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `,
})
export class AdminLibraryComponent implements OnInit {
  private readonly api = inject(LibraryApiService);

  readonly formatInstant = formatInstant;
  readonly statusOptions: { value: StatusFilter; label: string }[] = [
    { value: 'ALL', label: 'All' },
    { value: 'PUBLISHED', label: 'Published' },
    { value: 'DRAFT', label: 'Drafts' },
  ];

  items: LibraryItem[] = [];
  courses: { id: number; label: string }[] = [];
  uploaders: { id: number; label: string }[] = [];
  loading = true;
  error = '';
  busyId: number | null = null;

  search = '';
  typeFilter: TypeFilter = 'ALL';
  statusFilter: StatusFilter = 'ALL';
  courseFilter = 0;
  uploaderFilter = 0;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.api.list().subscribe({
      next: (items) => {
        this.items = items;
        this.courses = uniqueBy(items, (i) => i.courseId, (i) => `${i.courseCode} — ${i.courseTitle}`);
        this.uploaders = uniqueBy(items, (i) => i.uploadedById, (i) => i.uploadedByName || i.uploadedByUsername);
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.error = err.error?.message ?? 'Could not load the library.';
      },
    });
  }

  get filtered(): LibraryItem[] {
    const q = this.search.trim().toLowerCase();
    return this.items.filter(
      (i) =>
        (this.typeFilter === 'ALL' || i.resourceType === this.typeFilter) &&
        (this.statusFilter === 'ALL' || i.published === (this.statusFilter === 'PUBLISHED')) &&
        (!this.courseFilter || i.courseId === this.courseFilter) &&
        (!this.uploaderFilter || i.uploadedById === this.uploaderFilter) &&
        (!q ||
          i.title.toLowerCase().includes(q) ||
          (i.description ?? '').toLowerCase().includes(q) ||
          i.tags.some((t) => t.toLowerCase().includes(q)))
    );
  }

  get totalSize(): number {
    return this.items.reduce((sum, i) => sum + (i.fileSize ?? 0), 0);
  }

  countOf(type: ResourceType): number {
    return this.items.filter((i) => i.resourceType === type).length;
  }

  open(item: LibraryItem): void {
    // Open the tab synchronously so the browser doesn't treat it as a blocked popup.
    const tab = window.open('', '_blank');
    this.busyId = item.id;
    this.api.access(item.id).subscribe({
      next: (a) => {
        this.busyId = null;
        if (tab) {
          tab.location.href = a.secureUrl;
        } else {
          window.location.href = a.secureUrl;
        }
      },
      error: (err: HttpErrorResponse) => {
        this.busyId = null;
        tab?.close();
        this.error = err.error?.message ?? 'Could not open this file.';
      },
    });
  }

  remove(item: LibraryItem): void {
    if (!confirm(`Delete "${item.title}" from ${item.courseCode}? Students will lose access and this cannot be undone.`)) {
      return;
    }
    this.busyId = item.id;
    this.api.delete(item.id).subscribe({
      next: () => {
        this.busyId = null;
        this.items = this.items.filter((i) => i.id !== item.id);
      },
      error: (err: HttpErrorResponse) => {
        this.busyId = null;
        this.error = err.error?.message ?? 'Could not delete this file.';
      },
    });
  }

  typeLabel(t: ResourceType): string {
    return t === 'NOTE' ? 'Note' : t === 'LECTURE' ? 'Lecture' : 'Other';
  }

  typeBadge(t: ResourceType): string {
    return t === 'NOTE' ? 'badge badge-primary' : t === 'LECTURE' ? 'badge badge-success' : 'badge';
  }

  formatSize(bytes: number | null): string {
    if (bytes == null) return '—';
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  }
}

function uniqueBy<T>(items: T[], id: (t: T) => number, label: (t: T) => string): { id: number; label: string }[] {
  const map = new Map<number, string>();
  for (const i of items) {
    if (!map.has(id(i))) map.set(id(i), label(i));
  }
  return [...map].map(([k, v]) => ({ id: k, label: v })).sort((a, b) => a.label.localeCompare(b.label));
}
