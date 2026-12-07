import { Injectable, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private snack = inject(MatSnackBar);

  success(message: string): void {
    this.snack.open(message, '✕', {
      duration: 4000,
      panelClass: ['snack-success'],
      horizontalPosition: 'right',
      verticalPosition: 'top',
    });
  }

  error(message: string): void {
    this.snack.open(message, '✕', {
      duration: 6000,
      panelClass: ['snack-error'],
      horizontalPosition: 'right',
      verticalPosition: 'top',
    });
  }

  warning(message: string): void {
    this.snack.open(message, '✕', {
      duration: 5000,
      panelClass: ['snack-warning'],
      horizontalPosition: 'right',
      verticalPosition: 'top',
    });
  }

  info(message: string): void {
    this.snack.open(message, '✕', {
      duration: 4000,
      panelClass: ['snack-info'],
      horizontalPosition: 'right',
      verticalPosition: 'top',
    });
  }

  /** Toast de celebração ao desbloquear uma conquista. */
  achievement(name: string, xpReward: number): void {
    const xp = xpReward > 0 ? ` · +${xpReward} XP` : '';
    this.snack.open(`🏅 Conquista desbloqueada: ${name}!${xp}`, '✕', {
      duration: 6000,
      panelClass: ['snack-achievement', 'snack-success'],
      horizontalPosition: 'center',
      verticalPosition: 'top',
    });
  }
}
