import { Component, inject, Input, OnChanges, SimpleChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { ResourceApiService } from '../../services/resource-api.service';
import { NoteAskMessage } from '../../models/note-ask.models';

@Component({
  selector: 'app-resource-ask-panel',
  standalone: true,
  imports: [FormsModule],
  template: `
    <div class="ask-panel card card-pad">
      <h2 class="card-title" style="font-size: 1.05rem; margin-bottom: 8px">Ask the Notes</h2>
      <p class="field hint" style="margin: 0 0 12px">
        Questions are answered from this PDF only. Up to 20 per hour.
      </p>
      @if (error) {
        <div class="setu-alert setu-alert-danger" style="margin-bottom: 12px">{{ error }}</div>
      }
      <div class="ask-messages" role="log" aria-live="polite">
        @if (messages.length === 0) {
          <p class="field hint">Type a question about the material.</p>
        }
        @for (m of messages; track $index) {
          <div class="ask-bubble" [class.is-user]="m.role === 'user'">
            <p style="margin: 0; white-space: pre-wrap">{{ m.text }}</p>
            @if (m.role === 'assistant' && m.sourcePages?.length) {
              <p class="ask-source">Source: page {{ formatPages(m.sourcePages!) }}</p>
            }
          </div>
        }
        @if (asking) {
          <div class="ask-bubble is-loading">
            <span class="ask-spinner" aria-hidden="true"></span>
            <span>Thinking…</span>
          </div>
        }
      </div>
      <form class="ask-form" (ngSubmit)="send()">
        <textarea
          class="textarea"
          rows="2"
          maxlength="500"
          placeholder="e.g. What is a static nested class?"
          [(ngModel)]="draft"
          name="draft"
          [disabled]="asking"
        ></textarea>
        <div class="row" style="justify-content: flex-end; margin-top: 8px">
          <button type="submit" class="btn btn-primary btn-sm" [disabled]="asking || !draft.trim()">
            {{ asking ? 'Sending…' : 'Ask' }}
          </button>
        </div>
      </form>
    </div>
  `,
  styles: [
    `
      .ask-panel {
        margin-top: 20px;
      }
      .ask-messages {
        max-height: 320px;
        overflow-y: auto;
        display: flex;
        flex-direction: column;
        gap: 10px;
        margin-bottom: 12px;
      }
      .ask-bubble {
        padding: 10px 12px;
        border-radius: 10px;
        background: var(--surface-1, #f1f5f9);
        font-size: 0.95rem;
      }
      .ask-bubble.is-user {
        background: rgba(37, 99, 235, 0.1);
        align-self: flex-end;
        max-width: 95%;
      }
      .ask-bubble.is-loading {
        display: flex;
        align-items: center;
        gap: 10px;
        color: var(--color-muted, #64748b);
      }
      .ask-source {
        margin: 8px 0 0;
        font-size: 0.8rem;
        font-weight: 600;
        color: var(--color-primary, #2563eb);
      }
      .ask-spinner {
        width: 18px;
        height: 18px;
        border: 2px solid rgba(0, 0, 0, 0.12);
        border-top-color: var(--color-primary, #2563eb);
        border-radius: 50%;
        animation: ask-spin 0.7s linear infinite;
        flex-shrink: 0;
      }
      @keyframes ask-spin {
        to {
          transform: rotate(360deg);
        }
      }
    `,
  ],
})
export class ResourceAskPanelComponent implements OnChanges {
  private readonly resourceApi = inject(ResourceApiService);

  @Input({ required: true }) resourceId!: number;
  @Input() enabled = true;

  messages: NoteAskMessage[] = [];
  draft = '';
  asking = false;
  error: string | null = null;

  private sessionResourceId = 0;

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['resourceId'] && this.resourceId !== this.sessionResourceId) {
      this.sessionResourceId = this.resourceId;
      this.messages = [];
      this.draft = '';
      this.error = null;
    }
  }

  send(): void {
    const question = this.draft.trim();
    if (!question || this.asking || !this.enabled) {
      return;
    }
    this.error = null;
    this.messages.push({ role: 'user', text: question });
    this.draft = '';
    this.asking = true;
    this.resourceApi.ask(this.resourceId, question).subscribe({
      next: (res) => {
        this.asking = false;
        this.messages.push({
          role: 'assistant',
          text: res.answer,
          sourcePages: res.sourcePages,
        });
      },
      error: (err: HttpErrorResponse) => {
        this.asking = false;
        this.messages.pop();
        this.draft = question;
        this.error = friendlyAskError(err);
      },
    });
  }

  formatPages(pages: number[]): string {
    return pages.join(', ');
  }
}

function friendlyAskError(err: HttpErrorResponse): string {
  const body = err.error as { message?: string } | null;
  const msg = body?.message;
  if (err.status === 429) {
    return msg ?? 'AI is busy, try again in a minute.';
  }
  if (err.status === 422) {
    return msg ?? 'These notes do not have enough readable text.';
  }
  if (err.status === 403) {
    return 'You cannot access this material.';
  }
  if (err.status === 400) {
    return msg ?? 'Could not answer from these notes.';
  }
  if (err.status === 401) {
    return 'Please sign in again.';
  }
  return msg ?? 'Something went wrong. Try again.';
}