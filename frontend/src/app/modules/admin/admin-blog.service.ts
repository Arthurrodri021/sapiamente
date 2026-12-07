import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export type AdminBlogStatus = 'DRAFT' | 'PUBLISHED' | 'SCHEDULED';

/** Artigo no admin (todos os status). Espelha AdminBlogDtos.AdminBlogPostResponse. */
export interface AdminBlogPost {
  id: string;
  slug: string;
  title: string;
  excerpt: string | null;
  content: string;
  coverUrl: string | null;
  category: string;
  categoryLabel: string;
  tags: string[];
  authorName: string | null;
  status: AdminBlogStatus;
  /** SCHEDULED cuja data já passou aparece como PUBLISHED. */
  effectiveStatus: AdminBlogStatus;
  publishedAt: string | null;
  readingMinutes: number;
  seoTitle: string | null;
  seoDescription: string | null;
  createdAt: string | null;
  updatedAt: string | null;
}

/** Payload de criação/edição (slug vazio = gerado do título; readingMinutes null = calculado). */
export interface AdminBlogPayload {
  title: string;
  slug: string | null;
  excerpt: string | null;
  content: string;
  coverUrl: string | null;
  category: string;
  tags: string[];
  authorName: string | null;
  status: AdminBlogStatus;
  publishedAt: string | null;
  readingMinutes: number | null;
  seoTitle: string | null;
  seoDescription: string | null;
}

/** Cliente HTTP da Área do Administrador — Blog (/api/admin/blog). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminBlogService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/blog`;

  list(): Observable<AdminBlogPost[]> {
    return this.http.get<AdminBlogPost[]>(`${this.base}/posts`);
  }

  create(payload: AdminBlogPayload): Observable<AdminBlogPost> {
    return this.http.post<AdminBlogPost>(`${this.base}/posts`, payload);
  }

  update(id: string, payload: AdminBlogPayload): Observable<AdminBlogPost> {
    return this.http.put<AdminBlogPost>(`${this.base}/posts/${id}`, payload);
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/posts/${id}`);
  }

  publish(id: string): Observable<AdminBlogPost> {
    return this.http.post<AdminBlogPost>(`${this.base}/posts/${id}/publish`, {});
  }

  unpublish(id: string): Observable<AdminBlogPost> {
    return this.http.post<AdminBlogPost>(`${this.base}/posts/${id}/unpublish`, {});
  }

  /** POST capa (JPEG/PNG/WebP, máx. 5 MB) → R2 em blog/<arquivo>. */
  uploadCover(file: File): Observable<{ url: string; key: string }> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<{ url: string; key: string }>(`${this.base}/cover`, form);
  }
}
