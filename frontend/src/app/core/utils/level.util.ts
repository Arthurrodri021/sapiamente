/**
 * Fallback da curva de níveis — espelha XpService.LEVEL_THRESHOLDS do backend.
 * A fonte de verdade é o backend (campos `xpToNextLevel`/`levelThreshold` do perfil);
 * estes valores só são usados quando a resposta não traz os campos (build antigo
 * do backend ou cache), para a barra de XP nunca aparecer zerada/cheia por engano.
 */
const FALLBACK_THRESHOLDS = [0, 800, 2500, 6000, 12000, 25000];
const FALLBACK_MAX_LEVEL = 6;

export interface LevelProgress {
  /** Tamanho do degrau do nível atual em XP (0 no nível máximo). */
  levelThreshold: number;
  /** XP que falta para o próximo nível (0 no nível máximo). */
  xpToNextLevel: number;
  /** XP acumulado dentro do nível atual. */
  xpInLevel: number;
  /** 0–100 para a barra (100 no nível máximo). */
  percent: number;
  isMaxLevel: boolean;
}

function levelFromXp(totalXp: number): number {
  for (let i = FALLBACK_THRESHOLDS.length - 1; i >= 0; i--) {
    if (totalXp >= FALLBACK_THRESHOLDS[i]) return i + 1;
  }
  return 1;
}

/**
 * Resolve o progresso de nível: usa os campos do backend quando presentes;
 * caso contrário deriva da curva de fallback a partir do XP total.
 */
export function levelProgress(
  totalXp: number,
  backendLevelThreshold?: number | null,
  backendXpToNextLevel?: number | null,
): LevelProgress {
  let levelThreshold: number;
  let xpToNextLevel: number;

  if (backendLevelThreshold != null && backendXpToNextLevel != null) {
    levelThreshold = backendLevelThreshold;
    xpToNextLevel = backendXpToNextLevel;
  } else {
    const level = levelFromXp(totalXp);
    if (level >= FALLBACK_MAX_LEVEL) {
      levelThreshold = 0;
      xpToNextLevel = 0;
    } else {
      levelThreshold = FALLBACK_THRESHOLDS[level] - FALLBACK_THRESHOLDS[level - 1];
      xpToNextLevel = FALLBACK_THRESHOLDS[level] - totalXp;
    }
  }

  const isMaxLevel = levelThreshold === 0;
  const xpInLevel = isMaxLevel ? 0 : levelThreshold - xpToNextLevel;
  const percent = isMaxLevel ? 100 : Math.min(100, Math.round((xpInLevel / levelThreshold) * 100));

  return { levelThreshold, xpToNextLevel, xpInLevel, percent, isMaxLevel };
}
