package com.platform.modules.avatars;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Catálogo de ícones (avatares de template). Fonte única dos ids — o id é também o nome do arquivo
 * em {@code frontend/src/assets/avatars/{id}.svg}.
 *
 * <ul>
 *   <li>{@link Category#STARTER}: liberados para todos desde o cadastro.</li>
 *   <li>{@link Category#ANIMAL}: ganhos no prêmio diário (quarta-feira).</li>
 *   <li>{@link Category#SEASONAL}: ganhos no prêmio diário só durante a época ({@link AvatarSeason}).</li>
 * </ul>
 */
public final class AvatarCatalog {

    public enum Category { STARTER, ANIMAL, SEASONAL }

    public record AvatarDef(String id, String label, Category category, AvatarSeason season) {
        public boolean isStarter() { return category == Category.STARTER; }
    }

    private static AvatarDef starter(String id, String label) {
        return new AvatarDef(id, label, Category.STARTER, null);
    }

    private static AvatarDef animal(String id, String label) {
        return new AvatarDef(id, label, Category.ANIMAL, null);
    }

    private static AvatarDef seasonal(String id, String label, AvatarSeason season) {
        return new AvatarDef(id, label, Category.SEASONAL, season);
    }

    public static final List<AvatarDef> ALL = List.of(
        starter("sapo", "Sapo"),
        starter("coruja", "Coruja"),
        starter("gato", "Gato"),
        starter("cachorro", "Cachorro"),

        animal("raposa", "Raposa"),
        animal("urso", "Urso"),
        animal("coelho", "Coelho"),
        animal("pinguim", "Pinguim"),
        animal("panda", "Panda"),
        animal("leao", "Leão"),
        animal("capivara", "Capivara"),
        animal("arara", "Arara"),
        animal("tartaruga", "Tartaruga"),
        animal("polvo", "Polvo"),
        animal("tigre", "Tigre"),
        animal("elefante", "Elefante"),
        animal("lobo", "Lobo"),
        animal("dinossauro", "Dinossauro"),

        seasonal("sapo-verao", "Sapo de Verão", AvatarSeason.VERAO),
        seasonal("pinguim-verao", "Pinguim na Praia", AvatarSeason.VERAO),
        seasonal("arara-carnaval", "Arara Folia", AvatarSeason.CARNAVAL),
        seasonal("gato-carnaval", "Gato Mascarado", AvatarSeason.CARNAVAL),
        seasonal("coelho-pascoa", "Coelho da Páscoa", AvatarSeason.PASCOA),
        seasonal("pintinho-pascoa", "Pintinho", AvatarSeason.PASCOA),
        seasonal("sapo-junino", "Sapo Caipira", AvatarSeason.JUNINA),
        seasonal("capivara-junina", "Capivara Junina", AvatarSeason.JUNINA),
        seasonal("abelha-primavera", "Abelha", AvatarSeason.PRIMAVERA),
        seasonal("sapo-primavera", "Sapo Florido", AvatarSeason.PRIMAVERA),
        seasonal("gato-halloween", "Gato Bruxo", AvatarSeason.HALLOWEEN),
        seasonal("coruja-halloween", "Coruja Assombrada", AvatarSeason.HALLOWEEN),
        seasonal("coruja-enem", "Coruja Vestibulanda", AvatarSeason.ENEM),
        seasonal("sapo-enem", "Sapo Estudioso", AvatarSeason.ENEM),
        seasonal("urso-natal", "Urso Noel", AvatarSeason.NATAL),
        seasonal("rena-natal", "Rena", AvatarSeason.NATAL)
    );

    private static final Map<String, AvatarDef> BY_ID =
        ALL.stream().collect(Collectors.toMap(AvatarDef::id, Function.identity()));

    private AvatarCatalog() {}

    public static Optional<AvatarDef> find(String id) {
        return Optional.ofNullable(id == null ? null : BY_ID.get(id));
    }
}
