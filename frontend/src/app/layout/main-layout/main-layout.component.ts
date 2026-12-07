import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { TopbarComponent } from '../topbar/topbar.component';
import { OnboardingComponent } from '../../modules/onboarding/onboarding.component';
import { RewardCalendarComponent } from '../../shared/components/reward-calendar/reward-calendar.component';
import { TermsConsentComponent } from '../../modules/legal/terms-consent.component';
import { ExamCountdownComponent } from '../../shared/components/exam-countdown/exam-countdown.component';

@Component({
  selector: 'app-main-layout',
  standalone: true,
  imports: [RouterOutlet, TopbarComponent, OnboardingComponent, RewardCalendarComponent, TermsConsentComponent, ExamCountdownComponent],
  templateUrl: './main-layout.component.html',
  styleUrl: './main-layout.component.scss',
})
export class MainLayoutComponent {}
