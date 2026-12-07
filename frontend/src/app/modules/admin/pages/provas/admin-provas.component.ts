import { Component, OnDestroy, OnInit, computed, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subscription, interval, switchMap } from 'rxjs';
import { AdminProvasService, ImportProgress } from '../../admin-provas.service';
import { AdminTriService, DifficultyRecalcResult, TriImportResult, TriSummary } from '../../admin-tri.service';
import { TriHandoffService } from '../../tri-handoff.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ExamMetadata, ParsedQuestion, ProvaListItem, UpdateProvaMetadataPayload } from '../../admin.models';

interface ImageEntry {
  file: File;
  /** Nome completo do arquivo, com extensão (ex.: 'Q3.png'). Chave única no @for/remoção. */
  name: string;
  /** Identificador de vínculo com a questão: nome sem extensão, minúsculo (ex.: 'q3'). */
  matchKey: string;
  previewUrl: string;
}

const MAX_FILE_MB = 20;

/**
 * Inserir provas — ligado ao backend real (POST/GET/PATCH /api/admin/provas).
 *
 * O parsing oficial (e a criação de Exam/Questions/Answers) acontece no backend;
 * o navegador faz apenas uma pré-visualização do JSON ({exam, questions}) antes do envio.
 */
@Component({
  selector: 'app-admin-provas',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './admin-provas.component.html',
})
export class AdminProvasComponent implements OnInit, OnDestroy {
  private api = inject(AdminProvasService);
  private tri = inject(AdminTriService);
  private triHandoff = inject(TriHandoffService);
  private notify = inject(NotificationService);

  protected uploads = signal<ProvaListItem[]>([]);

  // ── Stepper (estado SÓ de exibição: mostra/oculta seções; envio e dados não mudam) ──
  protected readonly steps = [
    { n: 1, label: 'Arquivos',       hint: 'Prova, gabarito, CSV e imagens' },
    { n: 2, label: 'Dados da prova', hint: 'Nome, banca, ano, duração' },
    { n: 3, label: 'Revisão',        hint: 'Pré-visualização das questões' },
    { n: 4, label: 'Publicação',     hint: 'Publicar, rascunho ou agendar' },
  ] as const;
  protected step = signal<1 | 2 | 3 | 4>(1);
  protected readonly letters = 'ABCDEFGHIJ';

  protected goStep(n: number): void {
    if (n === 1 || this.examFile()) this.step.set(Math.min(4, Math.max(1, n)) as 1 | 2 | 3 | 4);
  }

  // ── Correção TRI: import dos parâmetros (microdados INEP) ──
  protected triFile = signal<File | null>(null);
  protected dragTri = signal(false);
  /** Fonte derivada do nome do arquivo (ex.: ITENS_PROVA_2023.csv → "ENEM 2023"); editável. */
  protected triSource = signal('');
  protected triDScale = signal(1.0);
  protected triImporting = signal(false);
  protected triResult = signal<TriImportResult | null>(null);
  protected triSummary = signal<TriSummary | null>(null);
  protected difficultyRecalcing = signal(false);
  protected difficultyResult = signal<DifficultyRecalcResult | null>(null);

  // ── Estado dos dropzones ──
  protected examFile = signal<File | null>(null);
  protected gabaritoFile = signal<File | null>(null);
  protected images = signal<ImageEntry[]>([]);
  protected dragExam = signal(false);
  protected dragGabarito = signal(false);
  protected dragImages = signal(false);
  protected fileError = signal<string | null>(null);
  protected gabaritoError = signal<string | null>(null);

  /** O slot de gabarito (PDF de respostas) só se aplica quando a prova é um PDF. */
  protected isPdfExam = computed(() =>
    this.examFile()?.name.toLowerCase().endsWith('.pdf') ?? false);

  protected autoGabarito = signal(true);
  protected uploading = signal(false);
  /** Percentual REAL de bytes enviados no upload da prova (null = indeterminado/sem envio). */
  protected uploadPct = signal<number | null>(null);
  /** Progresso REAL do processamento no servidor (questões/imagens), via polling. */
  protected uploadProc = signal<ImportProgress | null>(null);
  /** Percentual REAL de bytes enviados no envio de imagens (dropzone ou linha). */
  protected imagesPct = signal<number | null>(null);
  /** Progresso REAL do processamento das imagens no servidor, via polling. */
  protected imagesProc = signal<ImportProgress | null>(null);
  /** provaId cujas imagens avulsas estão sendo enviadas (desabilita o botão da linha). */
  protected uploadingImagesFor = signal<string | null>(null);

  private pollSub?: Subscription;

  // ── Exibição da barra da prova (bytes → processamento no servidor) ──
  protected uploadBar = computed(() => this.progressBar(this.uploadPct(), this.uploadProc()));
  // ── Exibição da barra das imagens ──
  protected imagesBar = computed(() => this.progressBar(this.imagesPct(), this.imagesProc()));
  /** Prova destino selecionada no dropzone para "Enviar imagens". */
  protected imgTargetProvaId = signal<string>('');
  /** Provas existentes que podem receber imagens (uploads com provaId). */
  protected provasComId = computed(() => this.uploads().filter(u => u.provaId));

  // ── Metadados (lidos do JSON, informativos — o backend usa o próprio arquivo) ──
  protected meta = signal<ExamMetadata>(this.emptyMeta());

  // ── Preview ──
  protected parsedQuestions = signal<ParsedQuestion[]>([]);
  protected parseWarning = signal<string | null>(null);
  protected lastAvisos = signal<string[]>([]);

  protected canSubmit = computed(() =>
    this.examFile() !== null && !this.uploading());

  /** Card de Correção TRI só aparece quando o arquivo carregado é uma prova do ENEM. */
  protected isEnemExam = computed(() => {
    if (this.examFile() === null) return false;
    const m = this.meta();
    return `${m.banca} ${m.nome}`.toLowerCase().includes('enem');
  });

  protected readonly visibilidades: { id: ExamMetadata['visibilidade']; label: string }[] = [
    { id: 'publicar', label: 'Publicar' },
    { id: 'rascunho', label: 'Rascunho' },
    { id: 'agendar',  label: 'Agendar' },
  ];

  /** Combo de duração: 30 min até 10 h, de 30 em 30 min. */
  protected readonly duracaoOptions: { min: number; label: string }[] =
    Array.from({ length: 20 }, (_, i) => {
      const min = (i + 1) * 30;
      const h = Math.floor(min / 60);
      const m = min % 60;
      const label = h === 0 ? `${m} min` : (m === 0 ? `${h}h` : `${h}h${m.toString().padStart(2, '0')}`);
      return { min, label };
    });

  /** Combo de disciplina: matérias vigentes (áreas do ENEM) ou Multidisciplinar. */
  protected readonly disciplinaOptions: string[] = [
    'Multidisciplinar',
    'Linguagens, Códigos e suas Tecnologias',
    'Ciências Humanas e suas Tecnologias',
    'Ciências da Natureza e suas Tecnologias',
    'Matemática e suas Tecnologias',
  ];

  constructor() {
    // Sem arquivo de prova (removido ou upload concluído) → volta à etapa 1.
    effect(() => { if (!this.examFile()) this.step.set(1); });
  }

  ngOnInit(): void {
    this.reloadUploads();
    this.loadTriSummary();
    this.consumeHandoff();
  }

  /** Recebe os arquivos prontos da aba "JSON x TRI ENEM" e pré-carrega os dropzones. */
  private consumeHandoff(): void {
    const h = this.triHandoff.take();
    if (!h) return;
    this.acceptExamFile(h.examFile);
    this.acceptTriFile(h.csvFile);
    this.notify.success('Prova processada carregada. Revise e importe; depois confirme os parâmetros TRI.');
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Correção TRI — import dos parâmetros a,b,c dos microdados do INEP (CSV)
  // ════════════════════════════════════════════════════════════════════════════

  private loadTriSummary(): void {
    this.tri.summary().subscribe({ next: s => this.triSummary.set(s), error: () => {} });
  }

  protected onTriDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragTri.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) this.acceptTriFile(file);
  }

  protected onTriPicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) this.acceptTriFile(file);
    input.value = '';
  }

  private acceptTriFile(file: File): void {
    if (!file.name.toLowerCase().endsWith('.csv')) {
      this.notify.error('Envie o CSV de itens dos microdados (ITENS_PROVA_AAAA.csv).');
      return;
    }
    this.triFile.set(file);
    this.triResult.set(null);
    this.triSource.set(this.deriveSource(file.name));
  }

  /** Deriva a fonte do nome do arquivo: extrai o ano (ITENS_PROVA_2023.csv → "ENEM 2023"). */
  private deriveSource(filename: string): string {
    const m = filename.match(/(19|20)\d{2}/);
    return m ? `ENEM ${m[0]}` : filename.replace(/\.[^.]+$/, '');
  }

  protected removeTriFile(): void {
    this.triFile.set(null);
    this.triResult.set(null);
  }

  protected runTriImport(): void {
    const f = this.triFile();
    if (!f || this.triImporting()) return;
    this.triImporting.set(true);
    this.tri.import(f, this.triDScale(), this.triSource().trim()).subscribe({
      next: r => {
        this.triResult.set(r);
        this.triImporting.set(false);
        this.loadTriSummary();
        this.notify.success(`Parâmetros importados: ${r.calibrated} itens calibrados.`);
      },
      error: () => {
        this.triImporting.set(false);
        this.notify.error('Falha no import dos parâmetros. Confira o CSV e tente novamente.');
      },
    });
  }

  private reloadUploads(): void {
    this.api.list().subscribe({
      next: list => this.uploads.set(list),
      error: () => this.notify.error('Não foi possível carregar os uploads.'),
    });
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Dropzone 1 — arquivo de questões (.pdf | .json, até 20 MB)
  // ════════════════════════════════════════════════════════════════════════════

  protected onExamDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragExam.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) this.acceptExamFile(file);
  }

  protected onExamPicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) this.acceptExamFile(file);
    input.value = '';
  }

  private acceptExamFile(file: File): void {
    this.fileError.set(null);
    const ext = file.name.toLowerCase().split('.').pop();
    if (ext !== 'pdf' && ext !== 'json') {
      this.fileError.set('Formato não suportado — envie um arquivo .pdf ou .json.');
      return;
    }
    if (file.size > MAX_FILE_MB * 1024 * 1024) {
      this.fileError.set(`Arquivo acima de ${MAX_FILE_MB} MB.`);
      return;
    }
    this.examFile.set(file);
    this.lastAvisos.set([]);
    if (ext === 'json') {
      this.parseJson(file);
    } else {
      this.parsedQuestions.set([]);
      this.parseWarning.set('As questões do PDF são extraídas no servidor. Confira e ajuste os dados abaixo.');
      // Pré-preenche o card com o que dá para inferir do nome do arquivo (ENEM/ano/dia).
      const year = this.yearFromFilename(file.name);
      const day = this.dayFromFilename(file.name);
      this.meta.set({
        ...this.emptyMeta(),
        nome: year ? `ENEM ${year}${day ? ' — Dia ' + day : ''}` : file.name.replace(/\.[^.]+$/, ''),
        banca: 'ENEM',
        ano: year,
        duracaoMin: 330, // ENEM: 5h30 (ajustável no combo)
        disciplina: 'Multidisciplinar',
      });
    }
  }

  /** Lê o JSON real ({exam, questions}) só para a pré-visualização e metadados informativos. */
  private parseJson(file: File): void {
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const json = JSON.parse(String(reader.result)) as {
          exam?: { name?: string; examType?: string; year?: number; durationMinutes?: number };
          questions?: Array<{
            questionCode?: string;
            subject?: string; difficulty?: string; statement?: string;
            answers?: Array<{ text?: string; correct?: boolean }>;
          }>;
        };
        const questions = json.questions ?? [];
        this.parsedQuestions.set(questions.map((q, i) => ({
          numero: i + 1,
          codigo: q.questionCode?.trim() || undefined,
          disciplina: q.subject ?? '',
          dificuldade: q.difficulty ?? '',
          enunciado: q.statement ?? '',
          imagem: this.extractImage(q.statement),
          alternativas: (q.answers ?? []).map(a => a.text ?? ''),
          correta: (q.answers ?? []).findIndex(a => a.correct === true),
        })));
        this.parseWarning.set(questions.length === 0
          ? 'Nenhuma questão encontrada no arquivo — confira o campo "questions".'
          : null);

        this.meta.set({
          ...this.emptyMeta(),
          nome: json.exam?.name ?? file.name.replace(/\.[^.]+$/, ''),
          banca: json.exam?.examType ?? '',
          ano: json.exam?.year ?? null,
          duracaoMin: json.exam?.durationMinutes ?? null,
          numQuestoes: questions.length || null,
        });
      } catch {
        this.parsedQuestions.set([]);
        this.parseWarning.set('JSON inválido — não foi possível interpretar o arquivo.');
      }
    };
    reader.readAsText(file);
  }

  /** Extrai o nome da imagem da 1ª tag |img|CODE.ext|/img| do enunciado, se houver. */
  private extractImage(statement?: string): string | undefined {
    if (!statement) return undefined;
    const m = statement.match(/\|img\|([^|]+)\|\/img\|/);
    return m ? m[1] : undefined;
  }

  protected removeExamFile(): void {
    this.examFile.set(null);
    this.gabaritoFile.set(null);
    this.gabaritoError.set(null);
    this.parsedQuestions.set([]);
    this.parseWarning.set(null);
    this.lastAvisos.set([]);
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Gabarito (PDF de respostas do INEP) — cruzamento questão × alternativa correta
  // ════════════════════════════════════════════════════════════════════════════

  protected onGabaritoDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragGabarito.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) this.acceptGabaritoFile(file);
  }

  protected onGabaritoPicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) this.acceptGabaritoFile(file);
    input.value = '';
  }

  private acceptGabaritoFile(file: File): void {
    this.gabaritoError.set(null);
    if (!file.name.toLowerCase().endsWith('.pdf')) {
      this.gabaritoError.set('Envie o gabarito em PDF.');
      return;
    }
    if (file.size > MAX_FILE_MB * 1024 * 1024) {
      this.gabaritoError.set(`Arquivo acima de ${MAX_FILE_MB} MB.`);
      return;
    }
    this.gabaritoFile.set(file);
  }

  protected removeGabaritoFile(): void {
    this.gabaritoFile.set(null);
    this.gabaritoError.set(null);
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Dropzone 2 — imagens (PNG/JPG, várias; vínculo pelo nome, ex.: Q3.png)
  // ════════════════════════════════════════════════════════════════════════════

  protected onImagesDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragImages.set(false);
    this.acceptImages(Array.from(event.dataTransfer?.files ?? []));
  }

  protected onImagesPicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.acceptImages(Array.from(input.files ?? []));
    input.value = '';
  }

  private acceptImages(files: File[]): void {
    const valid = files.filter(f => /image\/(png|jpe?g)/.test(f.type));
    if (valid.length === 0) return;
    this.images.update(list => {
      const existing = new Set(list.map(i => i.name));
      const additions = valid
        .filter(file => !existing.has(file.name))
        .map(file => ({
          file,
          name: file.name,
          matchKey: file.name.replace(/\.[^.]+$/, '').toLowerCase(),
          previewUrl: URL.createObjectURL(file),
        }));
      return [...list, ...additions];
    });
  }

  protected removeImage(name: string): void {
    this.images.update(list => {
      const target = list.find(i => i.name === name);
      if (target) URL.revokeObjectURL(target.previewUrl);
      return list.filter(i => i.name !== name);
    });
  }

  protected imageFor(q: ParsedQuestion): string | null {
    if (!q.imagem) return null;
    const wanted = q.imagem.replace(/\.[^.]+$/, '').toLowerCase();
    return this.images().find(i => i.matchKey === wanted)?.previewUrl ?? null;
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Envio
  // ════════════════════════════════════════════════════════════════════════════

  protected updateMeta<K extends keyof ExamMetadata>(key: K, value: ExamMetadata[K]): void {
    this.meta.update(m => ({ ...m, [key]: value }));
  }

  /** asDraft=true mantém rascunho; senão publica (ou agenda, conforme a visibilidade). */
  protected submit(asDraft: boolean): void {
    this.doSubmit(asDraft, false);
  }

  /** replace=true reenvia com substituição (apaga a prova de mesmo código antes de importar). */
  private doSubmit(asDraft: boolean, replace: boolean): void {
    const file = this.examFile();
    if (!file || this.uploading()) return;

    this.uploading.set(true);
    this.uploadPct.set(0);
    this.uploadProc.set(null);
    this.lastAvisos.set([]);
    const targetStatus: 'PUBLISHED' | 'SCHEDULED' | null = asDraft
      ? null
      : (this.meta().visibilidade === 'agendar' ? 'SCHEDULED' : 'PUBLISHED');

    const jobId = this.newJobId();
    this.startPolling(jobId, this.uploadProc);

    this.api.upload(file, this.images().map(i => i.file), jobId, this.gabaritoFile(), replace).subscribe({
      next: ev => {
        this.uploadPct.set(ev.progress);
        if (!ev.done || !ev.response) return;
        const res = ev.response;
        this.lastAvisos.set(res.avisos ?? []);
        // Nº de questões só é conhecido após a extração no servidor → preenche o card com a contagem real.
        this.updateMeta('numQuestoes', res.questoesDetectadas || null);
        const base = res.provaId
          ? `Prova importada (${res.questoesDetectadas} questões).`
          : 'Arquivo registrado para revisão.';

        // Aplica os "Dados da prova" do card ao exame recém-criado; depois publica/agenda se for o caso.
        if (res.provaId) {
          this.api.updateMetadata(res.provaId, this.buildMetaPayload(file)).subscribe({
            next: () => this.applyStatusAndFinish(res.provaId!, base, targetStatus, asDraft),
            error: () => this.applyStatusAndFinish(res.provaId!, base, targetStatus, asDraft), // metadata é best-effort
          });
        } else {
          // PDF sem questões detectadas: registrado para revisão manual, sem prova para publicar.
          this.notify.success(base);
          this.finishUpload();
        }
      },
      error: err => {
        this.stopPolling();
        this.uploading.set(false);
        this.uploadPct.set(null);
        this.uploadProc.set(null);
        // 409 = já existe prova com esse código → oferece substituir (apaga a antiga e reimporta limpo).
        if (err?.status === 409 && !replace) {
          const msg = err?.error?.message ?? 'Já existe uma prova com esse código.';
          if (confirm(`${msg}\n\nSubstituir a versão anterior? Isso APAGA a prova antiga e as tentativas dela.`)) {
            this.doSubmit(asDraft, true);
          }
          return;
        }
        this.notify.error(err?.error?.message ?? 'Falha no upload da prova.');
      },
    });
  }

  /** Monta o payload de metadados a partir do card "Dados da prova". */
  private buildMetaPayload(file: File): UpdateProvaMetadataPayload {
    const m = this.meta();
    const payload: UpdateProvaMetadataPayload = {
      name: m.nome?.trim() ?? '',
      examType: m.banca?.trim() ?? '',
      year: m.ano,
      durationMinutes: m.duracaoMin,
    };
    const day = this.dayFromFilename(file.name);
    if (day != null) payload.examDay = day;
    // Disciplina específica → grava como tag (reconstrói as tags padrão para não perdê-las).
    if (m.disciplina && m.disciplina !== 'Multidisciplinar') {
      const tags: string[] = [];
      if (m.banca?.trim()) {
        tags.push(m.banca.trim());
        if (m.ano) tags.push(`${m.banca.trim()} ${m.ano}`);
      }
      tags.push(m.disciplina);
      payload.tags = tags;
    }
    return payload;
  }

  /** Publica/agenda (se pedido) e finaliza o fluxo de upload. */
  private applyStatusAndFinish(
    provaId: string,
    base: string,
    targetStatus: 'PUBLISHED' | 'SCHEDULED' | null,
    asDraft: boolean,
  ): void {
    if (targetStatus) {
      this.api.updateStatus(provaId, targetStatus).subscribe({
        next: () => {
          this.notify.success(`${base} ${targetStatus === 'SCHEDULED' ? 'Agendada.' : 'Publicada.'}`);
          this.finishUpload();
        },
        error: () => {
          this.notify.error('Prova importada, mas falhou ao publicar. Publique pela lista.');
          this.finishUpload();
        },
      });
    } else {
      this.notify.success(asDraft ? `${base} Salva como rascunho.` : base);
      this.finishUpload();
    }
  }

  private finishUpload(): void {
    this.stopPolling();
    this.uploading.set(false);
    this.uploadPct.set(null);
    this.uploadProc.set(null);
    this.resetFiles();
    this.reloadUploads();
  }

  // ── Ações na lista de uploads ──
  protected publishRow(row: ProvaListItem): void {
    if (!row.provaId) return;
    this.api.updateStatus(row.provaId, 'PUBLISHED').subscribe({
      next: () => { this.notify.success('Prova publicada.'); this.reloadUploads(); },
      error: () => this.notify.error('Falha ao publicar.'),
    });
  }

  protected draftRow(row: ProvaListItem): void {
    if (!row.provaId) return;
    this.api.updateStatus(row.provaId, 'DRAFT').subscribe({
      next: () => { this.notify.success('Prova movida para rascunho.'); this.reloadUploads(); },
      error: () => this.notify.error('Falha ao atualizar.'),
    });
  }

  /** Abre o seletor de imagens e envia as escolhidas para a prova da linha (R2). */
  protected addImagesToRow(row: ProvaListItem): void {
    if (!row.provaId || this.uploadingImagesFor()) return;
    const provaId = row.provaId;
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/png,image/jpeg,image/webp';
    input.multiple = true;
    input.onchange = () => {
      const files = Array.from(input.files ?? []);
      if (files.length) this.sendImages(provaId, files);
    };
    input.click();
  }

  private sendImages(provaId: string, files: File[], clearDropzone = false): void {
    this.uploadingImagesFor.set(provaId);
    this.imagesPct.set(0);
    this.imagesProc.set(null);
    const jobId = this.newJobId();
    this.startPolling(jobId, this.imagesProc);
    this.api.addImages(provaId, files, jobId).subscribe({
      next: ev => {
        this.imagesPct.set(ev.progress);
        if (!ev.done || !ev.response) return;
        const res = ev.response;
        if (res.warnings?.length) {
          this.notify.error(`${res.stored} enviada(s). ${res.warnings.join(' ')}`);
        } else {
          this.notify.success(`${res.stored} imagem(ns) enviada(s).`);
        }
        this.stopPolling();
        this.uploadingImagesFor.set(null);
        this.imagesPct.set(null);
        this.imagesProc.set(null);
        if (clearDropzone) this.clearDropzoneImages();
        this.reloadUploads();
      },
      error: err => {
        this.stopPolling();
        this.notify.error(err?.error?.message ?? 'Falha ao enviar imagens.');
        this.uploadingImagesFor.set(null);
        this.imagesPct.set(null);
        this.imagesProc.set(null);
      },
    });
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Progresso REAL (bytes de rede + processamento no servidor via polling)
  // ════════════════════════════════════════════════════════════════════════════

  private newJobId(): string {
    return typeof crypto !== 'undefined' && crypto.randomUUID
      ? crypto.randomUUID()
      : `job-${Date.now()}-${Math.floor(Math.random() * 1e9)}`;
  }

  /** Faz polling do progresso de processamento no servidor e joga no signal informado. */
  private startPolling(jobId: string, target: { set(v: ImportProgress | null): void }): void {
    this.stopPolling();
    this.pollSub = interval(400)
      .pipe(switchMap(() => this.api.getProgress(jobId)))
      .subscribe({
        next: p => {
          if (p && !p.done && (p.total > 0 || p.phase !== 'pending')) target.set(p);
          if (p?.done) this.stopPolling();
        },
        error: () => {}, // polling é best-effort; a resposta do POST é a fonte final
      });
  }

  private stopPolling(): void {
    this.pollSub?.unsubscribe();
    this.pollSub = undefined;
  }

  /**
   * Modelo de exibição da barra: combina o % de bytes (fase de rede) com o progresso REAL de
   * processamento no servidor (fase questões/imagens). `pct=null` → barra indeterminada.
   */
  private progressBar(netPct: number | null, proc: ImportProgress | null):
    { label: string; pct: number | null; indeterminate: boolean } {
    if (proc && proc.total > 0) {
      const pct = Math.round((proc.current / proc.total) * 100);
      const noun = proc.phase === 'images' ? 'imagens' : 'questões';
      const verb = proc.phase === 'images' ? 'Gravando' : 'Processando';
      return { label: `${verb} ${noun} ${proc.current}/${proc.total}`, pct, indeterminate: false };
    }
    if (netPct !== null && netPct < 100) {
      return { label: 'Enviando arquivo…', pct: netPct, indeterminate: false };
    }
    // Bytes enviados, aguardando o servidor iniciar/terminar o processamento.
    return { label: 'Processando no servidor…', pct: null, indeterminate: true };
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }

  /** Envia as imagens do dropzone para a prova selecionada (R2). */
  protected sendDropzoneImages(): void {
    const provaId = this.imgTargetProvaId();
    const files = this.images().map(i => i.file);
    if (!provaId || files.length === 0 || this.uploadingImagesFor()) return;
    this.sendImages(provaId, files, true);
  }

  private clearDropzoneImages(): void {
    this.images().forEach(i => URL.revokeObjectURL(i.previewUrl));
    this.images.set([]);
  }

  private resetFiles(): void {
    this.images().forEach(i => URL.revokeObjectURL(i.previewUrl));
    this.examFile.set(null);
    this.gabaritoFile.set(null);
    this.gabaritoError.set(null);
    this.images.set([]);
    this.parsedQuestions.set([]);
    this.parseWarning.set(null);
    // Mantém o card "Dados da prova" com os dados do último import (inclui o nº de questões real);
    // ele é substituído automaticamente ao selecionar um novo arquivo (acceptExamFile).
  }

  private emptyMeta(): ExamMetadata {
    return {
      nome: '', banca: '', ano: null, duracaoMin: null,
      disciplina: 'Multidisciplinar', numQuestoes: null, visibilidade: 'publicar',
    };
  }

  /** Ano (20xx) a partir do nome do arquivo. Fronteira por não-dígito (o "_" quebra o \b). */
  private yearFromFilename(name: string): number | null {
    const m = name.match(/(?:^|[^\d])(20\d{2})(?:[^\d]|$)/);
    return m ? Number(m[1]) : null;
  }

  /** Dia da prova (1–6) a partir do nome do arquivo: "D1", "D2", "dia 1"... */
  private dayFromFilename(name: string): number | null {
    const m = name.match(/(?:^|[_\-\s])d\s*([1-6])(?:[^\d]|$)/i)
      ?? name.match(/dia\s*([1-6])(?:[^\d]|$)/i);
    return m ? Number(m[1]) : null;
  }

  protected fileSizeLabel(file: File): string {
    const mb = file.size / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(1)} MB` : `${Math.ceil(file.size / 1024)} KB`;
  }

  /** Classe CSS da pílula de dificuldade (EASY/Fácil → facil, MEDIUM/Média → media, HARD/Difícil → dificil). */
  protected diffClass(dificuldade: string): string {
    const d = dificuldade.toLowerCase();
    if (d.startsWith('f') || d.startsWith('e')) return 'facil';
    if (d.startsWith('m')) return 'media';
    return 'dificil';
  }

  /** Rótulo amigável do status da prova. */
  protected statusLabel(status: string): string {
    switch (status) {
      case 'PUBLISHED': return 'publicada';
      case 'DRAFT': return 'rascunho';
      case 'SCHEDULED': return 'agendada';
      case 'REVIEW_REQUIRED': return 'revisão';
      case 'ERROR': return 'erro';
      default: return status.toLowerCase();
    }
  }

  /** Reclassifica a dificuldade de todo o acervo calibrado pela TRI (terços por área). */
  protected recalculateDifficulty(): void {
    if (this.difficultyRecalcing()) return;
    this.difficultyRecalcing.set(true);
    this.tri.recalculateDifficulty().subscribe({
      next: r => {
        this.difficultyRecalcing.set(false);
        this.difficultyResult.set(r);
        this.notify.success(`Dificuldade recalculada: ${r.changed} de ${r.calibrated} questões mudaram.`);
      },
      error: () => {
        this.difficultyRecalcing.set(false);
        this.notify.error('Não foi possível recalcular a dificuldade.');
      },
    });
  }
}
