# Avatares de template

Avatares prontos para usuários que **não** enviarem uma foto própria. Aparecem no
seletor do Perfil (aba *Dados e configurações* → card da foto → **🎭 Escolher um avatar**).
Ao escolher um, ele é aplicado como foto de perfil pelo mesmo fluxo de upload — então
passa a aparecer na topbar, no hero do perfil e no card da foto.

## Como funciona

- O **catálogo** (ids, nomes, categoria e época) mora no backend: `AvatarCatalog.java`
  (`backend/.../modules/avatars`). O id é o nome do arquivo aqui (`{id}.svg`).
- **4 ícones iniciais** (sapo, coruja, gato, cachorro) são liberados para todos. Os demais são
  **ganhos no prêmio diário de quarta-feira** (tabela `user_avatar_unlocks`, migration V93).
- **Sazonais** (Verão, Carnaval, Páscoa, Festa Junina, Primavera, Halloween, Época de ENEM, Natal)
  só podem ser ganhos durante a época (`AvatarSeason.java`); depois de ganhos, ficam para sempre.
- O seletor (Perfil → Configurações → card da foto) busca `GET /api/users/me/avatars` e mostra
  os liberados, os "para ganhar" e os sazonais bloqueados.
- Ao escolher um, o frontend rasteriza o arquivo num **WebP 512×512** (canvas) e envia por
  `POST /api/users/me/avatar` com `templateId` — o servidor recusa (403) ícone bloqueado.

## Arquivos (34)

Iniciais: `sapo` · `coruja` · `gato` · `cachorro`

Animais (prêmio de quarta): `raposa` · `urso` · `coelho` · `pinguim` · `panda` · `leao` ·
`capivara` · `arara` · `tartaruga` · `polvo` · `tigre` · `elefante` · `lobo` · `dinossauro`

Sazonais: `sapo-verao` · `pinguim-verao` · `arara-carnaval` · `gato-carnaval` · `coelho-pascoa` ·
`pintinho-pascoa` · `sapo-junino` · `capivara-junina` · `abelha-primavera` · `sapo-primavera` ·
`gato-halloween` · `coruja-halloween` · `coruja-enem` · `sapo-enem` · `urso-natal` · `rena-natal`

Para adicionar um ícone: crie o `{id}.svg` aqui **e** registre o id no `AvatarCatalog.java`.

Hoje são **SVG vetoriais** — leves e nítidos em qualquer tamanho.

## Trocar pelos renders 3D (estilo do mascote sapo)

1. Gere as 10 imagens (veja os prompts abaixo).
2. Salve nesta pasta com os **mesmos nomes**: `sapo.png`, `coruja.png`, … (ou `.webp`).
3. Em `avatar-templates.ts`, troque `const TEMPLATE_EXT = 'svg'` para `'png'` (ou `'webp'`).
4. Pode apagar os `.svg` antigos. Nada mais precisa mudar.

### Especificação das imagens

- **Proporção:** quadrada (1:1). Exibido em círculo — deixe o rosto centralizado.
- **Enquadramento:** rosto/busto (não corpo inteiro) — lê melhor em 32 px na topbar.
- **Fundo:** preencher todo o quadrado com cor sólida/suave (sem transparência), senão
  aparece um anel vazado no recorte circular.
- **Tamanho:** 512×512 ou 1024×1024. O cliente reduz para 512 — manter < 1 MB ajuda no carregamento.
- **Formato:** PNG ou WebP.

### Prompt base (mesmo estilo do sapo)

> Cute 3D-rendered cartoon animal mascot, friendly face, big glossy expressive eyes with
> soft highlights, rounded soft forms, smooth soft studio lighting with gentle shadows,
> semi-glossy finish, warm welcoming smile, Pixar-like stylized character, **head-and-shoulders
> portrait, centered, square 1:1**, on a soft pastel circular background, vibrant but soft
> teal-green color accents, high detail, clean, consistent mascot style.

### Variação por animal (acrescente ao prompt base)

- **sapo** — green frog, teal hoodie hint, studious friendly look (combinar com o mascote da marca).
- **coruja** — teal-green owl, big round eyes, small orange beak, tiny ear tufts.
- **raposa** — orange fox, white muzzle and cheeks, pointed ears with cream inner.
- **gato** — gray cat, green eyes, pink nose, subtle whiskers.
- **urso** — warm brown bear, light tan muzzle, round ears.
- **coelho** — white/cream rabbit, long upright ears with pink inner, soft pink cheeks.
- **pinguim** — navy penguin, white face, orange beak, rosy cheeks.
- **panda** — black-and-white panda, black ears and eye patches, soft expression.
- **leao** — golden lion, warm orange mane, light muzzle, gentle face.
- **cachorro** — tan/brown puppy, floppy ears, lighter muzzle, small pink tongue.

> Dica: gere todos com a **mesma seed/estilo** e o mesmo fundo para o conjunto ficar coeso.
