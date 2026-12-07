import { CanDeactivateFn } from '@angular/router';
import { Observable } from 'rxjs';

/** Tela que pode segurar a navegação para confirmar a saída (ex.: simulado em andamento). */
export interface CanLeave {
  canLeave(): boolean | Observable<boolean>;
}

/**
 * Antes de sair da tela, pergunta a ela se pode. O simulado em andamento usa isso para
 * abrir o aviso "finalizar / pausar e sair / continuar" quando o aluno clica em outra
 * aba do menu (ou no voltar do navegador) no meio da prova.
 */
export const leaveExamGuard: CanDeactivateFn<CanLeave> = component =>
  component?.canLeave ? component.canLeave() : true;
