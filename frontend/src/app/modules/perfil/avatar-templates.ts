import { AvatarCollection, AvatarCollectionItem } from '../../core/models/user.model';

export interface AvatarTemplate {
  /** Identificador e nome do arquivo em assets/avatars/ (sem extensão). */
  id: string;
  /** Rótulo exibido no seletor. */
  label: string;
  /** Caminho do asset servido pelo Angular. */
  asset: string;
  /** Liberado para uso (inicial ou já ganho no prêmio diário). */
  unlocked: boolean;
  category: AvatarCollectionItem['category'];
  /** Época do ícone sazonal ("Natal"), ou null. */
  seasonLabel: string | null;
  /** É ícone sazonal da época atual (dá para ganhar agora). */
  inSeason: boolean;
  /** Como ganhar (só para bloqueados). */
  howToUnlock: string | null;
  /** Quando foi ganho (ISO) — null para os iniciais e os bloqueados. */
  unlockedAt: string | null;
}

/**
 * Extensão dos arquivos de avatar template em `assets/avatars/`.
 *
 * Os defaults entregues são SVG vetoriais (leves e nítidos em qualquer tamanho).
 * Para usar os renders 3D no estilo do mascote sapo, gere os PNG/WebP, substitua
 * os arquivos em `assets/avatars/` mantendo os mesmos nomes (sapo, coruja, …) e
 * troque esta constante para `'png'` ou `'webp'`. Nenhuma outra mudança é necessária.
 */
const TEMPLATE_EXT = 'svg';

/** Caminho do arquivo do ícone (o id vem do catálogo do backend, AvatarCatalog). */
export function avatarAsset(id: string): string {
  return `assets/avatars/${id}.${TEMPLATE_EXT}`;
}

/** Converte a coleção do backend nos itens do seletor (mesma ordem do catálogo). */
export function toTemplates(collection: AvatarCollection): AvatarTemplate[] {
  return collection.items.map(i => ({
    id: i.id,
    label: i.label,
    asset: avatarAsset(i.id),
    unlocked: i.unlocked,
    category: i.category,
    seasonLabel: i.seasonLabel,
    inSeason: i.inSeason,
    howToUnlock: i.howToUnlock,
    unlockedAt: i.unlockedAt,
  }));
}

/** Data em que o ícone foi ganho, no formato dd/mm/aaaa (fuso de Brasília). */
export function unlockedDate(t: AvatarTemplate): string | null {
  if (!t.unlockedAt) return null;
  const d = new Date(t.unlockedAt);
  if (isNaN(d.getTime())) return null;
  return d.toLocaleDateString('pt-BR', { timeZone: 'America/Sao_Paulo' });
}
