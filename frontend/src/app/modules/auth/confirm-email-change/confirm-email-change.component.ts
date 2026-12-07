import { Component, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { UserService } from '../../../core/services/user.service';
import { MascotLoaderComponent } from '../../../shared/components/mascot-loader/mascot-loader.component';

type State = 'loading' | 'success' | 'error';

@Component({
  selector: 'app-confirm-email-change',
  standalone: true,
  imports: [RouterLink, MascotLoaderComponent],
  templateUrl: './confirm-email-change.component.html',
  styleUrl: './confirm-email-change.component.scss',
})
export class ConfirmEmailChangeComponent implements OnInit {
  state = signal<State>('loading');
  errorMessage = signal('');

  constructor(
    private route: ActivatedRoute,
    private userService: UserService,
    private router: Router,
  ) {}

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');

    if (!token) {
      this.state.set('error');
      this.errorMessage.set('Link inválido. Solicite uma nova alteração de e-mail pelo seu perfil.');
      return;
    }

    this.userService.confirmEmailChange(token).subscribe({
      next: () => {
        this.state.set('success');
        setTimeout(() => this.router.navigate(['/auth/login']), 3000);
      },
      error: (err) => {
        this.state.set('error');
        this.errorMessage.set(
          err.status === 400
            ? 'Link expirado ou inválido. Solicite uma nova alteração de e-mail pelo seu perfil.'
            : 'Ocorreu um erro. Tente novamente.'
        );
      },
    });
  }
}
