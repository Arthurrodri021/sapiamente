import { Component, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { MascotLoaderComponent } from '../../../shared/components/mascot-loader/mascot-loader.component';

type State = 'loading' | 'success' | 'error';

@Component({
  selector: 'app-confirm-email',
  standalone: true,
  imports: [RouterLink, MascotLoaderComponent],
  templateUrl: './confirm-email.component.html',
  styleUrl: './confirm-email.component.scss',
})
export class ConfirmEmailComponent implements OnInit {
  state = signal<State>('loading');
  errorMessage = signal('');

  constructor(
    private route: ActivatedRoute,
    private auth: AuthService,
    private router: Router,
  ) {}

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');

    if (!token) {
      this.state.set('error');
      this.errorMessage.set('Link inválido. Solicite um novo e-mail de confirmação.');
      return;
    }

    this.auth.confirmEmail(token).subscribe({
      next: () => {
        this.state.set('success');
        setTimeout(() => this.router.navigate(['/dashboard']), 2000);
      },
      error: (err) => {
        this.state.set('error');
        this.errorMessage.set(
          err.status === 400
            ? 'Link expirado ou inválido. Solicite um novo e-mail de confirmação.'
            : 'Ocorreu um erro. Tente novamente.'
        );
      },
    });
  }
}
