package com.ipmg.common;

import inet.ipaddr.IPAddress;
import inet.ipaddr.IPAddressString;
import inet.ipaddr.IPAddressStringParameters;
import inet.ipaddr.ipv4.IPv4AddressStringParameters;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;

/** IPv4 단일 주소 또는 CIDR 대역. 항상 호스트 비트가 제거된 정규화 표기로 보관한다. */
public record IpRange(String text, int prefixLength, long start, long end) {

    public static final Comparator<IpRange> NUMERIC =
            Comparator.comparingLong(IpRange::start).thenComparingInt(IpRange::prefixLength);

    private static final Pattern QUERY_CHARS = Pattern.compile("^[0-9.*/ ]+$");
    private static final Pattern PARTIAL = Pattern.compile("^[0-9]{1,3}(\\.[0-9]{1,3}){0,2}(\\.\\*?)?$");

    private static final IPAddressStringParameters PARAMS = new IPAddressStringParameters.Builder()
            .allowEmpty(false)
            .allowAll(false)
            .allowSingleSegment(false)
            .allowMask(false)
            .allowWildcardedSeparator(false)
            .allow_inet_aton(false)
            .allowIPv6(false)
            .getIPv4AddressParametersBuilder()
                .allowLeadingZeros(true)
                .allowUnlimitedLeadingZeros(true)
                .allowPrefixLengthLeadingZeros(true)
                .getParentBuilder()
            .toParams();

    public static IpRange parse(String input) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) {
            throw new InvalidIpException("IP 주소를 입력해 주세요");
        }
        if (s.equalsIgnoreCase("any")) {
            return new IpRange("0.0.0.0/0", 0, 0L, 0xFFFFFFFFL);
        }
        if (s.indexOf('/') >= 0 && (s.indexOf('*') >= 0 || s.indexOf('-') >= 0)) {
            throw new InvalidIpException("와일드카드와 프리픽스를 함께 쓸 수 없습니다: " + s);
        }
        if (s.indexOf(':') >= 0) {
            throw new InvalidIpException("IPv4만 지원합니다: " + s);
        }
        IPAddress addr;
        try {
            addr = new IPAddressString(s, PARAMS).toAddress();
        } catch (inet.ipaddr.AddressStringException e) {
            throw new InvalidIpException("올바른 IPv4 주소가 아닙니다: " + s);
        }
        if (addr == null || !addr.isIPv4()) {
            throw new InvalidIpException("올바른 IPv4 주소가 아닙니다: " + s);
        }
        if (addr.isPrefixed()) {
            addr = addr.toPrefixBlock();
        } else if (addr.isMultiple()) {
            throw new InvalidIpException("올바른 IPv4 주소가 아닙니다: " + s);
        }
        int prefix = addr.isPrefixed() ? addr.getPrefixLength() : 32;
        long start = addr.toIPv4().getLower().longValue();
        long end = addr.toIPv4().getUpper().longValue();
        String base = addr.getLower().withoutPrefixLength().toNormalizedString();
        String text = prefix == 32 ? base : base + "/" + prefix;
        return new IpRange(text, prefix, start, end);
    }

    /** 입력(앞뒤 공백 제거)과 정규화 표기가 다르면 true. */
    public static boolean wasNormalized(String input, IpRange parsed) {
        return !input.trim().equals(parsed.text());
    }

    /** 검색용 해석. IP 형식이 아니면 empty(텍스트 검색), 부분 입력은 /8, /16, /24 대역으로 변환한다. */
    public static Optional<IpRange> parseQuery(String input) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty() || !QUERY_CHARS.matcher(s).matches()) {
            return Optional.empty();
        }
        if (PARTIAL.matcher(s).matches()) {
            String body = s.replace("*", "");
            if (body.endsWith(".")) {
                body = body.substring(0, body.length() - 1);
            }
            String[] octets = body.split("\\.");
            if (octets.length < 4) {
                StringBuilder sb = new StringBuilder(body);
                for (int i = octets.length; i < 4; i++) {
                    sb.append(".0");
                }
                return Optional.of(parse(sb + "/" + (octets.length * 8)));
            }
        }
        return Optional.of(parse(s));
    }

    public boolean isHost() {
        return prefixLength == 32;
    }

    public boolean isAny() {
        return prefixLength == 0;
    }

    public boolean contains(IpRange other) {
        return start <= other.start && other.end <= end;
    }

    public boolean overlaps(IpRange other) {
        return start <= other.end && other.start <= end;
    }
}
