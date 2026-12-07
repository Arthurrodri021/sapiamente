package com.platform.modules.exams.scoring.tri;

/**
 * Estado de um item para fins de cálculo TRI (TRI_REGRAS §2.1).
 *
 * <ul>
 *   <li>{@code CALIBRATED} — tem a, b, c válidos + D conhecido; <b>entra</b> no cálculo de θ.</li>
 *   <li>{@code NOT_CALIBRATED} — sem parâmetros; fica de fora (não conta como acerto nem erro).</li>
 *   <li>{@code ANNULLED} — anulado pelo órgão; removido para todos.</li>
 * </ul>
 */
public enum ItemStatus {
    CALIBRATED,
    NOT_CALIBRATED,
    ANNULLED
}
