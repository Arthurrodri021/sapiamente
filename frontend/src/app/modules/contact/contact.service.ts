import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface ContactPayload {
  name: string;
  email: string;
  topic: string;
  message: string;
}

/** Cliente HTTP do Fale Conosco (público). */
@Injectable({ providedIn: 'root' })
export class ContactService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/contact`;

  /** Temas disponíveis (fonte única no backend). */
  topics(): Observable<string[]> {
    return this.http.get<string[]>(`${this.base}/topics`);
  }

  submit(payload: ContactPayload): Observable<{ sent: boolean }> {
    return this.http.post<{ sent: boolean }>(this.base, payload);
  }
}
