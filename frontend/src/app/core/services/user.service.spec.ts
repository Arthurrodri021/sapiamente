import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { UserService } from './user.service';
import { UserProfile } from '../models/user.model';
import { environment } from '../../../environments/environment';

const BASE = `${environment.apiUrl}/users/me`;

function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  return {
    id: 'u1',
    name: 'Ana Silva',
    email: 'ana@example.com',
    roles: ['STUDENT'],
    plan: 'free',
    level: 2,
    xp: 350,
    streakDays: 4,
    emailVerified: true,
    coins: 120,
    lives: 3,
    livesMax: 5,
    xpToNextLevel: 50,
    levelThreshold: 200,
    ...overrides,
  };
}

describe('UserService', () => {
  let service: UserService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(UserService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('loadProfile faz GET /users/me e atualiza o signal currentProfile', () => {
    const profile = makeProfile();
    let result: UserProfile | undefined;

    expect(service.currentProfile()).toBeNull();
    service.loadProfile().subscribe(r => (result = r));

    const req = httpMock.expectOne(BASE);
    expect(req.request.method).toBe('GET');
    req.flush(profile);

    expect(result).toEqual(profile);
    expect(service.currentProfile()).toEqual(profile);
  });

  it('loadProfile com erro não altera o signal currentProfile', () => {
    let error: unknown;
    service.loadProfile().subscribe({ error: e => (error = e) });

    httpMock.expectOne(BASE).flush({ message: 'fail' }, { status: 500, statusText: 'Server Error' });

    expect(error).toBeTruthy();
    expect(service.currentProfile()).toBeNull();
  });

  it('getProfile delega para o mesmo endpoint de loadProfile', () => {
    service.getProfile().subscribe();
    const req = httpMock.expectOne(BASE);
    expect(req.request.method).toBe('GET');
    req.flush(makeProfile());
    expect(service.currentProfile()?.id).toBe('u1');
  });

  it('updateProfile faz PATCH /users/me e atualiza o signal', () => {
    const updated = makeProfile({ name: 'Ana Atualizada' });

    service.updateProfile({ name: 'Ana Atualizada' }).subscribe();

    const req = httpMock.expectOne(BASE);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ name: 'Ana Atualizada' });
    req.flush(updated);

    expect(service.currentProfile()?.name).toBe('Ana Atualizada');
  });

  it('requestEmailChange faz POST com novo e-mail e senha atual', () => {
    service.requestEmailChange({ newEmail: 'nova@example.com', currentPassword: 'senha' }).subscribe();

    const req = httpMock.expectOne(`${BASE}/email-change-request`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ newEmail: 'nova@example.com', currentPassword: 'senha' });
    req.flush({ message: 'ok' });
  });

  it('confirmEmailChange faz POST com o token', () => {
    service.confirmEmailChange('tok-9').subscribe();

    const req = httpMock.expectOne(`${BASE}/email-change-confirm`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ token: 'tok-9' });
    req.flush({ message: 'ok' });
  });
});
