package com.platform.shared.security;

import lombok.extern.slf4j.Slf4j;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Decide se o IP da conexão direta pertence a um proxy confiável (cloudflared / load balancer).
 *
 * Aceita IPs exatos ("10.0.0.1") e faixas CIDR ("172.16.0.0/12", "fd00::/8"). CIDR é obrigatório
 * atrás do Docker: o IP do container {@code cloudflared} muda a cada recriação, então um IP exato
 * deixaria de casar após o próximo deploy e o rate limit voltaria a ser um bucket global.
 *
 * Só IPs literais são aceitos — nomes de host são descartados (evita resolução DNS no boot e
 * confiar num nome que pode apontar para outro lugar).
 */
@Slf4j
public final class TrustedProxyMatcher {

    /** IPv4 em dotted-quad ou IPv6 (precisa conter ':'). Nunca casa um nome de host. */
    private static final Pattern IP_LITERAL =
        Pattern.compile("^(\\d{1,3}(\\.\\d{1,3}){3}|[0-9a-fA-F.]*:[0-9a-fA-F:.]*)$");

    private record Range(byte[] network, int prefixBits) {}

    private final List<Range> ranges;

    private TrustedProxyMatcher(List<Range> ranges) {
        this.ranges = ranges;
    }

    public static TrustedProxyMatcher none() {
        return new TrustedProxyMatcher(List.of());
    }

    /** Entradas em branco são ignoradas; entradas inválidas são logadas e ignoradas. */
    public static TrustedProxyMatcher of(Collection<String> entries) {
        if (entries == null) return none();
        List<Range> parsed = new ArrayList<>();
        for (String raw : entries) {
            if (raw == null) continue;
            String entry = raw.trim();
            if (entry.isEmpty()) continue;
            Range range = parse(entry);
            if (range == null) {
                log.warn("event=trusted_proxy_ignored entry={} reason=invalid", entry);
            } else {
                parsed.add(range);
            }
        }
        return new TrustedProxyMatcher(List.copyOf(parsed));
    }

    public boolean isEmpty() {
        return ranges.isEmpty();
    }

    public boolean matches(String ip) {
        if (ip == null || ranges.isEmpty() || !IP_LITERAL.matcher(ip).matches()) return false;
        byte[] addr = toBytes(ip);
        if (addr == null) return false;
        for (Range r : ranges) {
            if (r.network().length == addr.length && inRange(addr, r.network(), r.prefixBits())) {
                return true;
            }
        }
        return false;
    }

    private static Range parse(String entry) {
        String addrPart = entry;
        Integer prefix = null;
        int slash = entry.indexOf('/');
        if (slash >= 0) {
            addrPart = entry.substring(0, slash);
            try {
                prefix = Integer.parseInt(entry.substring(slash + 1).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (!IP_LITERAL.matcher(addrPart).matches()) return null;
        byte[] network = toBytes(addrPart);
        if (network == null) return null;
        int maxBits = network.length * 8;
        int bits = prefix == null ? maxBits : prefix;
        if (bits < 0 || bits > maxBits) return null;
        return new Range(network, bits);
    }

    private static byte[] toBytes(String literal) {
        try {
            // Literal já validado pela regex: InetAddress não faz DNS para IP literal.
            return InetAddress.getByName(literal).getAddress();
        } catch (UnknownHostException | SecurityException e) {
            return null;
        }
    }

    private static boolean inRange(byte[] addr, byte[] network, int prefixBits) {
        int fullBytes = prefixBits / 8;
        for (int i = 0; i < fullBytes; i++) {
            if (addr[i] != network[i]) return false;
        }
        int remaining = prefixBits % 8;
        if (remaining == 0) return true;
        int mask = (0xFF << (8 - remaining)) & 0xFF;
        return (addr[fullBytes] & mask) == (network[fullBytes] & mask);
    }
}
