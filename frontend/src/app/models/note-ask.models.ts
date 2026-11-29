export interface NoteAskRequest {
  question: string;
}

export interface NoteAskResponse {
  answer: string;
  sourcePages: number[];
  resourceId: number;
  askedAt: string;
}

export interface NoteAskMessage {
  role: 'user' | 'assistant';
  text: string;
  sourcePages?: number[];
}