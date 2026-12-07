import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NotificationService } from './notification.service';

describe('NotificationService', () => {
  let service: NotificationService;
  let snackMock: { open: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    snackMock = { open: vi.fn() };
    TestBed.configureTestingModule({
      providers: [{ provide: MatSnackBar, useValue: snackMock }],
    });
    service = TestBed.inject(NotificationService);
  });

  it('success abre snackbar com painel snack-success e 4s de duração', () => {
    service.success('Salvo!');
    expect(snackMock.open).toHaveBeenCalledWith('Salvo!', '✕', expect.objectContaining({
      duration: 4000,
      panelClass: ['snack-success'],
      horizontalPosition: 'right',
      verticalPosition: 'top',
    }));
  });

  it('error abre snackbar com painel snack-error e 6s de duração', () => {
    service.error('Falhou');
    expect(snackMock.open).toHaveBeenCalledWith('Falhou', '✕', expect.objectContaining({
      duration: 6000,
      panelClass: ['snack-error'],
    }));
  });

  it('warning abre snackbar com painel snack-warning e 5s de duração', () => {
    service.warning('Atenção');
    expect(snackMock.open).toHaveBeenCalledWith('Atenção', '✕', expect.objectContaining({
      duration: 5000,
      panelClass: ['snack-warning'],
    }));
  });

  it('info abre snackbar com painel snack-info e 4s de duração', () => {
    service.info('Informativo');
    expect(snackMock.open).toHaveBeenCalledWith('Informativo', '✕', expect.objectContaining({
      duration: 4000,
      panelClass: ['snack-info'],
    }));
  });
});
