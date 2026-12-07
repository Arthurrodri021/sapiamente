import { Injectable } from '@angular/core';

/** Arquivos prontos para pré-carregar na tela "Inserir provas" (entregues pela aba JSON x TRI ENEM). */
export interface TriHandoff {
  examFile: File;   // JSON da prova já com coItem = CO_ITEM (questionCode preservado)
  csvFile: File;    // CSV de itens (microdados) para o card de Correção TRI
}

/**
 * Ponte entre a aba "JSON x TRI ENEM" e "Inserir provas": guarda os arquivos processados em
 * memória (consumo único). Arquivos não cabem na URL, por isso vão por este serviço singleton.
 */
@Injectable({ providedIn: 'root' })
export class TriHandoffService {
  private pending: TriHandoff | null = null;

  set(handoff: TriHandoff): void {
    this.pending = handoff;
  }

  /** Retorna e LIMPA o handoff pendente (consumo único). */
  take(): TriHandoff | null {
    const h = this.pending;
    this.pending = null;
    return h;
  }
}
