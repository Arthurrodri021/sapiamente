import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { BlogPostDetail, BlogPostPage, BlogPostSummary } from './blog.model';

export interface BlogListQuery {
  page?: number;
  size?: number;
  category?: string;
  q?: string;
}

/** Cliente HTTP do blog público (/api/public/blog — sem login). */
@Injectable({ providedIn: 'root' })
export class BlogService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/public/blog`;

  list(query: BlogListQuery = {}): Observable<BlogPostPage> {
    let params = new HttpParams();
    if (query.page) params = params.set('page', query.page);
    if (query.size) params = params.set('size', query.size);
    if (query.category) params = params.set('category', query.category);
    if (query.q?.trim()) params = params.set('q', query.q.trim());
    return this.http.get<BlogPostPage>(`${this.base}/posts`, { params });
  }

  get(slug: string): Observable<BlogPostDetail> {
    return this.http.get<BlogPostDetail>(`${this.base}/posts/${encodeURIComponent(slug)}`);
  }

  related(slug: string, limit = 3): Observable<BlogPostSummary[]> {
    return this.http.get<BlogPostSummary[]>(
      `${this.base}/posts/${encodeURIComponent(slug)}/related`, { params: { limit } });
  }
}
