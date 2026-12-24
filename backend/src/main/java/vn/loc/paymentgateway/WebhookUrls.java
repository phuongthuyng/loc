package vn.loc.paymentgateway;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import org.springframework.stereotype.Component;

/** Stops a shop from making the worker call addresses inside the private network. */
@Component
class WebhookUrls {

    private final boolean privateAllowed;

    WebhookUrls(GatewayProperties properties) {
        this.privateAllowed = properties.privateWebhooks();
    }

    /**
     * Also called right before each delivery, because a name can point somewhere else later. Java caches the answer
     * for some seconds, so the address checked here is the one that is then used.
     */
    boolean isAllowed(String url) {
        try {
            URI uri = URI.create(url);
            if (uri.getHost() == null || uri.getUserInfo() != null) {
                return false;
            }
            if (privateAllowed) {
                return "https".equals(uri.getScheme()) || "http".equals(uri.getScheme());
            }
            if (!"https".equals(uri.getScheme())) {
                return false;
            }
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                if (!isPublic(address)) {
                    return false;
                }
            }
            return true;
        } catch (IllegalArgumentException | UnknownHostException e) {
            return false;
        }
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        int first = address.getAddress()[0] & 0xFF;
        int second = address.getAddress()[1] & 0xFF;
        if (address instanceof Inet6Address) {
            // Only 2000::/3 is public, without 2002::/16 and 64:ff9b::/96, which can hide an IPv4 address.
            return first >= 0x20 && first <= 0x3F && !(first == 0x20 && second == 0x02);
        }
        boolean carrierNetwork = first == 100 && second >= 64 && second <= 127;
        return first != 0 && first < 240 && !carrierNetwork;
    }
}
