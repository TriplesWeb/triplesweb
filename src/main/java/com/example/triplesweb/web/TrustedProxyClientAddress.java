package com.example.triplesweb.web;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class TrustedProxyClientAddress {
    private final List<Cidr> trustedProxies;
    private final String clientIpHeader;

    public TrustedProxyClientAddress(String trustedProxyCidrs, String clientIpHeader) {
        this.trustedProxies = trustedProxyCidrs.isBlank() ? List.of()
                : Arrays.stream(trustedProxyCidrs.split(",", -1)).map(Cidr::parse).toList();
        this.clientIpHeader = clientIpHeader == null ? "" : clientIpHeader.strip();
    }

    public String clientAddress(HttpServletRequest request) {
        // Check the connection peer and headers before ForwardedHeaderFilter can rewrite them.
        ServletRequest peer = request;
        while (peer instanceof ServletRequestWrapper wrapper) peer = wrapper.getRequest();
        String remoteAddress = peer.getRemoteAddr();
        InetAddress remoteIp = parseIp(remoteAddress);
        if (!clientIpHeader.isEmpty() && remoteIp != null && trustedProxies.stream().anyMatch(cidr -> cidr.contains(remoteIp))
                && peer instanceof HttpServletRequest original) {
            var values = Collections.list(original.getHeaders(clientIpHeader));
            if (values.size() == 1) {
                InetAddress clientIp = parseIp(values.get(0));
                if (clientIp != null) return clientIp.getHostAddress();
            }
        }
        return remoteAddress;
    }

    private static InetAddress parseIp(String value) {
        if (value == null) return null;
        int lastColon = value.lastIndexOf(':');
        if (lastColon >= 0 && !value.matches("[0-9a-fA-F:.]+")) return null;
        if (lastColon < 0 || value.indexOf('.') >= 0) {
            String ipv4 = value.substring(lastColon + 1);
            if (!ipv4.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")) return null;
        }
        try {
            // The syntax check above limits getByName to numeric literals.
            return InetAddress.getByName(value);
        } catch (UnknownHostException invalidAddress) {
            return null;
        }
    }

    private record Cidr(byte[] address, int prefix) {
        static Cidr parse(String value) {
            String[] parts = value.strip().split("/", -1);
            InetAddress ip = parseIp(parts[0]);
            if (parts.length == 2 && ip != null && parts[1].matches("[0-9]{1,3}")) {
                byte[] address = ip.getAddress();
                int prefix = Integer.parseInt(parts[1]);
                if (prefix <= address.length * Byte.SIZE) return new Cidr(address, prefix);
            }
            throw new IllegalArgumentException("Invalid objekt.download.trusted-proxy-cidrs entry: " + value);
        }

        boolean contains(InetAddress ip) {
            byte[] candidate = ip.getAddress();
            if (candidate.length != address.length) return false;
            int bytes = prefix / Byte.SIZE;
            if (!Arrays.equals(address, 0, bytes, candidate, 0, bytes)) return false;
            int bits = prefix % Byte.SIZE;
            int shift = Byte.SIZE - bits;
            return bits == 0 || (address[bytes] >> shift) == (candidate[bytes] >> shift);
        }
    }
}
