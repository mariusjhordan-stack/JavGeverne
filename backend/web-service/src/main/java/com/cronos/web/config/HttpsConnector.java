package com.cronos.web.config;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.Http11NioProtocol;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Phones only allow the camera over HTTPS, so the local store also answers on a self-signed certificate (port 8443
 * in the container), next to plain HTTP. Enabled when CRONOS_HTTPS_KEYSTORE points at a PKCS#12 file.
 */
@Configuration
@ConditionalOnProperty("cronos.https.keystore")
public class HttpsConnector {
    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> secondConnector(
            @Value("${cronos.https.keystore}") String keystore,
            @Value("${cronos.https.password:changeit}") String password,
            @Value("${cronos.https.port:8443}") int port) {
        return factory -> {
            Connector connector = new Connector(Http11NioProtocol.class.getName());
            connector.setPort(port);
            connector.setScheme("https");
            connector.setSecure(true);
            Http11NioProtocol protocol = (Http11NioProtocol) connector.getProtocolHandler();
            protocol.setSSLEnabled(true);
            SSLHostConfig ssl = new SSLHostConfig();
            SSLHostConfigCertificate certificate = new SSLHostConfigCertificate(ssl, SSLHostConfigCertificate.Type.UNDEFINED);
            certificate.setCertificateKeystoreFile(keystore);
            certificate.setCertificateKeystorePassword(password);
            certificate.setCertificateKeystoreType("PKCS12");
            ssl.addCertificate(certificate);
            protocol.addSslHostConfig(ssl);
            factory.addAdditionalTomcatConnectors(connector);
        };
    }
}
