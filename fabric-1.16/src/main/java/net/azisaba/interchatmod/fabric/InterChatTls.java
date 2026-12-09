package net.azisaba.interchatmod.fabric;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

final class InterChatTls {
    private static SSLSocketFactory factory;

    private InterChatTls() {}

    static synchronized SSLSocketFactory socketFactory() throws IOException {
        if (factory != null) return factory;
        try (InputStream input = InterChatTls.class.getResourceAsStream("/interchat-gts-root-r4.pem")) {
            if (input == null) throw new IOException("InterChat CA certificate is missing");
            X509Certificate root = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init((KeyStore) null);
            KeyStore combined = KeyStore.getInstance(KeyStore.getDefaultType());
            combined.load(null, null);
            int index = 0;
            for (TrustManager manager : trust.getTrustManagers()) {
                if (manager instanceof X509TrustManager) {
                    for (X509Certificate issuer : ((X509TrustManager) manager).getAcceptedIssuers()) {
                        combined.setCertificateEntry("runtime-" + index++, issuer);
                    }
                }
            }
            combined.setCertificateEntry("interchat-gts-root-r4", root);
            trust.init(combined);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            factory = context.getSocketFactory();
            return factory;
        } catch (GeneralSecurityException e) {
            throw new IOException("Unable to initialize the InterChat trust store", e);
        }
    }
}
