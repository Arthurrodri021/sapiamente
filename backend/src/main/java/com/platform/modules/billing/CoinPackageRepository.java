package com.platform.modules.billing;

import com.platform.modules.billing.entity.CoinPackage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CoinPackageRepository extends JpaRepository<CoinPackage, UUID> {
    List<CoinPackage> findByActiveTrueOrderByPositionAsc();
    List<CoinPackage> findAllByOrderByPositionAsc();
    Optional<CoinPackage> findByCodeAndActiveTrue(String code);

    /** Sem filtro de ativo: honra uma compra já paga mesmo que o pacote tenha sido desativado depois. */
    Optional<CoinPackage> findByCode(String code);
}
