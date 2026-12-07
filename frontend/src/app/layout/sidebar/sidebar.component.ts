import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

interface NavItem {
  label: string;
  icon: string;
  route: string;
}

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './sidebar.component.html',
  styleUrl: './sidebar.component.scss',
})
export class SidebarComponent {
  navItems: NavItem[] = [
    { label: 'Home',    icon: '🏠', route: '/dashboard' },
    { label: 'Provas',  icon: '📄', route: '/simulados' },
    { label: 'Ranking', icon: '🏆', route: '/ranking'   },
    { label: 'Perfil',  icon: '👤', route: '/perfil'    },
  ];
}
