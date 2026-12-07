import { areaFromSubject, dayScopedExamCode, detectColor, matchProva, mergeProvas, parseItensCsv, parsePosLang } from './json-tri-matcher';

// Dois cadernos (CO_PROVA 100 e 200) com os MESMOS itens em ORDEM diferente → gabaritos por
// posição diferentes. O JSON casa com o caderno 100. Posições 1 têm split de idioma (TP_LINGUA).
const CSV = [
  'CO_POSICAO;SG_AREA;CO_ITEM;TX_GABARITO;IN_ITEM_ABAN;TX_COR;CO_PROVA;TP_LINGUA',
  // caderno 100 (AZUL)
  '1;LC;5001;A;0;AZUL;100;1',   // inglês
  '1;LC;5002;B;0;AZUL;100;0',   // espanhol
  '6;LC;6001;C;0;AZUL;100;',
  '46;CH;7001;D;0;AZUL;100;',
  // caderno 200 (AMARELA) — mesma coleção, outra ordem (gabaritos por posição não batem)
  '1;LC;5001;A;0;AMARELA;200;1',
  '1;LC;5002;B;0;AMARELA;200;0',
  '6;LC;7001;D;0;AMARELA;200;',
  '46;CH;6001;C;0;AMARELA;200;',
].join('\n');

function prova(): any {
  return {
    exam: { name: 'ENEM 2025 — Dia 1 (Azul)', year: 2025, examType: 'ENEM' },
    questions: [
      { questionCode: 'ENEM_2025_REG_D1_01_ING', optionText: 'ingles',
        subject: 'Linguagens', answers: [{ label: 'A', correct: true }] },
      { questionCode: 'ENEM_2025_REG_D1_01_ESP', optionText: 'espanhol',
        subject: 'Linguagens', answers: [{ label: 'B', correct: true }] },
      { questionCode: 'ENEM_2025_REG_D1_06',
        subject: 'Linguagens', answers: [{ label: 'C', correct: true }] },
      { questionCode: 'ENEM_2025_REG_D1_46',
        subject: 'Ciências Humanas', answers: [{ label: 'D', correct: true }] },
    ],
  };
}

describe('json-tri-matcher', () => {
  it('parseItensCsv lê CO_PROVA e TP_LINGUA', () => {
    const p = parseItensCsv(CSV);
    expect(p.rows.length).toBe(8);
    expect(p.rows[0].coProva).toBe('100');
    expect(p.rows[0].lingua).toBe('1');
  });

  it('parsePosLang extrai posição e idioma do questionCode', () => {
    expect(parsePosLang('ENEM_2025_REG_D1_01_ING')).toEqual({ pos: 1, lang: 'ING' });
    expect(parsePosLang('ENEM_2025_REG_D1_01_ESP')).toEqual({ pos: 1, lang: 'ESP' });
    expect(parsePosLang('ENEM_2025_REG_D1_46')).toEqual({ pos: 46, lang: null });
  });

  it('matchProva escolhe o caderno (CO_PROVA) cujos gabaritos casam e grava o CO_ITEM em coItem', () => {
    const pv = prova();
    const r = matchProva(pv, parseItensCsv(CSV), 'd1.json');

    expect(r.chosenProva).toBe('100');           // não o 200 (gabaritos não batem)
    expect(r.detectedColor).toBe('AZUL');
    expect(r.gabaritoScore).toBe(4);
    expect(r.gabaritoMismatch.length).toBe(0);
    // O CO_ITEM vai para coItem; o questionCode original é PRESERVADO.
    expect(pv.questions[0].coItem).toBe('5001'); // inglês pos 1
    expect(pv.questions[1].coItem).toBe('5002'); // espanhol pos 1
    expect(pv.questions[2].coItem).toBe('6001');
    expect(pv.questions[3].coItem).toBe('7001');
    expect(pv.questions[0].questionCode).toBe('ENEM_2025_REG_D1_01_ING');
    expect(pv.questions[3].questionCode).toBe('ENEM_2025_REG_D1_46');
  });

  it('casa por ÁREA quando cada área é um CO_PROVA diferente (formato microdados 2023)', () => {
    // Linguagens no caderno 500 (pos 1–6) e Ciências Humanas no caderno 600 (pos 46–47).
    // O matcher antigo (um caderno global) só pegaria uma área; o novo casa as duas.
    const csvAreaSplit = [
      'CO_POSICAO;SG_AREA;CO_ITEM;TX_GABARITO;IN_ITEM_ABAN;TX_COR;CO_PROVA;TP_LINGUA',
      '1;LC;9001;A;0;AMARELA;500;1',   // inglês
      '1;LC;9002;B;0;AMARELA;500;0',   // espanhol
      '6;LC;9006;C;0;AMARELA;500;',
      '46;CH;8046;D;0;BRANCA;600;',
      '47;CH;8047;E;0;BRANCA;600;',
    ].join('\n');
    const pv: any = {
      exam: { name: 'ENEM 2023 — Dia 1', year: 2023, examType: 'ENEM' },
      questions: [
        { questionCode: 'ENEM_2023_REG_D1_001_ING', optionText: 'ingles',
          subject: 'Linguagens, Códigos e suas Tecnologias', answers: [{ label: 'A', correct: true }] },
        { questionCode: 'ENEM_2023_REG_D1_001_ESP', optionText: 'espanhol',
          subject: 'Linguagens, Códigos e suas Tecnologias', answers: [{ label: 'B', correct: true }] },
        { questionCode: 'ENEM_2023_REG_D1_006',
          subject: 'Linguagens, Códigos e suas Tecnologias', answers: [{ label: 'C', correct: true }] },
        { questionCode: 'ENEM_2023_REG_D1_046',
          subject: 'Ciências Humanas e suas Tecnologias', answers: [{ label: 'D', correct: true }] },
        { questionCode: 'ENEM_2023_REG_D1_047',
          subject: 'Ciências Humanas e suas Tecnologias', answers: [{ label: 'E', correct: true }] },
      ],
    };

    const r = matchProva(pv, parseItensCsv(csvAreaSplit), 'd1.json');

    expect(r.replaced).toBe(5);            // LC (3) + CH (2), em 2 cadernos distintos
    expect(r.gabaritoScore).toBe(5);
    expect(r.missing.length).toBe(0);
    expect(r.chosenProva).toContain('500');
    expect(r.chosenProva).toContain('600');
    expect(pv.questions[0].coItem).toBe('9001'); // LC inglês → caderno 500
    expect(pv.questions[1].coItem).toBe('9002'); // LC espanhol
    expect(pv.questions[2].coItem).toBe('9006');
    expect(pv.questions[3].coItem).toBe('8046'); // CH → caderno 600
    expect(pv.questions[4].coItem).toBe('8047');
    // questionCode original preservado em todas.
    expect(pv.questions[0].questionCode).toBe('ENEM_2023_REG_D1_001_ING');
    expect(pv.questions[3].questionCode).toBe('ENEM_2023_REG_D1_046');
  });

  it('dayScopedExamCode distingue o dia quando o código não distingue (Dia 1 × Dia 2)', () => {
    // Caso 2024: mesmo examCode nos dois dias → acrescenta _D{dia}.
    expect(dayScopedExamCode({ examCode: 'ENEM_2024', examDay: 1 })).toBe('ENEM_2024_D1');
    expect(dayScopedExamCode({ examCode: 'ENEM_2024', examDay: 2 })).toBe('ENEM_2024_D2');
    // Já distingue o dia → mantém.
    expect(dayScopedExamCode({ examCode: 'ENEM_2023_REG_D1', examDay: 1 })).toBe('ENEM_2023_REG_D1');
    expect(dayScopedExamCode({ examCode: 'ENEM_2023_D2', examDay: 2 })).toBe('ENEM_2023_D2');
    // Sem examDay → mantém.
    expect(dayScopedExamCode({ examCode: 'PROVA_X' })).toBe('PROVA_X');
  });

  it('areaFromSubject e detectColor seguem funcionando (informativos)', () => {
    expect(areaFromSubject('Matemática e suas Tecnologias')).toBe('MT');
    expect(detectColor('Caderno 5 — Amarela')).toBe('Amarela');
  });

  it('mergeProvas concatena Dia 1 + Dia 2 numa prova ENEM', () => {
    const d1 = { exam: { year: 2025, durationMinutes: 330 }, questions: [{ questionCode: 'a' }] };
    const d2 = { exam: { year: 2025, durationMinutes: 300 }, questions: [{ questionCode: 'b' }, { questionCode: 'c' }] };
    const merged = mergeProvas([d1, d2], 2025);
    expect(merged.questions.length).toBe(3);
    expect(merged.exam.examType).toBe('ENEM');
    expect(merged.exam.durationMinutes).toBe(630);
  });
});
