import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { League } from '../models/league.model';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class LeagueService {
  private http = inject(HttpClient);

  getMyLeague(): Observable<League> {
    return this.http.get<League>(`${environment.apiUrl}/league/me`);
  }
}
