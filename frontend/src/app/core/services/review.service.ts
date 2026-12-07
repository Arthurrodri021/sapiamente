import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ReviewAnswer, ReviewQuestion, ReviewSummary } from '../models/review.model';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class ReviewService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/review`;

  getSummary(): Observable<ReviewSummary> {
    return this.http.get<ReviewSummary>(`${this.base}/summary`);
  }

  getNext(limit = 20): Observable<{ items: ReviewQuestion[] }> {
    return this.http.get<{ items: ReviewQuestion[] }>(`${this.base}/next`, {
      params: new HttpParams().set('limit', limit),
    });
  }

  answer(questionId: string, selectedOptionIds: string[]): Observable<ReviewAnswer> {
    return this.http.post<ReviewAnswer>(`${this.base}/${questionId}/answer`, { selectedOptionIds });
  }
}
