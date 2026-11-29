import { Component, inject, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { ResourceApiService } from '../../services/resource-api.service';
import { ResourceItem } from '../../models/portal.models';
import { ResourceAskPanelComponent } from './resource-ask-panel.component';

@Component({
  selector: 'app-student-resource-view',
  standalone: true,
  imports: [ResourceAskPanelComponent],
  templateUrl: './student-resource-view.component.html',
})
export class StudentResourceViewComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly resourceApi = inject(ResourceApiService);

  resource: ResourceItem | null = null;
  videoUrl: string | null = null;
  error: string | null = null;
  askPanelOpen = false;

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    const askQuery = this.route.snapshot.queryParamMap.get('ask');
    this.askPanelOpen = askQuery === '1' || askQuery === 'true';
    this.resourceApi.get(id).subscribe({
      next: (r) => {
        this.resource = r;
        if (r.resourceType === 'LECTURE') {
          this.resourceApi.access(id).subscribe({
            next: (a) => (this.videoUrl = a.secureUrl),
            error: () => (this.error = 'Cannot play lecture'),
          });
        }
      },
      error: () => (this.error = 'Resource not found or access denied'),
    });
  }

  canAskNotes(): boolean {
    if (!this.resource) {
      return false;
    }
    return this.resource.resourceType === 'NOTE' || this.resource.resourceType === 'OTHER';
  }

  toggleAskPanel(): void {
    this.askPanelOpen = !this.askPanelOpen;
  }

  openDocument(): void {
    if (!this.resource) {
      return;
    }
    this.resourceApi.access(this.resource.id).subscribe({
      next: (access) => {
        window.open(access.secureUrl, '_blank', 'noopener,noreferrer');
      },
      error: () => (this.error = 'Cannot open file'),
    });
  }
}