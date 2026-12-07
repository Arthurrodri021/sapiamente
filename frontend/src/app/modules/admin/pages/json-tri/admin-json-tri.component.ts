import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { NotificationService } from '../../../../core/services/notification.service';
import { TriHandoffService } from '../../tri-handoff.service';
import {
  MatchReport, ParsedCsv, dayScopedExamCode, matchProva, mergeProvas, parseItensCsv,
} from '../../json-tri-matcher';

/**
 * JSON x TRI ENEM — cruza o(s) JSON(s) da prova (Dia 1 e Dia 2) com o CSV de itens (microdados)
 * preenchendo o campo coItem com o CO_ITEM (questionCode preservado), e abre o resultado já
 * carregado em "Inserir provas" (JSON processado em "Arquivo de questões" + CSV em "Correção TRI").
 */
@Component({
  selector: 'app-admin-json-tri',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-json-tri.component.html',
})
export class AdminJsonTriComponent {
  private router = inject(Router);
  private notify = inject(NotificationService);
  private handoff = inject(TriHandoffService);

  protected provaFiles = signal<File[]>([]);
  protected csvFile = signal<File | null>(null);
  protected dragProva = signal(false);
  protected dragCsv = signal(false);

  protected processing = signal(false);
  protected reports = signal<MatchReport[]>([]);
  protected ready = signal(false); // processado e pronto para abrir
  /** Juntar Dia 1 + Dia 2 numa prova "Completo". Desligado = cada dia vira uma prova separada. */
  protected mergeDays = signal(true);

  protected processedFiles = signal<File[]>([]);

  protected canProcess() {
    return this.provaFiles().length > 0 && this.csvFile() !== null && !this.processing();
  }

  // ── Dropzone: JSON(s) da prova ──
  protected onProvaDrop(e: DragEvent): void {
    e.preventDefault(); this.dragProva.set(false);
    this.addProvas(Array.from(e.dataTransfer?.files ?? []));
  }
  protected onProvaPicked(e: Event): void {
    const input = e.target as HTMLInputElement;
    this.addProvas(Array.from(input.files ?? [])); input.value = '';
  }
  private addProvas(files: File[]): void {
    const json = files.filter(f => f.name.toLowerCase().endsWith('.json'));
    if (json.length === 0) { this.notify.error('Envie arquivos .json da prova.'); return; }
    this.provaFiles.update(list => {
      const names = new Set(list.map(f => f.name));
      return [...list, ...json.filter(f => !names.has(f.name))];
    });
    this.resetResult();
  }
  protected removeProva(name: string): void {
    this.provaFiles.update(list => list.filter(f => f.name !== name));
    this.resetResult();
  }

  // ── Dropzone: CSV de itens ──
  protected onCsvDrop(e: DragEvent): void {
    e.preventDefault(); this.dragCsv.set(false);
    const f = e.dataTransfer?.files?.[0]; if (f) this.acceptCsv(f);
  }
  protected onCsvPicked(e: Event): void {
    const input = e.target as HTMLInputElement;
    const f = input.files?.[0]; if (f) this.acceptCsv(f); input.value = '';
  }
  private acceptCsv(file: File): void {
    if (!file.name.toLowerCase().endsWith('.csv')) { this.notify.error('Envie o CSV ITENS_PROVA_AAAA.csv.'); return; }
    this.csvFile.set(file);
    this.resetResult();
  }

  private resetResult(): void {
    this.reports.set([]); this.ready.set(false); this.processedFiles.set([]);
  }

  // ── Processamento ──
  protected async process(): Promise<void> {
    if (!this.canProcess()) return;
    this.processing.set(true);
    this.resetResult();
    try {
      const csvText = await this.readLatin1(this.csvFile()!);
      const parsed: ParsedCsv = parseItensCsv(csvText);

      const processedProvas: any[] = [];
      const reports: MatchReport[] = [];
      let year: number | null = null;

      for (const file of this.provaFiles()) {
        const prova = JSON.parse(await file.text());
        year ??= prova.exam?.year ?? null;
        const report = matchProva(prova, parsed, file.name);
        reports.push(report);
        processedProvas.push(prova);
      }

      const toFile = (obj: any, name: string) =>
        new File([JSON.stringify(obj, null, 2)], name, { type: 'application/json' });
      // Junta num "Completo" (se ligado e houver 2+ dias) OU mantém uma prova por arquivo.
      const outputs: File[] = (this.mergeDays() && processedProvas.length > 1)
        ? [toFile(mergeProvas(processedProvas, year), `enem_${year ?? 'prova'}_completo_coitem.json`)]
        : processedProvas.map(p => {
            // Provas separadas: garante examCode distinto por dia (evita colisão Dia 1 × Dia 2).
            if (p.exam) p.exam.examCode = dayScopedExamCode(p.exam);
            return toFile(p, `${p.exam?.examCode ?? 'prova'}_coitem.json`);
          });

      this.processedFiles.set(outputs);
      this.reports.set(reports);
      this.ready.set(true);
      this.processing.set(false);

      const totalReplaced = reports.reduce((a, r) => a + r.replaced, 0);
      if (totalReplaced === 0) {
        this.notify.error('Nenhuma questão casou com o CSV. Confira o arquivo.');
      } else {
        this.notify.success(`${totalReplaced} questões casadas em ${outputs.length} prova(s). Baixe ou abra cada uma em Inserir provas.`);
      }
    } catch (err: any) {
      this.processing.set(false);
      this.notify.error(err?.message ?? 'Falha ao processar os arquivos.');
    }
  }

  protected openInProvas(file: File): void {
    if (!file || !this.csvFile()) return;
    this.handoff.set({ examFile: file, csvFile: this.csvFile()! });
    this.router.navigate(['/admin', 'provas']);
  }

  /** Baixa um JSON casado (CO_ITEM) — para reimportar depois sem refazer o cruzamento. */
  protected downloadProcessed(file: File): void {
    if (!file) return;
    const url = URL.createObjectURL(file);
    const a = document.createElement('a');
    a.href = url;
    a.download = file.name;
    a.click();
    URL.revokeObjectURL(url);
  }

  private async readLatin1(file: File): Promise<string> {
    const buf = await file.arrayBuffer();
    return new TextDecoder('iso-8859-1').decode(buf);
  }

  protected fileSizeLabel(file: File): string {
    const mb = file.size / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(1)} MB` : `${Math.ceil(file.size / 1024)} KB`;
  }
}
